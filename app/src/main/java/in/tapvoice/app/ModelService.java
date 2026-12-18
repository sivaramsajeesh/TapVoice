package in.tapvoice.app;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import dev.ffmpegkit.llama.LlamaJNI;
import org.json.JSONObject;

/** Isolate native model memory and failures from speech and caregiver sessions. */
public final class ModelService extends Service {
  HandlerThread thread;
  Handler handler;
  Messenger endpoint;
  long handle;
  LlamaJNI engine;

  public void onCreate() {
    super.onCreate();
    thread = new HandlerThread("Inference", android.os.Process.THREAD_PRIORITY_BACKGROUND);
    thread.start();
    handler =
        new Handler(
            thread.getLooper(),
            m -> {
              Bundle b = m.getData();
              Message reply = Message.obtain(null, 1, m.arg1, 0);
              String answer = "";
              try {
                if (engine == null) engine = new LlamaJNI();
                if (handle == 0)
                  handle =
                      engine.nativeLoadModel(
                          LocalModel.file(this).getAbsolutePath(),
                          1536,
                          Math.min(4, Runtime.getRuntime().availableProcessors()),
                          0);
                if (handle != 0) {
                  String json =
                      engine.nativeComplete(
                          handle,
                          b.getString("input"),
                          b.getString("system"),
                          b.getInt("budget", 144),
                          0.2f,
                          .85f,
                          20,
                          42);
                  answer = new JSONObject(json).optString("text", "");
                }
              } catch (Exception | LinkageError | OutOfMemoryError ignored) {
              }
              reply.getData().putString("output", answer);
              try {
                m.replyTo.send(reply);
              } catch (RemoteException ignored) {
              }
              return true;
            });
    endpoint = new Messenger(handler);
  }

  public IBinder onBind(Intent i) {
    return endpoint.getBinder();
  }

  public void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    handler.post(
        () -> {
          if (handle != 0) engine.nativeReleaseModel(handle);
          thread.quitSafely();
        });
    super.onDestroy();
  }
}
