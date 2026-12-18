package in.tapvoice.app;

import android.hardware.*;
import android.view.WindowManager;
import java.util.ArrayList;

/** Visible Speak screen only. Standby never creates an AudioRecord. */
final class TapSwitch implements SensorEventListener {
  static final int GAP = 490, MIN = 160;

  static final class Sequence {
    int count;
    long last;

    void clear() {
      count = 0;
      last = 0;
    }

    void hit(long time) {
      if (count != 0 && time - last < MIN) return;
      if (count != 0 && time - last > GAP) clear();
      last = time;
      count = Math.min(5, count + 1);
    }

    boolean settled(long now) {
      return count > 0 && now - last > GAP;
    }

    boolean matches() {
      return count == 4;
    }
  }

  final MainActivity a;
  final Sequence seq = new Sequence();
  final ArrayList<Detector.Sample> held = new ArrayList<>();
  SensorManager sensors;
  boolean active, primed;
  long quiet, blocked;
  float x, y, z;

  TapSwitch(MainActivity activity) {
    a = activity;
  }

  boolean enabled() {
    return a.prefs.getBoolean("tapSwitch", false);
  }

  boolean eligible() {
    return a.resumed
        && a.page == 0
        && !a.background
        && !a.story
        && !a.control.active
        && !a.choosingRhythm
        && a.rhythm.learning < 0
        && (a.phase == MainActivity.REST || a.phase == MainActivity.LISTEN)
        && a.model != null
        && a.model.paired
        && enabled()
        && a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == 0;
  }

  void reset() {
    seq.clear();
    held.clear();
    primed = false;
    blocked = a.now() + 550;
  }

  void stop() {
    if (active) {
      sensors.unregisterListener(this);
      if (a.mic == null && !a.care.receiving())
        a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    active = false;
    reset();
  }

  boolean unavailable;

  void sync() {
    if (!eligible()) {
      if (active || seq.count != 0) stop();
      return;
    }
    if (active || unavailable) return;
    sensors = a.getSystemService(SensorManager.class);
    Sensor sensor = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    if (seq.count == 0) reset();
    active = sensor != null && sensors.registerListener(this, sensor, 5000);
    unavailable = !active;
    if (active) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  }

  public void onAccuracyChanged(Sensor s, int n) {}

  public void onSensorChanged(SensorEvent e) {
    if (!active || a.model == null) return;
    long t = e.timestamp / 1000000;
    float dx = e.values[0] - x, dy = e.values[1] - y, dz = e.values[2] - z;
    x = e.values[0];
    y = e.values[1];
    z = e.values[2];
    if (!primed) {
      primed = true;
      quiet = t;
      return;
    }
    if (t < blocked
        || !a.hasWindowFocus()
        || a.speaking
        || a.cueBusy
        || t < a.hold
        || t < a.next && a.mic != null
        || a.mic != null && t < a.mic.ignoreBefore
        || a.now() - t > 250) return;
    double amp = Math.sqrt(dx * dx + dy * dy + dz * dz);
    if (amp < a.model.threshold) {
      return;
    }
    long rest = t - quiet;
    quiet = t;
    if (rest < 75 || amp > Math.max(3, a.model.tapMedian * 8)) return;
    if (seq.settled(t)) tick();
    if (active && !a.cueBusy && !a.speaking && (a.mic == null || t >= a.mic.ignoreBefore))
      seq.hit(t);
  }

  boolean hold(Detector.Sample sample) {
    if (!eligible() || a.mic == null) return false;
    // A recognised onset can arrive before the separate motion listener, or during
    // sensor registration. Never release it to the highlighted action immediately.
    if (seq.settled(sample.time)) {
      tick();
      if (a.mic == null || a.cueBusy || a.speaking || sample.time < a.mic.ignoreBefore) return true;
    }
    seq.hit(sample.time);
    if (held.size() < 8) held.add(sample);
    return true;
  }

  void tick() {
    sync();
    if (!eligible() || seq.count == 0) return;
    boolean menu = a.talking() || a.chat.active;
    boolean scanning = menu || a.mode == 0 || a.mode == 2;
    // A fourth beat wins immediately in single-switch menus. In rhythm modes
    // wait for silence so longer trained shortcuts still work.
    if (!(a.mic != null && scanning && seq.matches()) && !seq.settled(a.now())) return;
    boolean toggle = seq.matches();
    int count = seq.count;
    seq.clear();
    ArrayList<Detector.Sample> batch = new ArrayList<>(held);
    held.clear();
    if (!a.hasWindowFocus() || a.speaking || a.cueBusy || a.now() < a.hold) return;
    if (toggle) {
      stop();
      if (a.mic != null) {
        a.stopListening();
        a.notice = "Microphone off. Four taps to resume.";
        a.show(0);
        Feedback.play(a, null, 3, false);
      } else {
        a.start();
        a.startedByTaps = true;
      }
      return;
    }
    if (scanning) {
      if (count != 1 || batch.size() != 1) return;
      Detector.Sample single = batch.get(0);
      if (a.now() - single.time > 950) return;
      if (a.talking()) a.talk.tap(single.time);
      else if (a.chat.active) a.chat.tap(single.time);
      else a.acceptMovement(single);
      return;
    }
    // A long burst or an incomplete code must not confirm or auto-send a request.
    if (count > 4 && a.mode != 5
        || (count > 1 && count != batch.size())
        || count > 1
            && (a.choice.pending >= 0 && a.mode != 1 && a.mode != 3
                || a.mode == 4
                || a.mode == 0
                || a.mode == 2)) return;
    for (Detector.Sample sample : batch) {
      if (a.speaking || a.cueBusy || a.mic == null || a.choice.scheduled) break;
      a.acceptMovement(sample);
    }
  }
}
