package isec;

import java.util.Collection;

/** Minimal JSON helpers; avoids adding a library to JPF's classpath. */
final class Json {
  private Json() {
  }

  static String str(String s) {
    StringBuilder b = new StringBuilder("\"");
    for (char c : s.toCharArray()) {
      switch (c) {
        case '"': b.append("\\\""); break;
        case '\\': b.append("\\\\"); break;
        case '\n': b.append("\\n"); break;
        case '\r': b.append("\\r"); break;
        case '\t': b.append("\\t"); break;
        default:
          if (c < 0x20) {
            b.append(String.format("\\u%04x", (int) c));
          } else {
            b.append(c);
          }
      }
    }
    return b.append('"').toString();
  }

  static String strings(Collection<String> items) {
    StringBuilder b = new StringBuilder("[");
    for (String s : items) {
      if (b.length() > 1) {
        b.append(',');
      }
      b.append(str(s));
    }
    return b.append(']').toString();
  }

  /** Value of a top-level string field, e.g. "response" in an Ollama reply; null if absent. */
  static String field(String json, String name) {
    int i = json.indexOf("\"" + name + "\"");
    if (i < 0) {
      return null;
    }
    i = json.indexOf('"', json.indexOf(':', i) + 1);
    if (i < 0) {
      return null;
    }
    StringBuilder b = new StringBuilder();
    for (int j = i + 1; j < json.length(); j++) {
      char c = json.charAt(j);
      if (c == '"') {
        return b.toString();
      }
      if (c == '\\' && j + 1 < json.length()) {
        char n = json.charAt(++j);
        switch (n) {
          case 'n': b.append('\n'); break;
          case 't': b.append('\t'); break;
          case 'r': b.append('\r'); break;
          case 'u':
            b.append((char) Integer.parseInt(json.substring(j + 1, j + 5), 16));
            j += 4;
            break;
          default: b.append(n);
        }
      } else {
        b.append(c);
      }
    }
    return null;
  }
}
