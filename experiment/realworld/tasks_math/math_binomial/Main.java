import org.sosy_lab.sv_benchmarks.Verifier;
import org.apache.commons.math3.util.CombinatoricsUtils;
// Driver for decisions.md D58: symbolic ints, one call to CombinatoricsUtils.binomialCoefficient, exceptions end the path.
public class Main {
  public static void main(String[] args) {
    int n = Verifier.nondetInt();
    int k = Verifier.nondetInt();
    try {
      CombinatoricsUtils.binomialCoefficient(n, k);
    } catch (Exception e) {
      // exceptions (e.g. invalid input, overflow) end the path normally
    }
  }
}
