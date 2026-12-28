package isec;

import gov.nasa.jpf.Config;
import gov.nasa.jpf.search.heuristic.HeuristicSearch;
import gov.nasa.jpf.search.heuristic.HeuristicState;
import gov.nasa.jpf.vm.ClassInfo;
import gov.nasa.jpf.vm.Instruction;
import gov.nasa.jpf.vm.MethodInfo;
import gov.nasa.jpf.vm.StackFrame;
import gov.nasa.jpf.vm.ThreadInfo;
import gov.nasa.jpf.vm.VM;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * Searcher wrapper for SPF.
 *
 * Base order: identical to JPF's RandomHeuristic (random priority per queued
 * state, seeded by choice.seed). On top of it:
 *
 *   trigger  (isec.trigger):  never | interval (every T instructions) | stall (S instructions without new coverage)
 *   chooser  (isec.chooser):  none | random | llm | leastvisited
 *
 * When the trigger fires, waiting states are grouped by the source line of the
 * nearest program-under-test frame, the K largest groups are offered, and the
 * chooser picks one. That group and its descendants run first for a focus
 * window of at most W instructions, which ends early on new coverage or when no
 * focused state is left. Then the base order resumes and the counter resets.
 * A group whose window gained nothing is excluded from the next offer, for
 * every chooser. Every decision is written to isec.decisions as one JSON line.
 */
public class StallSearch extends HeuristicSearch {

  static final class Entry extends HeuristicState {
    final int priority;
    final String key;          // class:line of the nearest program frame, or "?" if none
    final MethodInfo method;   // that frame's method (for the prompt), may be null
    final int line;
    int window;                // focus window this state belongs to, 0 if none

    Entry(VM vm, int priority, String key, MethodInfo method, int line) {
      super(vm);
      this.priority = priority;
      this.key = key;
      this.method = method;
      this.line = line;
    }
  }

  private static final java.util.Comparator<Entry> ORDER = (a, b) ->
      a.priority != b.priority ? Integer.compare(a.priority, b.priority) : Integer.compare(a.getStateId(), b.getStateId());

  private static final long MIN_FREE_BYTES = 300L << 20;

  private final TreeSet<Entry> queue = new TreeSet<>(ORDER);
  private final TreeSet<Entry> focus = new TreeSet<>(ORDER);
  private final Random baseRandom;
  private final Random chooserRandom;
  private final Random shuffleRandom;   // separate stream, so D's random choices are unchanged
  private final boolean shuffle;        // C3: shuffle the order of offered groups (LLM only)
  private final boolean showHits;       // C3: show each line's execution count in the prompt

  private final String trigger;
  private final String chooser;
  private final long s;
  private final long t;
  private final long w;
  private final int k;
  private final LlmClient llm;
  private final PrintWriter log;
  private final List<String> sourceDirs = new ArrayList<>();
  private final Map<String, List<String>> sourceCache = new HashMap<>();

  private int window = 0;            // current window id, 0 = not focusing
  private int decisions = 0;
  private long windowStartInstr;
  private int windowStartCovered;
  private String windowKey;
  private long counterResetInstr = 0;
  private Set<String> excludeNext = new HashSet<>();

  public StallSearch(Config config, VM vm) throws IOException {
    super(config, vm);
    long seed = config.getInt("choice.seed", 42);
    baseRandom = new Random(seed);
    chooserRandom = new Random(seed * 7919L + 17L);
    shuffleRandom = new Random(seed * 104729L + 31L);
    shuffle = config.getBoolean("isec.shuffle", false);
    showHits = config.getBoolean("isec.show_hits", false);
    trigger = config.getString("isec.trigger", "never");
    chooser = config.getString("isec.chooser", "none");
    s = config.getLong("isec.S", 100_000L);
    t = config.getLong("isec.T", s);
    w = config.getLong("isec.W", s);
    k = config.getInt("isec.K", 5);
    llm = "llm".equals(chooser) ? new LlmClient(config) : null;
    log = new PrintWriter(new BufferedWriter(new FileWriter(config.getString("isec.decisions", "decisions.jsonl"))), true);
    for (String d : config.getString("sourcepath", "").split("[,;]")) {
      if (!d.trim().isEmpty()) {
        sourceDirs.add(d.trim());
      }
    }
  }

