import org.sosy_lab.sv_benchmarks.Verifier;

public class Main {
  public static void main(String[] args) {
    String s = Verifier.nondetString();
    try { char c = Verifier.nondetChar(); String t = new String(new char[]{c}); if (t.charAt(0) == 'A') System.out.println("A"); else System.out.println("other"); if (Character.isLetter(c)) System.out.println("L"); } catch (Exception e) { }
  }
}
