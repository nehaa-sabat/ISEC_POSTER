package isec;

import gov.nasa.jpf.Config;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Asks a local Ollama model to pick one group. SPF waits for the reply. */
final class LlmClient {
  static final class Result {
    final int choice;      // 1-based, or -1
    final String raw;
    final String error;

    Result(int choice, String raw, String error) {
      this.choice = choice;
      this.raw = raw;
      this.error = error;
    }
  }

  private static final Pattern NUMBER = Pattern.compile("\"group\"\\s*:\\s*(\\d+)");

  private final String url;
  private final String model;
  private final int timeoutMs;
  private final long seed;

  LlmClient(Config config) {
    url = config.getString("isec.llm.url", "http://host.docker.internal:11434/api/generate");
    model = config.getString("isec.llm.model", "qwen2.5-coder:7b");
    timeoutMs = config.getInt("isec.llm.timeout_ms", 120_000);
    seed = config.getLong("isec.llm.seed", 0L);
  }

  Result choose(String prompt, int groups) {
    String body = "{\"model\":" + Json.str(model)
        + ",\"prompt\":" + Json.str(prompt)
        + ",\"stream\":false,\"format\":\"json\",\"keep_alive\":\"60m\""
        + ",\"options\":{\"temperature\":0,\"seed\":" + seed + ",\"num_predict\":32}}";
    try {
      HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
      c.setRequestMethod("POST");
      c.setDoOutput(true);
      c.setConnectTimeout(timeoutMs);
      c.setReadTimeout(timeoutMs);
      c.setRequestProperty("Content-Type", "application/json");
      try (OutputStream os = c.getOutputStream()) {
        os.write(body.getBytes(StandardCharsets.UTF_8));
      }
      int code = c.getResponseCode();
      InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
      ByteArrayOutputStream buf = new ByteArrayOutputStream();
      byte[] chunk = new byte[8192];
      for (int n; in != null && (n = in.read(chunk)) > 0; ) {
        buf.write(chunk, 0, n);
      }
      String json = new String(buf.toByteArray(), StandardCharsets.UTF_8);
      if (code >= 400) {
        return new Result(-1, json, "http_" + code);
      }
      String reply = Json.field(json, "response");
      if (reply == null) {
        return new Result(-1, json, "no_response_field");
      }
      Matcher m = NUMBER.matcher(reply);
      return m.find() ? new Result(Integer.parseInt(m.group(1)), reply, null) : new Result(-1, reply, "invalid_reply");
    } catch (java.net.SocketTimeoutException e) {
      return new Result(-1, "", "timeout");
    } catch (Exception e) {
      return new Result(-1, String.valueOf(e), "error");
    }
  }
}
