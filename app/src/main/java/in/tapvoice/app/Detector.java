package in.tapvoice.app;

import java.util.Arrays;
import java.util.List;

/** Streaming 16 kHz mono PCM. No audio retained beyond the current 10 ms frame. */
final class Detector {
  static final int RATE = 16000, FRAME = 160, WINDOW = 12;

  static final class Sample {
    final long time;
    final double[] f;
    final double motion;

    Sample(long t, double[] features, double m) {
      time = t;
      f = features;
      motion = m;
    }
  }

  static final class Verdict {
    final boolean accepted;
    final String why;
    final double distance;

    Verdict(boolean a, String w, double d) {
      accepted = a;
      why = w;
      distance = d;
    }
  }

  static final class Model {
    final Sample[] set;
    final double radius, threshold;
    final boolean paired;
    final int matches, positives;
    final double background, tapMedian;

    String encode() {
      StringBuilder out = new StringBuilder(set[0].f.length == 8 ? "v2" : "v1");
      for (Sample e : set) {
        out.append(",").append(e.motion);
        for (double x : e.f) out.append(",").append(x);
      }
      return out.toString();
    }

    static Model decode(String data) {
      String[] fields = data.split(",", -1);
      int stride = "v1".equals(fields[0]) ? 8 : "v2".equals(fields[0]) ? 9 : 0;
      if (stride == 0 || (fields.length != 1 + 4 * stride && fields.length != 1 + 8 * stride))
        return null;
      java.util.ArrayList<Sample> list = new java.util.ArrayList<>();
      try {
        for (int i = 1; i < fields.length; i += stride) {
          double m = Double.parseDouble(fields[i]);
          if (!Double.isFinite(m) || m < 0) return null;
          double[] f = new double[stride - 1];
          for (int j = 0; j < f.length; j++) {
            f[j] = Double.parseDouble(fields[i + j + 1]);
            if (!Double.isFinite(f[j])) return null;
          }
          list.add(new Sample(0, f, m));
        }
        Model model = new Model(list);
        return model.reliableExamples() >= 3 ? model : null;
      } catch (NumberFormatException ignored) {
        return null;
      }
    }

    static final double[] SCALE = {.10, .27, .18, .18, .20, 1.7, .20, .28};

    static double distance(Sample a, Sample b) {
      double d = 0;
      for (int i = 0; i < Math.min(a.f.length, b.f.length); i++) {
        double x = (a.f[i] - b.f[i]) / SCALE[i];
        d += x * x;
      }
      return Math.sqrt(d);
    }

    Model(List<Sample> examples) {
      if (examples.size() != 4 && examples.size() != 8)
        throw new IllegalArgumentException("Expected 3+1 or 5+3 examples");
      positives = examples.size() == 4 ? 3 : 5;
      set = examples.toArray(new Sample[0]);
      double[] nearest = new double[positives],
          mv = new double[positives],
          ambient = new double[set.length - positives];
      Arrays.fill(nearest, Double.POSITIVE_INFINITY);
      for (int i = 0; i < positives; i++) {
        mv[i] = set[i].motion;
        for (int j = 0; j < positives; j++)
          if (i != j) nearest[i] = Math.min(nearest[i], distance(set[i], set[j]));
      }
      for (int i = 0; i < ambient.length; i++) ambient[i] = set[i + positives].motion;
      Arrays.sort(nearest);
      Arrays.sort(mv);
      Arrays.sort(ambient);
      radius = Math.max(1.15, Math.min(3.6, nearest[positives / 2] * 2.35 + .48));
      // Require separation from off-table samples and typical sensor jitter.
      // Place the decision boundary inside the gap, even for low-amplitude surfaces.
      background = ambient[ambient.length - 1];
      tapMedian = mv[positives / 2];
      double minimum =
          Math.max(.004, Math.max(background * 1.15, ambient[ambient.length / 2] * 1.45));
      threshold =
          Math.max(
              minimum, background + .40 * Math.max(0, mv[positives == 3 ? 0 : 1] - background));
      int hits = 0;
      for (double peak : mv) if (peak >= threshold) hits++;
      matches = hits;
      paired = matches >= (positives == 3 ? 3 : 4);
    }

