package in.tapvoice.app;

import android.app.*;
import android.content.*;
import android.os.*;

public class ListeningService extends Service {
  static boolean live;
  final Handler main = new Handler(Looper.getMainLooper());

  final class Local extends Binder {
    ListeningService service() {
      return ListeningService.this;
    }
  }

  boolean receiver, ending;
  ScreenSession session;
  MainActivity visible;

  void attach(MainActivity a) {
    if (ending) {
      a.sessionEnded();
      return;
    }
    visible = a;
    if (session == null) session = new ScreenSession(this);
    else session.restore(a);
  }

  void detach(MainActivity a) {
    if (visible == a) {
      visible = null;
      session.take(a);
    }
  }

  void finishSession() {
    if (ending) return;
    ending = true;
    live = false;
    main.removeCallbacksAndMessages(null);
    if (session != null) session.close();
    if (wake != null && wake.isHeld()) wake.release();
    getSystemService(NotificationManager.class).cancel(14);
    stopForeground(STOP_FOREGROUND_REMOVE);
    stopSelf();
    MainActivity a = visible;
    visible = null;
    if (a != null) a.sessionEnded();
  }

  void alert() {
    NotificationManager nm = getSystemService(NotificationManager.class);
    NotificationChannel channel =
        new NotificationChannel("requests", "Care requests", NotificationManager.IMPORTANCE_HIGH);
    channel.enableVibration(true);
    nm.createNotificationChannel(channel);
    nm.notify(
        14,
        new Notification.Builder(this, "requests")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("New TapVoice request")
            .setContentText("Open Care to view and reply")
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    1,
                    new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE))
            .build());
  }

  PowerManager.WakeLock wake;

  public IBinder onBind(Intent i) {
    return new Local();
  }

  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || "stop".equals(i.getAction()) || ending) {
      finishSession();
      return START_NOT_STICKY;
    }
    try {
      receiver = i.getBooleanExtra("receiver", false);
      if (!receiver && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0)
        throw new SecurityException();
      if (!getSystemService(NotificationManager.class).areNotificationsEnabled())
        throw new SecurityException();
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
              .setContentTitle(receiver ? "TapVoice Care" : "TapVoice is listening")
              .setContentText(
                  receiver
                      ? "Receiving requests · microphone off"
                      : "Microphone active for table input")
              .setOngoing(true)
              .setContentIntent(open)
              .addAction(
                  new Notification.Action.Builder(android.R.drawable.ic_media_pause, "Stop", stop)
                      .build())
              .build();
      if (Build.VERSION.SDK_INT >= 30)
        startForeground(
            13,
            n,
            receiver
                ? android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                : android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
      else startForeground(13, n);
      live = true;
      main.postDelayed(
          () -> {
            if (session == null) finishSession();
          },
          5000);
      if (wake == null) {
        wake =
            getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TapVoice:Session");
        wake.acquire(30 * 60 * 1000L);
        if (!receiver)
          main.postDelayed(
              () -> {
                Talk t = visible != null ? visible.talk : session == null ? null : session.talk;
                if (t != null) t.warning();
                else if (session != null && session.away && session.speech != null && !session.busy)
                  session.say(Lex.at(session.language, Lex.EXPIRE), false);
                else if (visible != null && !visible.speaking && !visible.cueBusy)
                  visible.cue(Lex.at(visible.language, Lex.EXPIRE), visible.lang(), false);
              },
              1770000);
        main.postDelayed(this::finishSession, 30 * 60 * 1000L);
      }
    } catch (RuntimeException e) {
      finishSession();
    }
    return START_NOT_STICKY;
  }

  public void onTaskRemoved(Intent i) {
    finishSession();
  }

  public void onDestroy() {
    finishSession();
    super.onDestroy();
  }
}
