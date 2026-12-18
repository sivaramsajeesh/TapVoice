package in.tapvoice.app;

import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

final class LocalModel implements ServiceConnection {
  static final String URL =
      "https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/50968a4468ef4233ed78cd7c3de230dd1d61a56b/Qwen3-0.6B-Q4_K_M.gguf?download=true";
  static final String HASH = "ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a";
  static final long LENGTH = 396705472;

  static File file(Context c) {
    return new File(c.getNoBackupFilesDir(), "qwen3-0600-q4.gguf");
  }

  static volatile boolean loading, cancel;
  static volatile String status = "";

  static synchronized void install(Context ctx, Uri uri) {
    if (loading) return;
    loading = true;
    cancel = false;
    status = "Preparing model…";
    Context app = ctx.getApplicationContext();
    new Thread(
            () -> {
              android.os.PowerManager.WakeLock wake =
                  app.getSystemService(android.os.PowerManager.class)
                      .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "TapVoice:Model");
              File dest = file(app), temp = new File(dest.getParentFile(), "qwen.part");
              try {
                wake.acquire(15 * 60 * 1000L);
                if (dest.getParentFile().getUsableSpace() < LENGTH + 100000000)
                  throw new IOException("space");
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                long count = 0;
                try (InputStream in =
                        uri == null ? download() : app.getContentResolver().openInputStream(uri);
                    FileOutputStream out = new FileOutputStream(temp)) {
                  byte[] buf = new byte[131072];
                  int n;
                  while ((n = in.read(buf)) != -1) {
                    if (cancel || count + n > LENGTH) throw new IOException();
                    out.write(buf, 0, n);
                    md.update(buf, 0, n);
                    count += n;
                    status =
                        "Installing · "
                            + count * 100 / LENGTH
                            + "%  ("
                            + count / 1000000
                            + " / 397 MB)";
                  }
                  out.getFD().sync();
                }
                StringBuilder digest = new StringBuilder();
                for (byte x : md.digest())
                  digest.append(String.format(Locale.ROOT, "%02x", x & 255));
                if (count != LENGTH || !HASH.equals(digest.toString()))
                  throw new IOException("checksum");
                if (cancel || !temp.renameTo(dest)) throw new IOException();
                status = "Model verified · Ready offline";
              } catch (Exception e) {
                status =
                    cancel
                        ? "Install cancelled"
                        : "space".equals(e.getMessage())
                            ? "Free at least 500 MB and retry."
                            : "checksum".equals(e.getMessage())
                                ? "Incorrect model file. Use the exact Q4_K_M download."
                                : "Install failed. Check connection or import the verified GGUF"
                                    + " file.";
              } finally {
                temp.delete();
                if (wake.isHeld()) wake.release();
                loading = false;
              }
            },
            "ModelInstall")
        .start();
  }

  static InputStream download() throws Exception {
    java.net.URL url = new java.net.URL(URL);
    for (int i = 0; i < 8; i++) {
      if (!url.getProtocol().equals("https")) throw new IOException();
      HttpsURLConnection c = (HttpsURLConnection) url.openConnection();
      c.setConnectTimeout(20000);
      c.setReadTimeout(90000);
      c.setInstanceFollowRedirects(false);
      int result = c.getResponseCode();
      if (result == 200) return c.getInputStream();
      String loc = c.getHeaderField("Location");
      c.disconnect();
      if (result < 300 || result >= 400 || loc == null) throw new IOException();
      url = new java.net.URL(url, loc);
    }
    throw new IOException();
  }

  final Context a;
  final Handler handler = new Handler(Looper.getMainLooper());

  LocalModel(Context a) {
    this.a = a;
  }

  boolean ready() {
    return file(a).length() == LENGTH;
  }

  interface Result {
    void show(String text);
  }

  Messenger remote;
  boolean bound;
  int serial;
  Message pending;
  Result listener;
  final Runnable timeout = () -> fail();
  final Runnable idle = this::close;

  void request(String system, String input, Result callback) {
    request(system, input, 144, callback);
  }

  void request(String system, String input, int budget, Result callback) {
    if (!ready() || listener != null) {
      callback.show("");
      return;
    }
    listener = callback;
    int id = ++serial;
    pending = Message.obtain(null, 1, id, 0);
    pending.getData().putString("input", input);
    pending.getData().putInt("budget", budget);
    pending.getData().putString("system", system);
    pending.replyTo =
        new Messenger(
            new Handler(
                Looper.getMainLooper(),
                m -> {
                  if (m.arg1 == serial && listener != null) {
                    Result fn = listener;
                    listener = null;
                    handler.removeCallbacks(timeout);
                    handler.postDelayed(idle, 60000);
                    fn.show(m.getData().getString("output", ""));
                  }
                  return true;
                }));
    handler.removeCallbacks(idle);
    handler.postDelayed(timeout, 90000);
    try {
      if (remote != null) send();
      else if (!bound) {
        bound = a.bindService(new Intent(a, ModelService.class), this, Context.BIND_AUTO_CREATE);
        if (!bound) fail();
      }
    } catch (RuntimeException e) {
      fail();
    }
  }

  void send() {
    if (pending == null) return;
    try {
      remote.send(pending);
      pending = null;
    } catch (RemoteException e) {
      fail();
    }
  }

  public void onServiceConnected(ComponentName n, IBinder binder) {
    if (bound) {
      remote = new Messenger(binder);
      send();
    }
  }

  public void onServiceDisconnected(ComponentName n) {
    fail();
  }

  public void onBindingDied(ComponentName n) {
    fail();
  }

  void fail() {
    Result fn = listener;
    close();
    if (fn != null) fn.show("");
  }

  void close() {
    serial++;
    listener = null;
    pending = null;
    handler.removeCallbacks(timeout);
    handler.removeCallbacks(idle);
    if (bound) a.unbindService(this);
    bound = false;
    remote = null;
  }
}
