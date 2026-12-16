package in.tapvoice.app;

import android.app.*;
import android.content.*;
import android.os.*;

public class ListeningService extends Service {
  static Runnable stopped;
  PowerManager.WakeLock wake;

  public IBinder onBind(Intent i) {
    return null;
  }

  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || "stop".equals(i.getAction()) || stopped == null) {
      stopSelf();
      return START_NOT_STICKY;
    }
    try {
      NotificationManager nm = getSystemService(NotificationManager.class);
      nm.createNotificationChannel(
          new NotificationChannel(
              "listen", "Listening session", NotificationManager.IMPORTANCE_LOW));
      PendingIntent stop =
          PendingIntent.getService(
              this,
              0,
              new Intent(this, ListeningService.class).setAction("stop"),
              PendingIntent.FLAG_IMMUTABLE);
      PendingIntent open =
          PendingIntent.getActivity(
              this,
              1,
              new Intent(this, MainActivity.class)
                  .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP),
              PendingIntent.FLAG_IMMUTABLE);
      Notification n =
          new Notification.Builder(this, "listen")
              .setSmallIcon(android.R.drawable.ic_btn_speak_now)
              .setContentTitle("TapVoice is listening")
              .setContentText("Microphone active for table input")
              .setOngoing(true)
              .setContentIntent(open)
              .addAction(
                  new Notification.Action.Builder(
                          android.R.drawable.ic_media_pause, "Stop listening", stop)
                      .build())
              .build();
      startForeground(13, n);
      if (wake == null) {
        wake =
            getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TapVoice:Session");
        wake.acquire(30 * 60 * 1000L);
        new Handler(getMainLooper()).postDelayed(() -> stopSelf(id), 30 * 60 * 1000L);
      }
    } catch (RuntimeException e) {
      stopSelf();
    }
    return START_NOT_STICKY;
  }

  public void onTaskRemoved(Intent i) {
    stopSelf();
  }

  public void onDestroy() {
    if (wake != null && wake.isHeld()) wake.release();
    Runnable r = stopped;
    stopped = null;
    if (r != null) r.run();
    super.onDestroy();
  }
}
