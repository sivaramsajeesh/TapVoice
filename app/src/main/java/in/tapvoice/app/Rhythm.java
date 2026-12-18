package in.tapvoice.app;

import java.util.*;

final class Rhythm {
  final ArrayList<Long> times = new ArrayList<>();
  final List<double[]> takes = new ArrayList<>();
  static final int MAX_GAP = 2500;
  int learning = -1, target;
  long silence = 1200;

  void begin(int phrase, int count) {
    reset();
    learning = phrase;
    target = count;
    silence = MAX_GAP + 180;
  }

  void configure(double[][] bank) {
    silence = 1200;
    for (double[] gaps : bank)
      for (double gap : gaps)
        silence = Math.max(silence, Math.min(MAX_GAP, (long) (gap * 1.45)) + 180);
  }

  String progress() {
    if (times.isEmpty()) return "Ready · Tap " + target + " times";
    return times.size() + " of " + target + " taps · " + (target - times.size()) + " more";
  }

  static boolean consistent(double[] x, double[] y) {
    if (x.length == 0 || x.length != y.length) return false;
    if (x.length == 1) return Math.max(x[0], y[0]) <= 2.1 * Math.min(x[0], y[0]);
    return error(x, y) < .34;
  }

  void reset() {
    times.clear();
    takes.clear();
    learning = -1;
    target = 0;
    silence = 1200;
  }

  void add(long t) {
    if (times.size() < 7) times.add(t);
  }

  boolean due(long t) {
    return !times.isEmpty() && t - times.get(times.size() - 1) > silence;
  }

  double[] take() {
    double[] gaps = new double[Math.max(0, times.size() - 1)];
    for (int i = 0; i < gaps.length; i++) gaps[i] = times.get(i + 1) - times.get(i);
    times.clear();
    return gaps;
  }

  static boolean overlap(double[] a, double[] b) {
    return a.length == 1 && b.length == 1 || error(a, b) < .56;
  }

  static double error(double[] a, double[] b) {
    if (a.length == 0 || a.length != b.length) return 99;
    double total = 0, ref = 0;
    for (int i = 0; i < a.length; i++) {
      total += a[i];
      ref += b[i];
    }
    double ratio = total / ref, worst = 0;
    for (int i = 0; i < a.length; i++)
      worst = Math.max(worst, Math.abs(Math.log(a[i] / b[i] / Math.sqrt(ratio))));
    return worst;
  }

  static double[] decode(String s) {
    if (s.isEmpty()) return new double[0];
    String[] fields = s.split(",");
    double[] x = new double[fields.length];
    for (int i = 0; i < x.length; i++) x[i] = Double.parseDouble(fields[i]);
    return x;
  }

  static String encode(double[] x) {
    StringBuilder b = new StringBuilder();
    for (double v : x) {
      if (b.length() > 0) b.append(",");
      b.append(Math.round(v));
    }
    return b.toString();
  }

  double[] average() {
    double[] result = new double[takes.get(0).length];
    for (double[] t : takes) for (int i = 0; i < t.length; i++) result[i] += t[i] / takes.size();
    return result;
  }

  static int match(double[] x, double[][] bank) {
    int found = -1;
    for (int i = 0; i < bank.length; i++)
      if (consistent(x, bank[i])) {
        if (found >= 0) return -1;
        found = i;
      }
    return found;
  }
}
