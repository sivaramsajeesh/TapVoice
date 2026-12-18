package in.tapvoice.app;

import android.app.NotificationManager;
import java.util.Arrays;

/** Main-looper ownership transfer. Only immutable configuration and session data survive detach. */
final class ScreenSession implements Capture.Sink, Runnable {
  final ListeningService service;
  final Choice choice = new Choice();
  Talk talk;
  final Rhythm group = new Rhythm();
  Capture mic;
  CareLink link;
  Speech speech;
  Detector.Model model;
  String[] words;
  String question = "";
  boolean unread;
  String lang, status, incoming, outgoing, announcement = "";
  boolean fused, fast, haptic, waiting, withdrawing, delivered, busy, away;
  int pin, mode, speed, index = -1, language;
  long due, opened;
  double[][] bank;

  ScreenSession(ListeningService s) {
    service = s;
  }

  void take(MainActivity a) {
    away = true;
    model = a.model;
    fused = a.fused();
    words = a.words.clone();
    lang = a.lang();
    language = a.language;
    mode = a.mode;
    pin = a.pinned;
    speed = a.SPEED[a.speedIndex];
    bank = a.bank();
    fast = a.fastSend();
    haptic = a.haptic();
    choice.duration = a.choice.duration;
    choice.clear(Capture.time());
    group.reset();
    group.configure(mode == 5 ? a.session().bank : bank);
    index = -1;
    due = Capture.time() + 1100;
    a.choice.clear(a.now());
    a.speech.stop();
    a.speaking = a.cueBusy = false;
    Care c = a.care;
    link = c.link;
    question = a.chat.question;
    unread = a.chat.unread;
    a.chat.unread = false;
    status = c.status;
    incoming = c.incoming;
    outgoing = c.outgoing;
    waiting = c.waiting;
    withdrawing = c.withdrawing;
    delivered = c.delivered;
    c.session++;
    c.link = null;
    Care.Relay.route(link, this::event);
    mic = a.mic;
    a.mic = null;
    if (mic != null) {
      mic.sink = this;
      mic.ignoreBefore = Capture.time() + 500;
      speech = new Speech(service, () -> {});
      busy = false;
      {
        talk = a.session();
        a.talk = null;
        talk.transfer(null, this);
      }
      run();
      service.main.postDelayed(
          () -> {
            if (away && speech != null && !speech.ready) service.finishSession();
          },
          12000);
    } else if (!service.receiver) service.finishSession();
  }

  void restore(MainActivity a) {
    if (!away) return;
    away = false;
    service.main.removeCallbacks(this);
    if (speech != null) speech.close();
    speech = null;
    service.getSystemService(NotificationManager.class).cancel(14);
    Care c = a.care;
    c.link = link;
    a.chat.question = question;
    a.chat.unread = unread;
    unread = false;
    c.status = status;
    c.incoming = incoming;
    c.outgoing = outgoing;
    c.waiting = waiting;
    c.withdrawing = withdrawing;
    c.delivered = delivered;
    if (!announcement.isEmpty()) {
      c.announcement = announcement;
      c.replyIndex = Arrays.asList(Care.SPOKEN_REPLIES[language]).indexOf(announcement);
      announcement = "";
    }
    Care.Relay.route(link, c::event);
    link = null;
    if (service.receiver)
      a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
    a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (mic != null) {
      a.mic = mic;
      mic.sink = a;
      mic.ignoreBefore = a.now() + 450;
      mic = null;
      a.phase = a.LISTEN;
      a.model = model;
      a.next = a.now() + 450;
    }
    a.background = true;
    a.show(service.receiver ? 3 : 0);
    if (talk != null) {
      a.talk = talk;
      talk = null;
      a.talk.transfer(a, null);
    }
  }