  // ---------------------------------------------------------------- queue

  @Override
  protected HeuristicState queueCurrentState() {
    int priority;
    if (vm.isInterestingState()) {
      priority = 0;
    } else if (vm.isBoringState()) {
      priority = Integer.MAX_VALUE;
    } else {
      priority = Math.abs(baseRandom.nextInt());   // same as RandomHeuristic
    }
    String key = "?";
    MethodInfo method = null;
    int line = -1;
    ThreadInfo ti = vm.getCurrentThread();
    if (ti != null) {
      for (StackFrame f = ti.getTopFrame(); f != null; f = f.getPrevious()) {
        MethodInfo mi = f.getMethodInfo();
        Instruction pc = f.getPC();
        if (mi != null && pc != null && CoverageLog.isTargetClass(mi.getClassName())) {
          method = mi;
          line = pc.getLineNumber();
          key = CoverageLog.lineKey(mi, line);
          break;
        }
      }
    }
    Entry e = new Entry(vm, priority, key, method, line);
    queue.add(e);
    if (window != 0 && parentState instanceof Entry && ((Entry) parentState).window == window) {
      e.window = window;          // descendants of focused states stay focused
      focus.add(e);
    }
    return e;
  }

  @Override
  protected HeuristicState getNextQueuedState() {
    CoverageLog cov = CoverageLog.current();
    // Returning null ends JPF's search loop; unlike Search.terminate(), JPF cannot undo it.
    if (cov.overBudget()) {
      cov.stop("time_budget");
      return null;
    }
    if (lowMemory()) {
      cov.stop("memory");
      return null;
    }
    if (window != 0) {
      String end = null;
      if (cov.coveredCount() > windowStartCovered) {
        end = "gain";
      } else if (cov.instructions() - windowStartInstr >= w) {
        end = "budget";
      } else if (focus.isEmpty()) {
        end = "exhausted";
      }
      if (end != null) {
        endWindow(end, cov);
      } else {
        Entry next = focus.pollFirst();
        queue.remove(next);
        return next;
      }
    }
    if (shouldFire(cov)) {
      startWindow(cov);
      if (window != 0 && !focus.isEmpty()) {
        Entry next = focus.pollFirst();
        queue.remove(next);
        return next;
      }
    }
    Entry next = queue.pollFirst();
    if (next != null) {
      focus.remove(next);
    }
    return next;
  }

  /** Stop cleanly before the JVM runs out of heap (the queue holds every waiting state). */
  private boolean lowMemory() {
    Runtime rt = Runtime.getRuntime();
    if (rt.maxMemory() - (rt.totalMemory() - rt.freeMemory()) > MIN_FREE_BYTES) {
      return false;
    }
    System.gc();
    return rt.maxMemory() - (rt.totalMemory() - rt.freeMemory()) < MIN_FREE_BYTES;
  }

  @Override
  public int getQueueSize() {
    return queue.size();
  }

  @Override
  public boolean isQueueLimitReached() {
    return false;
  }

  // -------------------------------------------------------------- trigger

  private boolean shouldFire(CoverageLog cov) {
    if (queue.isEmpty()) {
      return false;
    }
    long now = cov.instructions();
    switch (trigger) {
      case "interval":
        return now - counterResetInstr >= t;
      case "stall":
        return now - Math.max(counterResetInstr, cov.lastGainInstructions()) >= s;
      default:
        return false;
    }
  }

  // ------------------------------------------------------- frontier + choice

