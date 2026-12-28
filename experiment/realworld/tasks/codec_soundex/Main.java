import org.sosy_lab.sv_benchmarks.Verifier;
import org.apache.commons.codec.language.Soundex;
// Driver for decisions.md D56: 8 symbolic chars, one call to Soundex.soundex, exceptions end the path.
public class Main {
  public static void main(String[] args) {
    char[] in = new char[8];
    for (int i = 0; i < in.length; i++) {
      in[i] = Verifier.nondetChar();
    }
    try {
      new Soundex().soundex(new String(in));
    } catch (Exception e) {
      // exceptions (e.g. invalid input) end the path normally
    }
  }
}
