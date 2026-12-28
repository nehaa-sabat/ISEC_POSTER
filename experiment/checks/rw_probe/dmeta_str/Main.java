import org.sosy_lab.sv_benchmarks.Verifier;
import org.apache.commons.codec.language.DoubleMetaphone;
public class Main {
  public static void main(String[] args) {
    String s = Verifier.nondetString();
    try { new DoubleMetaphone().doubleMetaphone(s); } catch (Exception e) { }
  }
}