  private void startWindow(CoverageLog cov) {
    decisions++;
    long fireInstr = cov.instructions();
    long fireMs = cov.elapsedMs();

    Map<String, List<Entry>> groups = new LinkedHashMap<>();
    for (Entry e : queue) {
      if (!excludeNext.contains(e.key)) {
        groups.computeIfAbsent(e.key, x -> new ArrayList<>()).add(e);
      }
    }
    List<String> offered = new ArrayList<>(groups.keySet());
    // largest groups first; ties broken by key so the offer is deterministic
    Collections.sort(offered, (a, b) -> {
      int d = Integer.compare(groups.get(b).size(), groups.get(a).size());
      return d != 0 ? d : a.compareTo(b);
    });
    if (offered.size() > k) {
      offered = new ArrayList<>(offered.subList(0, k));
    }
    // C3 (decisions.md D51): the same K groups, in a shuffled order, so a preference for
    // the top of the list no longer always points at the largest groups.
    if (shuffle && "llm".equals(chooser)) {
      Collections.shuffle(offered, shuffleRandom);
    }
    Set<String> excludedNow = excludeNext;
    excludeNext = new HashSet<>();

    int choice = -1;
    String prompt = null;
    String reply = null;
    long latencyMs = 0;
    String status = "ok";
    if (offered.isEmpty()) {
      status = "no_groups";
    } else if ("random".equals(chooser)) {
      choice = chooserRandom.nextInt(offered.size());
    } else if ("leastvisited".equals(chooser)) {
      int best = Integer.MAX_VALUE;
      for (int i = 0; i < offered.size(); i++) {
        int hits = cov.lineHits(offered.get(i));
        if (hits < best) {
          best = hits;
          choice = i;
        }
      }
    } else if ("llm".equals(chooser)) {
      prompt = buildPrompt(offered, groups, cov);
      long t0 = System.nanoTime();
      LlmClient.Result r = llm.choose(prompt, offered.size());
      latencyMs = (System.nanoTime() - t0) / 1_000_000;
      reply = r.raw;
      if (r.choice >= 1 && r.choice <= offered.size()) {
        choice = r.choice - 1;
      } else {
        status = r.error != null ? r.error : "invalid_reply";
      }
    } else {
      status = "no_chooser";
    }

    StringBuilder sb = new StringBuilder();
    sb.append("{\"decision\":").append(decisions)
      .append(",\"trigger\":\"").append(trigger).append('"')
      .append(",\"chooser\":\"").append(chooser).append('"')
      .append(",\"instr\":").append(fireInstr)
      .append(",\"ms\":").append(fireMs)
      .append(",\"queue\":").append(queue.size())
      .append(",\"covered\":").append(cov.coveredCount())
      .append(",\"excluded\":").append(Json.strings(excludedNow))
      .append(",\"offered\":[");
    for (int i = 0; i < offered.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      String key = offered.get(i);
      sb.append("{\"key\":").append(Json.str(key))
        .append(",\"states\":").append(groups.get(key).size())
        .append(",\"hits\":").append(cov.lineHits(key)).append('}');
    }
    sb.append("],\"choice\":").append(choice + 1)
      .append(",\"status\":\"").append(status).append('"')
      .append(",\"latency_ms\":").append(latencyMs);
    if (prompt != null) {
      sb.append(",\"prompt_chars\":").append(prompt.length())
        .append(",\"prompt\":").append(Json.str(prompt))
        .append(",\"reply\":").append(Json.str(reply == null ? "" : reply));
    }
    sb.append('}');
    log.println(sb);

    if (choice < 0) {
      counterResetInstr = cov.instructions();   // invalid or empty: no focus, counter resets
      return;
    }
    window = decisions;
    windowKey = offered.get(choice);
    windowStartInstr = cov.instructions();
    windowStartCovered = cov.coveredCount();
    for (Entry e : groups.get(windowKey)) {
      e.window = window;
      focus.add(e);
    }
  }

