import org.sosy_lab.sv_benchmarks.Verifier;
import org.apache.commons.math3.util.ArithmeticUtils;
// Driver for decisions.md D58: symbolic ints, one call to ArithmeticUtils.lcm, exceptions end the path.
public class Main {
  public static void main(String[] args) {
    int a = Verifier.nondetInt();
    int b = Verifier.nondetInt();
    try {
      ArithmeticUtils.lcm(a, b);
    } catch (Exception e) {
      // exceptions (e.g. invalid input, overflow) end the path normally
    }
  }
}
