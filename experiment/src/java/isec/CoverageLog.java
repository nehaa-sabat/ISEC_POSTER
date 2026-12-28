package isec;

import gov.nasa.jpf.Config;
import gov.nasa.jpf.JPF;
import gov.nasa.jpf.ListenerAdapter;
import gov.nasa.jpf.search.Search;
import gov.nasa.jpf.vm.Instruction;
import gov.nasa.jpf.vm.MethodInfo;
import gov.nasa.jpf.vm.ThreadInfo;
import gov.nasa.jpf.vm.VM;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Coverage monitor. Counts every executed bytecode instruction and logs a row
 * each time an instruction of the program under test is covered for the first
 * time. Also enforces the wall-clock budget (isec.max_seconds).
 *
 * Output CSV columns: instructions, elapsed_ms, covered
 *
 * StallSearch reads the counters through {@link #current()}.
 */
public class CoverageLog extends ListenerAdapter {
  private static final String[] EXCLUDED = {
      "java.", "javax.", "sun.", "jdk.", "com.sun.", "gov.nasa.", "org.sosy_lab.", "isec."};

  private static CoverageLog instance;

  private final PrintWriter out;
  private final long maxNanos;
  private final long start = System.nanoTime();
  private final Set<String> covered = new HashSet<>();
  private final Map<String, int[]> lineHits = new HashMap<>();
  private long instructions = 0;
  private long lastGainInstructions = 0;
  private String stopReason = "finished";
  private boolean ended = false;

  public CoverageLog(Config config, JPF jpf) throws IOException {
    // Autoflush on each row, so the log survives an SPF crash.
    out = new PrintWriter(new BufferedWriter(new FileWriter(config.getString("isec.out", "coverage.csv"))), true);
    maxNanos = config.getLong("isec.max_seconds", 600L) * 1_000_000_000L;
    out.println("instructions,elapsed_ms,covered");
    instance = this;
    startWatchdog(config.getLong("isec.grace_seconds", 30L) * 1_000L);
  }

  /**
   * A single slow solver call can run far past the budget without reaching a point where
   * the budget is checked. After budget + grace, record the end and stop the JVM.
   */
  private void startWatchdog(long graceMs) {
    Thread wd = new Thread(() -> {
      try {
        Thread.sleep(maxNanos / 1_000_000 + graceMs);
      } catch (InterruptedException e) {
        return;
      }
      synchronized (this) {
        if (ended) {
          return;
        }
        out.println("# END," + instructions + "," + elapsedMs() + "," + covered.size() + ",forced_after_budget");
        ended = true;
      }
      Runtime.getRuntime().halt(0);
    }, "isec-watchdog");
    wd.setDaemon(true);
    wd.start();
  }

  public static CoverageLog current() {
    return instance;
  }

  public static boolean isTargetClass(String name) {
    for (String prefix : EXCLUDED) {
      if (name.startsWith(prefix)) {
        return false;
      }
    }
    return true;
  }

  public static String lineKey(MethodInfo mi, int line) {
    return mi.getClassName() + ":" + line;
  }

  public long instructions() {
    return instructions;
  }

  public long lastGainInstructions() {
    return lastGainInstructions;
  }

  public int coveredCount() {
    return covered.size();
  }

  /** How often a source line of the program under test has executed so far. */
  public int lineHits(String key) {
    int[] h = lineHits.get(key);
    return h == null ? 0 : h[0];
  }

  public boolean lineCovered(String key) {
    return lineHits.containsKey(key);
  }

  public long elapsedMs() {
    return (System.nanoTime() - start) / 1_000_000;
  }

  public boolean overBudget() {
    return System.nanoTime() - start > maxNanos;
  }

  /** Record why the run stopped early; StallSearch stops by returning no further state. */
  public void stop(String reason) {
    stopReason = reason;
  }

  @Override
  public void instructionExecuted(VM vm, ThreadInfo ti, Instruction next, Instruction executed) {
    instructions++;
    MethodInfo mi = executed.getMethodInfo();
    if (mi != null && isTargetClass(mi.getClassName())) {
      String key = lineKey(mi, executed.getLineNumber());
      int[] h = lineHits.get(key);
      if (h == null) {
        lineHits.put(key, new int[] {1});
      } else {
        h[0]++;
      }
      if (covered.add(mi.getUniqueName() + ":" + executed.getPosition())) {
        lastGainInstructions = instructions;
        out.println(instructions + "," + elapsedMs() + "," + covered.size());
      }
    }
    // With search.multiple_errors=true, JPF clears this request whenever it records an
    // error, so StallSearch also enforces the budget when it picks the next state.
    if (instructions % 10_000L == 0 && overBudget()) {
      stopReason = "time_budget";
      vm.getSearch().terminate();
    }
  }

  @Override
  public synchronized void searchFinished(Search search) {
    if (ended) {
      return;
    }
    ended = true;
    out.println("# END," + instructions + "," + elapsedMs() + "," + covered.size() + "," + stopReason);
    out.close();
  }
}
