package in.tapvoice.app;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class CoreTest {
  Detector.Sample make(boolean tap, int seed, double motion) {
    Random random = new Random(seed);
    Detector d = new Detector();
    Detector.Sample out = null;
    for (int k = 0; k < 130; k++) {
      short[] p = new short[160];
      for (int i = 0; i < 160; i++) {
        int n = (k - 100) * 160 + i;
        double sig =
            tap
                ? Math.sin((.15 + .002 * seed) * n) * Math.exp(-n / 220.0)
                : (random.nextDouble() - .5) * Math.exp(-n / 520.0);
        p[i] = (short) (random.nextInt(6) - 3 + (n < 0 ? 0 : 6000 * sig));
      }
      Detector.Sample event = d.push(p, 10L * k);
      if (event != null) {
        assertNull(out);
        out = event;
      }
    }
    assertNotNull(out);
    assertEquals(1000, out.time);
    return new Detector.Sample(out.time, out.f, motion);
  }

  List<Detector.Sample> training() {
    ArrayList<Detector.Sample> set = new ArrayList<>();
    for (int i = 0; i < 8; i++) set.add(make(i < 5, i, i < 5 ? .31 : .006));
    return set;
  }

  @Test
  public void pairedRecognition() {
    Detector.Model m = new Detector.Model(training());
    assertTrue(m.paired);
    assertEquals(5, m.reliableExamples());
    assertTrue(m.predict(make(true, 7, .3), true).accepted);
    assertFalse(m.predict(make(false, 8, .3), true).accepted);
    assertFalse(m.predict(make(true, 6, .003), true).accepted);
    assertTrue(m.predict(make(true, 6, .003), false).accepted);
  }

  @Test
  public void unreliableMotionFallsBack() {
    List<Detector.Sample> s = training();
    s.set(1, make(true, 2, 0));
    s.set(2, make(true, 3, 0));
    Detector.Model m = new Detector.Model(s);
    assertFalse(m.paired);
    assertTrue(m.predict(make(true, 10, 0), true).accepted);
  }

  @Test
  public void ambiguousCalibration() {
    List<Detector.Sample> s = training();
    for (int i = 0; i < 8; i++) s.set(i, s.get(0));
    assertEquals(0, new Detector.Model(s).reliableExamples());
  }

  @Test
  public void noEventsOnSilence() {
    Detector d = new Detector();
    for (int i = 0; i < 600; i++) assertNull(d.push(new short[160], i * 10L));
  }

  @Test
  public void selectsAtOnsetAndRequiresSecondTap() {
    Choice c = new Choice();
    c.clear(0);
    assertEquals(-1, c.tap(2590, 2710, 2600, false));
    assertEquals(0, c.pending);
    assertEquals(-1, c.tap(2800, 2930, 2600, false));
    assertEquals(0, c.tap(3400, 3510, 2600, false));
    assertEquals(-1, c.pending);
  }

  @Test
  public void expirationAndScanWrap() {
    Choice c = new Choice();
    c.clear(0);
    assertEquals(0, c.index(15600, 2600));
    c.choose(5, 1, 1);
    assertEquals(-2, c.update(8500));
    assertEquals(-1, c.pending);
  }

  @Test
  public void quickMode() {
    Choice c = new Choice();
    c.clear(0);
    c.tap(200, 320, 2600, true);
    c.tap(500, 620, 2600, true);
    assertEquals(-1, c.update(1400));
    assertEquals(0, c.pending);
    c.tap(2200, 2320, 2600, true);
    c.tap(2500, 2620, 2600, true);
    assertEquals(0, c.update(3400));
    c.tap(4000, 4120, 2600, true);
    assertEquals(-2, c.update(4900));
    assertEquals(-1, c.pending);
  }

  @Test
  public void differentChoiceNeverConfirmsPrevious() {
    Choice c = new Choice();
    c.choose(0, 0, 0);
    assertEquals(-1, c.choose(2, 700, 700));
    assertEquals(2, c.pending);
    c.clear(900);
    assertEquals(-1, c.tap(800, 930, 2600, false));
    assertEquals(-1, c.pending);
  }

  @Test
  public void faintButDistinctMotion() {
    List<Detector.Sample> samples = training();
    for (int i = 0; i < 5; i++) samples.set(i, make(true, i, .018));
    Detector.Model m = new Detector.Model(samples);
    assertTrue(m.paired);
    assertTrue(m.threshold > .006 && m.threshold < .018);
    assertFalse(m.predict(make(true, 10, .006), true).accepted);
    assertTrue(m.predict(make(true, 10, .018), true).accepted);
    samples.set(7, make(false, 7, .017));
    assertFalse(new Detector.Model(samples).paired);
  }

  @Test
  public void profileRoundTrip() {
    Detector.Model m = new Detector.Model(training());
    Detector.Model restored = Detector.Model.decode(m.encode());
    assertEquals(m.threshold, restored.threshold, 0);
    assertEquals(m.encode(), restored.encode());
    assertNull(Detector.Model.decode("v1,0"));
    assertNull(Detector.Model.decode(m.encode().replace("0.31", "NaN")));
  }
}
