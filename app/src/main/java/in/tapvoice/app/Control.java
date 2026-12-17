package in.tapvoice.app;

import static in.tapvoice.app.MainActivity.*;

import android.app.*;
import android.content.*;
import android.widget.*;
import java.util.Locale;

final class Control {
  static final class Timer {
    long duration = 300000, left = duration, deadline, confirm;
    boolean running;

    void reset() {
      running = false;
      left = duration;
      confirm = 0;
    }

    long remaining(long t) {
      return running ? Math.max(0, deadline - t) : left;
    }

    boolean tick(long t) {
      if (!running || t < deadline) return false;
      running = false;
      left = 0;
      confirm = 0;
      return true;
    }

    void toggle(long t) {
      confirm = 0;
      if (running) left = remaining(t);
      else {
        if (left == 0) left = duration;
        deadline = t + left;
      }
      running = !running;
    }

    boolean restart(long t) {
      if (confirm == 0 || t > confirm) {
        confirm = t + 6000;
        return false;
      }
      reset();
      toggle(t);
      return true;
    }

    void add() {
      confirm = 0;
      if (running) deadline += 60000;
      else left += 60000;
    }
  }

  final Timer timer = new Timer();
  final MainActivity a;
  final Rhythm taps = new Rhythm();
  boolean active, learning;
  CareLink link;
  TextView display, status;
  Button toggle;
  String message = "";

  Control(MainActivity a) {
    this.a = a;
  }

  void close() {
    active = false;
    learning = false;
    taps.reset();
    if (link != null) link.close();
    link = null;
    timer.reset();
  }

  void open(Pairing p) {
    if (a.background
        || a.speaking
        || a.care.link != null
        || a.rhythm.learning >= 0
        || a.mic == null
        || a.phase != LISTEN) {
      a.toast("Finish setup and disconnect Care or screen-off listening first.");
      return;
    }
    a.show(0);
    active = true;
    a.body.removeAllViews();
    a.wave = null;
    a.scroll.scrollTo(0, 0);
    a.text(a.body, "Control", 27, INK, true, 12);
    a.info(a.body, "Communication is paused. Keep this screen open.");
    LinearLayout card = a.panel(INK);
    a.text(card, p == null ? "OFFLINE TIMER" : "PRESENTATION", 13, APRICOT, true, 0);
    display = a.text(card, p == null ? "05:00" : "Connecting…", 38, WHITE, true, 8);
    status = a.text(card, "", 16, APRICOT, true, 6);
    status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
    if (p == null) {
      message = "Two taps to start or pause";
      toggle = a.add(card, a.button("Start", APRICOT, INK, () -> command(2)), 14);
      a.add(
          card,
          a.button(
              "Stop and reset",
              WHITE,
              INK,
              () -> {
                timer.reset();
                learning = false;
                taps.reset();
                message = "Reset";
              }),
          8);
      LinearLayout actions = a.panel(WHITE);
      a.option(
          actions,
          "Connect slide viewer",
          () -> {
            if (timer.running) {
              a.toast("Stop the timer first");
              return;
            }
            a.startActivityForResult(
                new Intent(a, ScanActivity.class).putExtra("slides", true), 63);
          });
      a.option(
          actions,
          "Set duration",
          () -> {
            String[] options = {
              "10 seconds",
              "1 minute",
              "3 minutes",
              "5 minutes",
              "10 minutes",
              "15 minutes",
              "30 minutes",
              "1 hour"
            };
            new AlertDialog.Builder(a)
                .setTitle("Timer duration")
                .setItems(
                    options,
                    (d, n) -> {
                      timer.duration =
                          new long[] {10, 60, 180, 300, 600, 900, 1800, 3600}[n] * 1000;
                      timer.reset();
                      message = "Ready";
                    })
                .show();
          });
      a.option(actions, "Time remaining", this::announce);
      a.option(actions, "Add one minute", () -> command(4));
      a.option(
          actions,
          "Teach +1 minute rhythm",
          () -> {
            learning = true;
            taps.reset();
            message = "Tap 4–6 times, then wait";
          });
      a.info(
          actions,
          "Two taps start, pause or resume. Three taps twice restart. Four even taps or your"
              + " learned rhythm add a minute. Wait for each group to finish.");
    } else {
      a.infoLight(card, "Two taps advance. Three go back.");
      a.add(card, a.button("Next slide", APRICOT, INK, () -> command(2)), 12);
      a.add(card, a.button("Previous slide", WHITE, INK, () -> command(3)), 8);
      CareLink current =
          new CareLink(
              false,
              p.code,
              (type, text) ->
                  a.handler.post(
                      () -> {
                        if (!active || link == null || !link.code.equals(p.code)) return;
                        if (type.equals("position")) a.set(display, "Slide " + text);
                        else if (type.equals("lost")) a.set(display, "Disconnected");
                        a.set(status, type.equals("position") ? "Connected" : text);
                      }),
              p.port());
      link = current;
      link.slides = true;
      link.start(p.address());
    }
    a.option(a.body, "Exit Control", () -> a.show(0));
    tick();
  }

  void announce() {
    long s = (timer.remaining(a.now()) + 999) / 1000;
    if (a.voice && !a.cueBusy)
      a.cue(s / 60 + " minutes " + s % 60 + " seconds remaining", "en", false);
  }

  void command(int n) {
    if (link != null) {
      if (!link.ready) {
        a.set(status, "No connection");
        return;
      }
      if (n == 2 || n == 3) link.queue(n == 2 ? "NEXT" : "PREVIOUS");
      return;
    }
    long now = a.now();
    if (n == 2) {
      timer.toggle(now);
      message = timer.running ? "Running" : "Paused";
      announce();
    } else if (n == 3) {
      if (!timer.restart(now)) {
        message = "Repeat three taps to restart";
        if (a.voice && !a.cueBusy) a.cue(message, "en", false);
        timer.confirm = now + 10000;
      } else message = "Restarted";
    } else if (n == 4) {
      timer.add();
      message = "Added one minute";
      announce();
    }
  }

  void tick() {
    long now = a.now();
    if (taps.due(now)) {
      double[] x = taps.take();
      if (learning) {
        if (x.length >= 3 && x.length <= 5) {
          a.prefs.edit().putString("timerPattern", Rhythm.encode(x)).apply();
          learning = false;
          message = "Rhythm saved";
        } else message = "Try 4–6 taps";
      } else if (x.length == 1 || x.length == 2) command(x.length + 1);
      else if (link == null
          && Rhythm.error(x, Rhythm.decode(a.prefs.getString("timerPattern", "450,450,450"))) < .28)
        command(4);
    }
    if (link != null) return;
    if (timer.tick(now)) {
      message = "Time is up";
      Feedback.play(a, a.mic, 4, true);
    }
    if (timer.confirm != 0 && now > timer.confirm) {
      timer.confirm = 0;
      message = "Restart cancelled";
    }
    long s = (timer.remaining(now) + 999) / 1000;
    a.set(display, String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60));
    a.set(status, taps.times.isEmpty() ? message : "Taps · " + taps.times.size());
    a.set(
        toggle,
        timer.running
            ? "Pause"
            : timer.left == timer.duration || timer.left == 0 ? "Start" : "Resume");
  }
}