    // Hold each tap out of its own training set to spot ambiguous calibration.
    int reliableExamples() {
      int count = 0;
      for (int i = 0; i < positives; i++) if (score(set[i], false, i).accepted) count++;
      return count;
    }

    Verdict predict(Sample s, boolean useMotion) {
      return score(s, useMotion, -1);
    }

    private Verdict score(Sample s, boolean useMotion, int skip) {
      double a = 1e6, b = a, other = a;
      for (int i = 0; i < set.length; i++) {
        if (i == skip) continue;
        double d = distance(s, set[i]);
        if (i >= positives) other = Math.min(other, d);
        else if (d < a) {
          b = a;
          a = d;
        } else if (d < b) b = d;
      }
      double d = (a + b) / 2;
      if (d > radius) return new Verdict(false, "Unfamiliar sound", d);
      if (d + .14 >= other) return new Verdict(false, "Similar to background", d);
      if (useMotion && paired && s.motion < threshold)
        return new Verdict(false, "No matching vibration", d);
      return new Verdict(true, useMotion && paired ? "Sound + motion matched" : "Sound matched", d);
    }
  }

  private final double[] energy = new double[WINDOW],
      zcr = new double[WINDOW],
      rough = new double[WINDOW];
  private int count, baseline = 90;
  private double low, band, totalPower;
  private int loudFrames;
  static final double ALPHA = 1 - Math.exp(-2 * Math.PI * 350 / RATE);
  private long onset, block;
  private boolean armed = true;
  double floor = .0005, level;

  boolean ready() {
    return baseline <= 0;
  }

  void discard() {
    count = 0;
    armed = false;
  }

  // Returns the feature vector at the end of an event, timestamped at onset.
  Sample push(short[] pcm, long now) {
    double lowPower = 0, sq = 0, delta = 0;
    int changes = 0;
    for (int i = 0; i < FRAME; i++) {
      double v = pcm[i] / 32768.0;
      sq += v * v;
      low += ALPHA * (v - low);
      lowPower += low * low;
      if (i > 0) {
        double diff = (pcm[i] - pcm[i - 1]) / 32768.0;
        delta += diff * diff;
        if ((pcm[i] < 0) != (pcm[i - 1] < 0)) changes++;
      }
    }
    double rms = Math.sqrt(sq / FRAME), trig = Math.max(.00085, floor * 3.5);
    level = Math.min(1, rms / (trig * 1.7));
    if (baseline > 0) {
      baseline--;
      floor += .08 * (rms - floor);
      return null;
    }
    loudFrames = rms > Math.max(.0006, floor * 1.35) ? loudFrames + 1 : 0;
    if (rms < trig * .72) armed = true;
    if (count == 0 && armed && rms > trig && now >= block) {
      onset = now;
      block = now + 175;
      armed = false;
      band = totalPower = 0;
      count = 1;
    }
    if (count == 0) {
      floor += (loudFrames >= 150 ? .08 : rms < floor * 2 ? .027 : .003) * (rms - floor);
      return null;
    }
    int i = count - 1;
    band += lowPower;
    totalPower += sq;
    energy[i] = rms;
    zcr[i] = (double) changes / FRAME;
    rough[i] = Math.sqrt(delta / (sq + 1e-12));
    if (++count <= WINDOW) return null;
    count = 0;
    double sum = 0, z = 0, r = 0, tail = 0, early = 0;
    int peak = 0;
    for (int j = 0; j < WINDOW; j++) {
      double e = energy[j];
      sum += e;
      z += zcr[j] * e;
      r += rough[j] * e;
      if (j >= 4) tail += e;
      if (j < 2) early += e;
      if (e > energy[peak]) peak = j;
    }
    return new Sample(
        onset,
        new double[] {
          z / sum,
          r / sum,
          tail / sum,
          energy[peak] / sum,
          (double) peak / WINDOW,
          Math.log(energy[peak]),
          early / sum,
          Math.min(1, band / (totalPower + 1e-12))
        },
        0);
  }
}