  void event(String type, String text) {
    if (!away) {
      if (service.visible != null) service.visible.care.event(type, text);
      return;
    }
    status = text;
    switch (type) {
      case "question":
        question = text;
        unread = true;
        if (talk != null) talk.revokeQuestion();
        status = "Question received · Open Conversation";
        break;
      case "request":
        incoming = text;
        status = "New request";
        service.alert();
        break;
      case "cancelled":
        waiting = withdrawing = delivered = false;
        incoming = outgoing = "";
        service.getSystemService(NotificationManager.class).cancel(14);
        break;
      case "delivered":
        delivered = true;
        status = "Delivered · Awaiting a reply";
        break;
      case "custom":
        waiting = withdrawing = delivered = false;
        outgoing = "";
        announcement = Lex.at(language, Lex.CARE) + " " + text;
        status = announcement;
        break;
      case "ack":
        waiting = withdrawing = delivered = false;
        outgoing = "";
        int n = Arrays.asList(CareLink.REPLIES).indexOf(text);
        announcement = Care.SPOKEN_REPLIES[language][n];
        status = "Caregiver · " + Care.LOCAL_REPLIES[language][n];
        break;
      case "lost":
        question = "";
        unread = false;
        if (talk != null) talk.revokeQuestion();
        status = waiting ? "Disconnected · No acknowledgement" : "Disconnected";
        link = null;
        waiting = withdrawing = delivered = false;
        incoming = outgoing = "";
        if (service.receiver) service.finishSession();
        else announcement = status;
        break;
    }
    if (talk != null && talk.event(type, text)) announcement = "";
  }

  public void failure(String reason) {
    service.finishSession();
  }

  void say(String text, boolean preview) {
    busy = true;
    mic.ignoreBefore = Long.MAX_VALUE;
    Runnable done =
        () -> {
          if (!away || mic == null) return;
          busy = false;
          opened = Capture.time() + 400;
          mic.ignoreBefore = opened;
          due = opened + speed;
          if (preview) {
            choice.lock = opened;
            choice.until = opened + choice.duration;
          }
        };
    if (!speech.say(text, lang, done, service::finishSession)) service.finishSession();
  }

  void result(int n) {
    if (n >= 0) {
      if (link != null && link.request(words[n])) {
        waiting = true;
        outgoing = words[n];
        status = "Sending to caregiver…";
      }
      Feedback.play(service, mic, 2, haptic);
      say(words[n], false);
      index = -1;
    } else if (choice.pending >= 0 && !choice.scheduled) say(words[choice.pending], true);
  }

  void direct(int n, long t) {
    if (fast && choice.pending < 0) {
      choice.schedule(n, Capture.time());
      Feedback.play(service, mic, 1, haptic);
    } else result(choice.choose(n, t, Capture.time()));
  }

  public void sound(Detector.Sample e) {
    if (!away || busy || !model.predict(e, fused).accepted) return;
    if (talk != null && (talk.active || mode == 5)) {
      if (talk.active) talk.tap(e.time);
      else if (speech.ready) talk.idle(group, e.time);
      return;
    }
    if (choice.scheduled) {
      choice.clear(Capture.time());
      Feedback.play(service, mic, 3, haptic);
      return;
    }
    if (mode == 1) Feedback.play(service, mic, 0, haptic);
    if (mode == 3) group.add(e.time);
    else if (mode == 4) direct(pin, e.time);
    else if (mode == 2
        && index >= 0
        && e.time >= opened
        && e.time <= (choice.pending >= 0 ? choice.until : due))
      result(choice.choose(index, e.time, Capture.time()));
    else if (mode == 1) choice.tap(e.time, Capture.time(), speed, true);
  }

  public void run() {
    if (!away || mic == null) return;
    if (fused && !mic.movingData() && mic.worker != null) {
      service.finishSession();
      return;
    }
    long t = Capture.time();
    if (talk != null) {
      if (unread
          && !busy
          && !waiting
          && announcement.isEmpty()
          && speech.ready
          && choice.pending < 0
          && choice.count == 0
          && talk.prefs.getBoolean("autoReadQuestion", true)
          && talk.offerQuestion(question)) unread = false;
      talk.tick();
      if (mode == 5 && !talk.active && group.due(t) && speech.ready) talk.group(group);
    }
    if (!busy && speech.ready && (talk == null || !talk.active)) {
      int old = choice.pending;
      int n = choice.update(t);
      if (n >= 0 || old < 0 && choice.pending >= 0) result(n);
      else if (mode == 3 && group.due(t)) {
        int match = Rhythm.match(group.take(), bank);
        if (match >= 0) direct(match, t);
      } else if (choice.pending < 0 && !announcement.isEmpty()) {
        String msg = announcement;
        announcement = "";
        say(msg, false);
      } else if (mode == 2 && choice.pending < 0 && t >= due + 180) {
        index = (index + 1) % 6;
        say(words[index], false);
      }
    }
    if (away) service.main.postDelayed(this, 75);
  }

  void close() {
    if (talk != null) {
      talk.close();
      talk = null;
    }
    away = false;
    if (mic != null) mic.stop();
    if (link != null) {
      Care.Relay.route(link, null);
      link.close();
    }
    if (speech != null) speech.close();
  }
}