  private void endWindow(String reason, CoverageLog cov) {
    long used = cov.instructions() - windowStartInstr;
    int gained = cov.coveredCount() - windowStartCovered;
    log.println("{\"window_end\":" + window + ",\"reason\":\"" + reason + "\",\"instr_used\":" + used
        + ",\"gained\":" + gained + ",\"instr\":" + cov.instructions() + ",\"ms\":" + cov.elapsedMs() + "}");
    if (gained == 0) {
      excludeNext.add(windowKey);
    }
    for (Entry e : focus) {
      e.window = 0;
    }
    focus.clear();
    window = 0;
    counterResetInstr = cov.instructions();
  }

  // ---------------------------------------------------------------- prompt

  private String buildPrompt(List<String> offered, Map<String, List<Entry>> groups, CoverageLog cov) {
    StringBuilder p = new StringBuilder();
    p.append("A symbolic execution tool is exploring a Java program. Coverage has stalled: ")
     .append("no new code was reached recently. Waiting paths are grouped by the source line they are paused at. ")
     .append("Pick the ONE group most likely to lead to code that has not been executed yet.\n\n");

    Set<MethodInfo> methods = new HashSet<>();
    for (String key : offered) {
      Entry e = groups.get(key).get(0);
      if (e.method != null) {
        methods.add(e.method);
      }
    }
    List<String> uncovered = new ArrayList<>();
    for (MethodInfo mi : methods) {
      Set<Integer> seen = new HashSet<>();
      for (Instruction insn : mi.getInstructions()) {
        int ln = insn.getLineNumber();
        if (ln > 0 && seen.add(ln) && !cov.lineCovered(CoverageLog.lineKey(mi, ln))) {
          uncovered.add(sourceLine(mi, ln));
        }
      }
    }
    p.append("Lines not executed yet (in the same methods):\n");
    if (uncovered.isEmpty()) {
      p.append("  (none in these methods)\n");
    }
    for (int i = 0; i < Math.min(15, uncovered.size()); i++) {
      p.append("  ").append(uncovered.get(i)).append('\n');
    }
    p.append("\nGroups of waiting paths:\n");
    for (int i = 0; i < offered.size(); i++) {
      Entry e = groups.get(offered.get(i)).get(0);
      p.append("  [").append(i + 1).append("] ")
       .append(e.method == null ? "(no program frame)" : sourceLine(e.method, e.line))
       .append("  (").append(groups.get(offered.get(i)).size()).append(" paths");
      if (showHits) {
        // C3 (D51): the number least-visited uses (bytecode instructions executed on this line).
        p.append(", line executed ").append(cov.lineHits(offered.get(i))).append(" times so far");
      }
      p.append(")\n");
    }
    // No concrete number here: an example value ({"group": 2}) anchored the model (decisions.md D46).
    p.append("\nAnswer with JSON only, in the form {\"group\": N}, where N is the number of the chosen group (1 to ")
     .append(offered.size()).append(").");
    return p.toString();
  }

  private String sourceLine(MethodInfo mi, int line) {
    ClassInfo ci = mi.getClassInfo();
    String file = ci.getSourceFileName();
    List<String> lines = file == null ? null : readSource(file);
    String text = lines != null && line >= 1 && line <= lines.size() ? lines.get(line - 1).trim() : "";
    String shortFile = file == null ? ci.getName() : Paths.get(file).getFileName().toString();
    return shortFile + ":" + line + "  " + text;
  }

  private List<String> readSource(String file) {
    if (sourceCache.containsKey(file)) {
      return sourceCache.get(file);
    }
    List<String> lines = null;
    for (String dir : sourceDirs) {
      Path p = Paths.get(dir, file);
      if (Files.exists(p)) {
        try {
          lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
          // fall through: prompt shows file:line without text
        }
        break;
      }
    }
    sourceCache.put(file, lines);
    return lines;
  }
}
