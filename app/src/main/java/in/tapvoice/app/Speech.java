package in.tapvoice.app;

import android.content.Context;
import android.os.*;
import android.speech.tts.*;
import java.util.*;

final class Speech {
  TextToSpeech tts;
  boolean ready;
  int serial;
  final Handler main = new Handler(Looper.getMainLooper());
  final Runnable refresh;

  Speech(Context context, Runnable onReady) {
    refresh = onReady;
    tts =
        new TextToSpeech(
            context,
            status ->
                main.post(
                    () -> {
                      ready = status == TextToSpeech.SUCCESS;
                      refresh.run();
                    }));
  }

  Voice local(String code) {
    if (!ready) return null;
    try {
      Set<Voice> vs = tts.getVoices();
      if (vs == null) return null;
      Voice fallback = null;
      for (Voice v : vs) {
        if (v.isNetworkConnectionRequired() || !v.getLocale().getLanguage().equals(code)) continue;
        if (v.getFeatures() != null
            && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
        if ("IN".equals(v.getLocale().getCountry())) return v;
        fallback = v;
      }
      return fallback;
    } catch (RuntimeException e) {
      return null;
    }
  }

  boolean say(String words, String code, Runnable done, Runnable fail) {
    Voice v = local(code);
    if (v == null || tts.setVoice(v) != TextToSpeech.SUCCESS) return false;
    int token = ++serial;
    tts.setOnUtteranceProgressListener(
        new UtteranceProgressListener() {
          public void onStart(String id) {}

          private void finish(String id, Runnable r) {
            main.post(
                () -> {
                  if (token == serial && id.equals("p" + token)) {
                    serial++;
                    r.run();
                  }
                });
          }

          public void onDone(String id) {
            finish(id, done);
          }

          public void onError(String id) {
            finish(id, fail);
          }
        });
    if (tts.speak(words, TextToSpeech.QUEUE_FLUSH, null, "p" + token) == TextToSpeech.ERROR)
      return false;
    main.postDelayed(
        () -> {
          if (serial == token) {
            stop();
            fail.run();
          }
        },
        15000);
    return true;
  }

  void stop() {
    serial++;
    if (tts != null) tts.stop();
  }

  void close() {
    stop();
    if (tts != null) tts.shutdown();
    main.removeCallbacksAndMessages(null);
  }
}
