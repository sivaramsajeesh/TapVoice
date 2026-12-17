package in.tapvoice.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.hardware.*;
import android.media.*;
import android.os.*;

/**
 * Shared by visible and screen-off sessions. All timestamps use the device elapsed-realtime clock.
 */
final class Capture implements SensorEventListener {
  interface Sink {
    void sound(Detector.Sample sample);

    void failure(String cause);
  }

  final SensorManager sensors;
  final Handler main = new Handler(Looper.getMainLooper());
  volatile Sink sink;
  HandlerThread motion;
  final long[] stamps = new long[96];
  final double[] readings = new double[96];
  int pos;
  float x, y, z;
  volatile long latest, ignoreBefore;
  volatile boolean running = true, ready;
  volatile float level;
  volatile double noise;
  volatile int samples;
  final Thread worker;

  Capture(Context c, Sink callback) {
    this(c, callback, true);
  }

  // Tests can inject feature events through the same Sink without starting hardware.
  Capture(Context c, Sink callback, boolean openHardware) {
    sensors = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
    sink = callback;
    if (!openHardware) {
      worker = null;
      return;
    }
    Sensor s = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    if (s != null) {
      motion = new HandlerThread("TapVoiceMotion");
      motion.start();
      sensors.registerListener(this, s, 5000, new Handler(motion.getLooper()));
    }
    worker = new Thread(this::loop, "TapVoiceAudio");
    worker.start();
  }

  static long time() {
    return SystemClock.elapsedRealtime();
  }

  boolean movingData() {
    return latest != 0 && time() - latest < 700;
  }

  @Override
  public void onAccuracyChanged(Sensor s, int i) {}

  @Override
  public synchronized void onSensorChanged(SensorEvent e) {
    float a = e.values[0], b = e.values[1], c = e.values[2];
    if (latest != 0) {
      stamps[pos] = e.timestamp / 1000000;
      readings[pos] = Math.sqrt((a - x) * (a - x) + (b - y) * (b - y) + (c - z) * (c - z));
      pos = (pos + 1) % stamps.length;
    }
    latest = e.timestamp / 1000000;
    x = a;
    y = b;
    z = c;
  }

  synchronized double recentPeak(long start, long end) {
    double peak = 0;
    for (int i = 0; i < stamps.length; i++)
      if (stamps[i] >= start && stamps[i] <= end) peak = Math.max(peak, readings[i]);
    return peak;
  }

  void dispatch(Detector.Sample s) {
    if (!running || s.time < ignoreBefore || time() - s.time > 490) return;
    double peak = recentPeak(s.time - 100, s.time + 105);
    sink.sound(new Detector.Sample(s.time, s.f, peak));
  }

  void stop() {
    running = false;
    sensors.unregisterListener(this);
    if (motion != null) motion.quitSafely();
    main.removeCallbacksAndMessages(null);
  }

  @SuppressLint("MissingPermission")
  void loop() {
    AudioRecord mic = null;
    try {
      android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
      int mono = AudioFormat.CHANNEL_IN_MONO, fmt = AudioFormat.ENCODING_PCM_16BIT;
      int min = AudioRecord.getMinBufferSize(Detector.RATE, mono, fmt);
      if (min <= 0) throw new IllegalStateException();
      mic =
          new AudioRecord(
              MediaRecorder.AudioSource.VOICE_RECOGNITION,
              Detector.RATE,
              mono,
              fmt,
              Math.max(min * 2, 6400));
      mic.startRecording();
      if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
        throw new IllegalStateException();
      Detector d = new Detector();
      short[] pcm = new short[Detector.FRAME];
      int zero = 0;
      while (running) {
        int n = mic.read(pcm, 0, pcm.length, AudioRecord.READ_BLOCKING);
        if (n != pcm.length) throw new IllegalStateException();
        boolean blank = true;
        for (short v : pcm)
          if (v != 0) {
            blank = false;
            break;
          }
        zero = blank ? zero + 1 : 0;
        if (zero > 380) throw new IllegalStateException();
        long now = time();
        if (now < ignoreBefore) {
          d.discard();
          level = 0;
          continue;
        }
        Detector.Sample event = d.push(pcm, now);
        level = Math.max(level * .85f, (float) d.level);
        noise = d.floor;
        ready = d.ready();
        samples++;
        if (event != null) main.post(() -> dispatch(event));
      }
    } catch (RuntimeException ex) {
      if (running)
        main.post(
            () -> {
              if (running)
                sink.failure(
                    "No microphone signal. Check Android’s mic privacy setting and close other"
                        + " recording apps.");
            });
    } finally {
      if (mic != null) {
        try {
          mic.stop();
        } catch (Exception ignored) {
        }
        mic.release();
      }
    }
  }
}
