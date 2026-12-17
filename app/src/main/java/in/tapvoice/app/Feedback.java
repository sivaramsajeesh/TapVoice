package in.tapvoice.app;

import android.content.*;
import android.media.*;
import android.os.*;

final class Feedback {
  static void play(Context c, Capture mic, int kind, boolean tactile) {
    int duration = kind == 4 ? 850 : kind == 0 ? 25 : 105;
    if (mic != null)
      mic.ignoreBefore =
          Math.max(mic.ignoreBefore, Capture.time() + duration + (kind == 0 ? 35 : 130));
    try {
      ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_MUSIC, kind == 4 ? 95 : 55);
      tone.startTone(
          new int[] {
                ToneGenerator.TONE_PROP_BEEP,
                ToneGenerator.TONE_PROP_BEEP2,
                ToneGenerator.TONE_PROP_ACK,
                ToneGenerator.TONE_PROP_NACK,
                ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
              }
              [kind],
          duration);
      new Handler(Looper.getMainLooper()).postDelayed(tone::release, duration + 60);
    } catch (RuntimeException ignored) {
    }
    if (tactile)
      try {
        c.getSystemService(Vibrator.class)
            .vibrate(
                VibrationEffect.createOneShot(
                    kind == 0 ? 18 : 45, VibrationEffect.DEFAULT_AMPLITUDE));
      } catch (RuntimeException ignored) {
      }
  }
}
