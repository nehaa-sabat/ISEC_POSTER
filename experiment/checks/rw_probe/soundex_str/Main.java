import org.sosy_lab.sv_benchmarks.Verifier;
import org.apache.commons.codec.language.Soundex;
public class Main {
  public static void main(String[] args) {
    String s = Verifier.nondetString();
    try { new Soundex().soundex(s); } catch (Exception e) { }
  }
}
