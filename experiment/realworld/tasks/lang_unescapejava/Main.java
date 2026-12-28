import org.sosy_lab.sv_benchmarks.Verifier;
import org.apache.commons.lang3.StringEscapeUtils;
// Driver for decisions.md D56: 8 symbolic chars, one call to StringEscapeUtils.unescapeJava, exceptions end the path.
public class Main {
  public static void main(String[] args) {
    char[] in = new char[8];
    for (int i = 0; i < in.length; i++) {
      in[i] = Verifier.nondetChar();
    }
    try {
      StringEscapeUtils.unescapeJava(new String(in));
    } catch (Exception e) {
      // exceptions (e.g. invalid input) end the path normally
    }
  }
}
