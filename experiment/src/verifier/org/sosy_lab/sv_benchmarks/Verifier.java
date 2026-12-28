package org.sosy_lab.sv_benchmarks;

import gov.nasa.jpf.symbc.Debug;

/**
 * Replacement for the SV-COMP Verifier: inputs become symbolic values in SPF
 * instead of random values. Same public API as the original.
 */
public final class Verifier {
  private static int counter = 0;

  private static String name(String kind) {
    return kind + (counter++);
  }

  public static void assume(boolean condition) {
    Debug.assume(condition);
  }

  public static boolean nondetBoolean() {
    return Debug.makeSymbolicBoolean(name("b"));
  }

  public static byte nondetByte() {
    return Debug.makeSymbolicByte(name("y"));
  }

  public static char nondetChar() {
    return Debug.makeSymbolicChar(name("c"));
  }

  public static short nondetShort() {
    return Debug.makeSymbolicShort(name("s"));
  }

  public static int nondetInt() {
    return Debug.makeSymbolicInteger(name("i"));
  }

  public static long nondetLong() {
    return Debug.makeSymbolicLong(name("l"));
  }

  public static float nondetFloat() {
    return (float) Debug.makeSymbolicReal(name("f"));
  }

  public static double nondetDouble() {
    return Debug.makeSymbolicReal(name("d"));
  }

  public static String nondetString() {
    return Debug.makeSymbolicString(name("str"));
  }

  public static <T> T nondetObject(Class<T> type, ObjectFactory<T> factory) {
    return factory.createObject();
  }
}
