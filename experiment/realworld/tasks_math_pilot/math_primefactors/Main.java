import org.sosy_lab.sv_benchmarks.Verifier;
import org.apache.commons.math3.primes.Primes;
// Driver for decisions.md D58: symbolic ints, one call to Primes.primeFactors, exceptions end the path.
public class Main {
  public static void main(String[] args) {
    int n = Verifier.nondetInt();
    try {
      Primes.primeFactors(n);
    } catch (Exception e) {
      // exceptions (e.g. invalid input, overflow) end the path normally
    }
  }
}
