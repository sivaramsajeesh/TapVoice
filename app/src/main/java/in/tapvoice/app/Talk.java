package in.tapvoice.app;

import static in.tapvoice.app.Lex.*;
import static in.tapvoice.app.MainActivity.INK;
import static in.tapvoice.app.MainActivity.WHITE;

import android.content.*;
import android.widget.*;
import java.util.*;

/** Main thread only. Callbacks capture the controller, never a detached screen. */
final class Talk {
  MainActivity ui;
  ScreenSession bg;
  final Context app;
  final SharedPreferences prefs;
  final LocalModel engine;
  final int l, speed;
  final long window;
  final String lang;
  final String[] board;
  final List<Integer> ids = new ArrayList<>();
  final double[][] bank;
  final List<String> labels = new ArrayList<>(),
      bits = new ArrayList<>(),
      history = new ArrayList<>();
  final List<Runnable> actions = new ArrayList<>();
  final Deque<String> notices = new ArrayDeque<>();
  String title = "", pending = "", typed = "", source = "", last = "", reply = "";
  TextView current;
  int index, round, serial, topic = -1, base = -1, variation;
  boolean active, busy, thinking, follow, waitingReply, needsRead, closing, quiet;
  long open, end, expires, limit;
  CareLink destination;

  Talk(MainActivity a) {
    ui = a;
    app = a.getApplicationContext();
    prefs = a.prefs;
    engine = new LocalModel(app);
    l = a.language;
    lang = a.lang();
    speed = MainActivity.SPEED[a.speedIndex];
    window = a.choice.duration;
    board = a.words.clone();
    List<double[]> saved = new ArrayList<>();
    if (prefs.getBoolean("shortcuts", true))
      for (int id : ids(prefs, l)) {
        double[] x = Rhythm.decode(prefs.getString(a.rhythmKey(id), ""));
        if (x.length > 0 && !(a.tapSwitch.enabled() && reserved(x))) {
          ids.add(id);
          saved.add(x);
        }
      }
    bank = saved.toArray(new double[0][]);
  }

  static boolean reserved(double[] x) {
    return x.length == 3 && x[0] <= TapSwitch.GAP && x[1] <= TapSwitch.GAP && x[2] <= TapSwitch.GAP;
  }

  Capture mic() {
    return ui != null ? ui.mic : bg.mic;
  }

  Speech voice() {
    return ui != null ? ui.speech : bg.speech;
  }

  CareLink link() {
    return ui != null ? ui.care.link : bg.link;
  }

  boolean waiting() {
    return ui != null ? ui.care.waiting : bg.waiting;
  }

  String t(int i) {
    return at(l, i);
  }

  long now() {
    return Capture.time();
  }

  void idle(Rhythm r, long time) {
    if (active || busy || time < open) return;
    if (bank.length == 0) start(-1);
    else r.add(time);
  }

  void group(Rhythm r) {
    double[] x = r.take();
    int i = Rhythm.match(x, bank);
    if (x.length == 0) start(-1);
    else if (i >= 0) start(ids.get(i));
    else tone(3);
  }

  void tone(int n) {
    Feedback.play(app, mic(), n, ui != null ? ui.haptic() : bg.haptic);
  }

  void start(int id) {
    if (active || busy) return;
    if (expires != 0 && expires <= now()) close();
    if (ui != null) {
      ui.tapSwitch.stop();
      ui.rhythm.reset();
      ui.choice.clear(now());
    }
    active = true;
    tone(2);
    if (expires > now() && id < 0 && !labels.isEmpty()) {
      expires = 0;
      draw();
      say(t(RESUME), this::read);
      return;
    }
    clearDraft();
    expires = 0;
    if (id < 0) home();
    else if (id < 6) {
      String phrase = board[id].trim();
      if (phrase.equalsIgnoreCase(MainActivity.NEEDS[l][1])) concept(20);
      else if (phrase.equalsIgnoreCase(MainActivity.NEEDS[l][3])) concept(30);
      else {
        base = id;
        bits.add(phrase);
        generate(false);
      }
    } else if (id < 20) topic(id - 6);
    else concept(id);
  }

  // Only the current question may own a draft. A replacement invalidates all older callbacks.
  String inbound = "";
  boolean intro, repeatOnAttach, questionVoiceMissing;

  void revokeQuestion() {
    if (inbound.isEmpty()) return;
    inbound = "";
    intro = repeatOnAttach = questionVoiceMissing = false;
    leave(false);
  }

  boolean offerQuestion(String q) {
    if (q.isEmpty()
        || closing
        || busy
        || waitingReply
        || active && (!follow || thinking || !pending.isEmpty() || needsFollow)
        || !notices.isEmpty()) return false;
    if (ui != null) {
      ui.tapSwitch.stop();
      ui.rhythm.reset();
      ui.choice.clear(now());
      ui.cueIndex = -1;
    } else {
      bg.group.times.clear();
      bg.choice.clear(now());
      bg.index = -1;
    }
    clearDraft();
    expires = 0;
    active = true;
    inbound = q;
    tone(1);
    speakQuestion();
    return true;
  }

  String questionTitle() {
    int language = 0;
    for (int i = 1; i < 4; i++) if (Drafts.script(inbound, i)) language = i;
    return new String[] {
              "Your caregiver asks. ",
              "देखभालकर्ता पूछते हैं। ",
              "പരിചാരകൻ ചോദിക്കുന്നു. ",
              "பராமரிப்பாளர் கேட்கிறார். "
            }
            [language]
        + inbound;
  }

  void speakQuestion() {
    menu(questionTitle());
    intro = true;
    questionVoiceMissing = false;
    draw();
    say(
        title,
        () -> {
          intro = false;
          questionVoiceMissing = quiet;
          if (quiet || !engine.ready() || Drafts.sensitive(inbound)) {
            answers("");
            return;
          }
          thinking = true;
          draw();
          say(
              t(WAIT),
              () -> {
                limit = now() + 8000;
                arm(8000);
                int stamp = serial;
                engine.request(
                    Drafts.REPLY + Drafts.NAMES[l] + ".",
                    Drafts.input("Question: " + inbound),
                    l == 0 ? 52 : 96,
                    raw -> {
                      if (stamp != serial || !active || !thinking || inbound.isEmpty()) return;
                      thinking = false;
                      answers(now() >= limit ? "" : raw);
                    });
              });
        });
  }

  void answers(String raw) {
    menu(questionTitle());
    List<String> ai = Drafts.parse(raw, inbound, l);
    source =
        questionVoiceMissing
            ? "Question voice unavailable · Install an offline voice or use touch"
            : ai.isEmpty() ? "Built-in · Offline" : "Qwen + built-in · On device";
    Set<String> choices = new LinkedHashSet<>(ai);
    choices.addAll(Drafts.fallback(inbound, l));
    choices.add(Drafts.AGAIN[l]);
    for (String v : choices) offer(v);
    add(
        new String[] {
              "Hear the question again",
              "सवाल दोबारा सुनें",
              "ചോദ്യം വീണ്ടും കേൾക്കുക",
              "கேள்வியை மீண்டும் கேளுங்கள்"
            }
            [l],
        this::speakQuestion);
    add(OTHER, this::home);
    add(FINISH, () -> leave(false));
    add(STOP, this::stop);
    draw();
    read();
  }

  void clearDraft() {
    inbound = "";
    intro = repeatOnAttach = questionVoiceMissing = false;
    bits.clear();
    typed = "";
    topic = base = -1;
    variation = 0;
    source = "";
    follow = false;
  }

  void interrupt() {
    speakingNotice = null;
    serial++;
    busy = false;
    needsRead = false;
    open = Long.MAX_VALUE;
    if (voice() != null) voice().stop();
    if (thinking) engine.close();
    completing = false;
    thinking = false;
    pending = "";
    destination = null;
    if (mic() != null) mic().ignoreBefore = now() + 350;
  }

  void close() {
    interrupt();
    active = false;
    expires = 0;
    current = null;
    engine.close();
    history.clear();
    labels.clear();
    actions.clear();
    notices.clear();
    clearDraft();
    last = reply = "";
    terminal = waitingReply = needsFollow = false;
  }

  void leave(boolean keep) {
    interrupt();
    active = false;
    open = now() + 450;
    current = null;
    if (keep) expires = now() + 60000;
    else {
      close();
      open = now() + 450;
    }
    if (ui != null) ui.show(0);
  }

  void stop() {
    closing = true;
    interrupt();
    tone(3);
    say(
        t(STOP),
        () -> {
          if (ui != null) {
            ui.stopListening();
            ui.show(0);
          } else bg.service.finishSession();
        });
  }

  void transfer(MainActivity a, ScreenSession b) {
    boolean wasThinking = thinking;
    boolean replay = !inbound.isEmpty() && (intro || wasThinking || repeatOnAttach);
    boolean wasCompleting = completing;
    boolean wasPreview = !pending.isEmpty();
    if (busy && speakingNotice != null) notices.addFirst(speakingNotice);
    speakingNotice = null;
    interrupt();
    current = null;
    ui = a;
    bg = b;
    if (active) {
      if (closing) {
        if (ui != null) ui.stopListening();
        else bg.service.finishSession();
        return;
      }
      if (replay) {
        repeatOnAttach = true;
        needsRead = true;
        draw();
        return;
      }
      if (wasThinking && wasCompleting) {
        completing = false;
        spell();
        return;
      }
      if (wasThinking) {
        source = "Offline";
        suggestions(Collections.emptyList());
      } else {
        if (wasPreview) notices.add(t(CANCEL));
        if (needsFollow && notices.isEmpty()) {
          followup();
          return;
        }
        draw();
        needsRead = true;
      }
    } else open = now() + 450;
  }

  void say(String text, Runnable done) {
    int stamp = ++serial;
    busy = true;
    open = Long.MAX_VALUE;
    if (mic() != null) mic().ignoreBefore = Long.MAX_VALUE;
    if (current != null) current.setText(text);
    Runnable after =
        () -> {
          if (stamp != serial) return;
          busy = false;
          if (mic() != null) mic().ignoreBefore = now() + 350;
          done.run();
        };
    Runnable failed =
        () -> {
          quiet = true;
          after.run();
        };
    String code = l != 0 && Drafts.script(text, 0) && !Drafts.script(text, l) ? "en" : lang;
    if (intro)
      for (int i = 1; i < 4; i++) if (Drafts.script(inbound, i)) code = MainActivity.CODES[i];
    if (ui != null && !ui.voice || voice() == null || !voice().say(text, code, after, failed))
      failed.run();
  }

  void arm(long duration) {
    if (!notices.isEmpty()) {
      announce();
      return;
    }
    tone(0);
    open = now() + 160;
    end = open + duration;
    if (mic() != null) mic().ignoreBefore = open;
    if (quiet && current != null) current.append("\nOffline voice unavailable · Touch only");
  }

  boolean terminal;
  String speakingNotice;

  void announce() {
    if (busy || notices.isEmpty()) return;
    String s = notices.remove();
    speakingNotice = s;
    tone(s.equals(t(DELIVERED)) ? 2 : 1);
    say(
        s,
        () -> {
          speakingNotice = null;
          if (!notices.isEmpty()) announce();
          else if (terminal) leave(false);
          else if (needsFollow) {
            needsFollow = false;
            followup();
          } else if (active) read();
          else open = now() + 450;
        });
  }

  void read() {
    if (!active || busy) return;
    needsRead = false;
    if (!notices.isEmpty()) {
      announce();
      return;
    }
    if (thinking) {
      arm(8000);
      return;
    }
    if (labels.isEmpty()) return;
    quiet = false;
    say(labels.get(index), () -> arm(speed));
  }

  void tick() {
    long n = now();
    if (!active) {
      if (expires != 0 && n >= expires) {
        close();
        open = n;
      }
      return;
    }
    if (busy || closing || (bg != null || needsRead) && !voice().ready) return;
    if (needsRead) {
      if (repeatOnAttach) {
        repeatOnAttach = false;
        speakQuestion();
        return;
      }
      read();
      return;
    }
    if (thinking) {
      if (n >= limit) fallback();
      return;
    }
    if (n <= end + 180 || open == Long.MAX_VALUE) return;
    if (!pending.isEmpty()) {
      cancel();
      return;
    }
    if (++index >= labels.size()) {
      index = 0;
      if (++round >= 2) {
        round = 0;
        leave(true);
        return;
      }
    }
    read();
  }

  void tap(long time) {
    if (!active || busy || quiet || questionVoiceMissing || time < open || time > end) return;
    if (thinking) fallback();
    else if (!pending.isEmpty()) confirm();
    else select(index);
  }

  void select(int n) {
    if (!active
        || closing
        || thinking
        || !pending.isEmpty()
        || n < 0
        || n >= actions.size()
        || speakingNotice != null) return;
    Runnable action = actions.get(n);
    interrupt();
    tone(1);
    action.run();
  }

  void menu(String heading) {
    interrupt();
    title = heading;
    labels.clear();
    actions.clear();
    index = round = 0;
    quiet = false;
  }

  void add(String label, Runnable fn) {
    labels.add(label);
    actions.add(fn);
  }

  void add(int key, Runnable fn) {
    add(t(key), fn);
  }

  void offer(String v) {
    add(v, () -> preview(v));
  }

  void scan(Runnable back) {
    if (back != null) {
      add(BACK, back);
      add(RESET, this::home);
    }
    add(FINISH, () -> leave(false));
    add(STOP, this::stop);
    draw();
    if (bg != null && !voice().ready) needsRead = true;
    else say(title, this::read);
  }

  void draw() {
    if (ui == null) return;
    ui.body.removeAllViews();
    ui.scroll.scrollTo(0, 0);
    ui.text(ui.body, title, 25, INK, true, 10);
    LinearLayout hero = ui.panel(INK);
    current = ui.text(hero, "…", 22, WHITE, true, 0);
    if (!source.isEmpty()) ui.text(hero, source, 14, WHITE, false, 8);
    if (!last.isEmpty() && !last.equals(title)) ui.info(ui.body, last);
    if (thinking) {
      ui.option(ui.body, t(CONTINUE), this::fallback);
      ui.option(ui.body, t(RESET), this::home);
      return;
    }
    if (!pending.isEmpty()) {
      ui.option(
          ui.body,
          t(CONFIRM),
          () -> {
            if (!busy && now() >= open && now() <= end) confirm();
          });
      ui.option(ui.body, t(CANCEL), this::cancel);
      return;
    }
    for (int i = 0; i < labels.size(); i++) {
      int n = i;
      ui.option(ui.body, labels.get(i), () -> select(n));
    }
  }

  String usage(int id) {
    return "use.talk." + l + "." + id + ".";
  }

  int period() {
    return Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 6;
  }

  int score(int id) {
    int sum = 0;
    for (int j = 0; j < 4; j++) sum += prefs.getInt(usage(id) + j, 0) * (period() == j ? 3 : 1);
    return sum;
  }

  int templateId(String text) {
    if (base < 20 || bits.size() != 1) return -1;
    int i = templates(l, bits).indexOf(text);
    return i < 0 ? -1 : 1000 + base * 10 + i;
  }

  void count(int id) {
    if (id < 0 || !prefs.getBoolean("learnChoices", false)) return;
    String k = usage(id) + period();
    prefs.edit().putInt(k, prefs.getInt(k, 0) + 1).apply();
  }

  void ranked(List<Integer> list, boolean top) {
    if (prefs.getBoolean("learnChoices", false))
      list.sort((x, y) -> Integer.compare(score(y), score(x)));
    for (int id : list)
      add(
          label(prefs, l, id),
          () -> {
            if (top) topic(id - 6);
            else concept(id);
          });
  }

  void withdraw() {
    if (ui != null) ui.care.withdraw();
    else if (link() != null && link().withdraw()) bg.withdrawing = true;
    if (!(ui != null ? ui.care.withdrawing : bg.withdrawing)) {
      read();
      return;
    }
    waitingReply = true;
    needsFollow = false;
    notices.clear();
    menu(
        new String[] {
              "Withdrawing message…",
              "संदेश वापस ले रहे हैं",
              "സന്ദേശം പിൻവലിക്കുന്നു",
              "செய்தி திரும்பப் பெறப்படுகிறது"
            }
            [l]);
    last = source = "";
    draw();
    if (current != null) current.setText(title);
  }

  void home() {
    clearDraft();
    menu(t(TOPIC));
    if (waiting() && !(ui != null ? ui.care.withdrawing : bg.withdrawing))
      add(WITHDRAW, this::withdraw);
    List<Integer> list = new ArrayList<>();
    for (int i = 6; i < 14; i++) list.add(i);
    ranked(list, true);
    if (ids(prefs, l).stream().anyMatch(i -> i >= 100)) add(topics(l)[8], () -> topic(8));
    add(ASK, this::questions);
    add(SPELL, this::spell);
    scan(null);
  }

  void questions() {
    menu(t(ASK));
    for (String q : QUESTIONS[l].split("[|]")) offer(q);
    add(SPELL, this::spell);
    scan(this::home);
  }

  void topic(int n) {
    clearDraft();
    topic = n;
    menu(topics(l)[n]);
    List<Integer> list = new ArrayList<>();
    for (int id : ids(prefs, l)) if (id >= 20 && (id - 20) / 10 == n) list.add(id);
    ranked(list, false);
    scan(this::home);
  }

  void concept(int id) {
    clearDraft();
    base = id;
    topic = (id - 20) / 10;
    bits.add(label(prefs, l, id));
    generate(false);
  }

  boolean boardDraft() {
    return base >= 0 && base < 6 && !bits.isEmpty();
  }

  boolean breakDraft() {
    return boardDraft() && bits.get(0).equalsIgnoreCase(MainActivity.DEFAULTS[l][3]);
  }

  String shortBreak() {
    return new String[] {"Short", "छोटा", "ചെറിയ", "சிறிய"}[l];
  }

  String boardSuggestion() {
    if (l != 0 || !breakDraft()) return exact(bits);
    StringBuilder b =
        new StringBuilder(bits.contains("Short") ? "I need a short break" : "I need a break");
    for (String part : bits.subList(1, bits.size()))
      if (!part.equals("Short")) b.append(" ").append(part.toLowerCase(Locale.ROOT));
    return b.append(".").toString();
  }

  void details() {
    menu(t(DETAIL) + " · " + exact(bits));
    int[] order =
        base == 30
            ? new int[] {6, 7, 16, 17}
            : base == 70
                ? new int[] {8, 9, 14, 15}
                : topic == 3 ? new int[] {10, 5, 4} : new int[] {0, 1, 2, 3, 4};
    String[] list = DETAILS[l].split("[|]");
    Set<String> all = new LinkedHashSet<>();
    if (boardDraft()) {
      if (breakDraft()) all.add(shortBreak());
      if (!bits.contains(list[4]) && !bits.contains(list[5])) {
        all.add(list[5]);
        all.add(list[4]);
      }
      all.add(list[18]);
    } else {
      for (int i : order) all.add(list[i]);
      Collections.addAll(all, list);
    }
    for (String x : all)
      if (!bits.contains(x))
        add(
            x,
            () -> {
              bits.add(x);
              generate(false);
            });
    add(OTHER, this::spell);
    scan(() -> generate(false));
  }

  void generate(boolean next) {
    if (next) variation++;
    else variation = 0;
    follow = false;
    askModel();
  }

  void askModel() {
    menu(exact(bits));
    source = "";
    if (!engine.ready() || bits.isEmpty() || Drafts.sensitive(exact(bits))) {
      suggestions(Collections.emptyList());
      return;
    }
    thinking = true;
    draw();
    say(
        t(WAIT),
        () -> {
          limit = now() + 8000;
          arm(8000);
          int stamp = serial;
          String prompt =
              "Write three different short "
                  + Drafts.NAMES[l]
                  + " "
                  + (follow ? "follow-up messages" : "first person requests or questions")
                  + ". One per line. Include all chosen words. No medical, consent or urgent"
                  + " content. No commentary.";
          String data =
              "Recent confirmed: "
                  + String.join(" / ", history)
                  + "\nChosen: "
                  + exact(bits)
                  + "\nAlternatives: "
                  + variation;
          engine.request(
              prompt,
              Drafts.input(data),
              l == 0 ? 52 : 96,
              raw -> {
                if (stamp != serial || !thinking || !active) return;
                thinking = false;
                suggestions(now() >= limit ? Collections.emptyList() : validated(raw, bits, l));
              });
        });
  }

  static List<String> validated(String raw, List<String> bits, int l) {
    List<String> clean = new ArrayList<>();
    String x = exact(bits).toLowerCase(Locale.ROOT);
    if (Drafts.sensitive(x)) return clean;
    String safe =
        new String[] {
              "i me my we you your the a an some am is it please can could would like want need"
                  + " have get bring more less another give help with to for of about talk speak"
                  + " call when will visit adjust raise lower remove turn up down on off open close"
                  + " change move sit here there later now thank that this feel may do how are"
                  + " today also again and refill bottle cold warm water softer louder play read"
                  + " see tell time free ready",
              "मुझे चाहिए कृपया लाएँ क्या आप मेरी मेरा मेरे लिए से बात कर सकते हैं और पर दें अभी"
                  + " थोड़ा एक है",
              "എനിക്ക് വേണം ദയവായി തരാമോ എനിക്കു കുറച്ച് സംസാരിക്കാമോ",
              "எனக்கு வேண்டும் தயவுசெய்து கொடுங்கள் முடியுமா பற்றி பேசலாமா"
            }
            [l];
    Set<String> allowed = new HashSet<>(Arrays.asList((safe + " " + x).split("\\s+")));
    for (String sentence : Drafts.parse(raw, "", l)) {
      String lower = sentence.toLowerCase(Locale.ROOT);
      boolean ok = !Drafts.sensitive(lower) && !lower.equals(x);
      for (String bit : bits) if (!lower.contains(bit.toLowerCase(Locale.ROOT))) ok = false;
      for (String token : lower.replaceAll("[.,?!।]", " ").trim().split("\\s+"))
        if (!allowed.contains(token)) ok = false;
      if (ok && !clean.contains(sentence)) clean.add(sentence);
    }
    return clean;
  }

  void fallback() {
    if (!thinking) return;
    if (!inbound.isEmpty()) {
      interrupt();
      answers("");
      return;
    }
    if (completing) {
      interrupt();
      spell();
      return;
    }
    interrupt();
    suggestions(Collections.emptyList());
  }

  void suggestions(List<String> ai) {
    menu(follow ? t(RELATED) : exact(bits));
    source = ai.isEmpty() ? "Built-in · Offline" : "Qwen · On device";
    if (follow) {
      offer(words(l, 7)[0]);
      for (String s : ai) offer(s);
      if (l == 0 && base == 20) offer("Please bring cold water.");
      offer(
          new String[] {
                "When you are free, please.",
                "जब आप खाली हों।",
                "സമയം കിട്ടുമ്പോൾ മതി.",
                "நேரம் இருக்கும்போது போதும்."
              }
              [l]);
      add(NEW, this::home);
      if (!bits.isEmpty())
        add(
            ADD,
            () -> {
              follow = false;
              if (bits.size() < 4) details();
              else generate(false);
            });
      scan(null);
      return;
    }
    List<String> candidates = new ArrayList<>(ai);
    if (candidates.isEmpty() && !Drafts.sensitive(exact(bits))) {
      if (boardDraft()) candidates.add(boardSuggestion());
      else candidates.addAll(templates(l, bits));
    }
    if (prefs.getBoolean("learnChoices", false) && base >= 20 && bits.size() == 1)
      candidates.sort((x, y) -> Integer.compare(score(templateId(y)), score(templateId(x))));
    if (!candidates.isEmpty()) Collections.rotate(candidates, -variation);
    if (!candidates.isEmpty()) offer(candidates.remove(0));
    if (bits.size() < 4) add(ADD, this::details);
    add(t(EXACT) + " · " + exact(bits), () -> preview(exact(bits)));
    for (String v : candidates) offer(v);
    if (bits.size() > 1) add(UNDO, this::undo);
    add(OTHER, () -> generate(true));
    if (bits.size() < 4) add(SPELL, this::spell);
    scan(
        () -> {
          if (bits.size() > 1) undo();
          else if (topic >= 0) topic(topic);
          else home();
        });
  }

  void undo() {
    bits.remove(bits.size() - 1);
    generate(false);
  }

  void complete(String prefix) {
    menu(t(SPELL) + " · " + typed);
    thinking = completing = true;
    draw();
    say(
        t(WAIT),
        () -> {
          limit = now() + 8000;
          arm(8000);
          int stamp = serial;
          engine.request(
              "Complete the English prefix with three ordinary everyday words. One word per line."
                  + " No explanations.",
              Drafts.input(prefix),
              20,
              raw -> {
                if (stamp != serial || !thinking || !active) return;
                if (now() >= limit) {
                  fallback();
                  return;
                }
                thinking = completing = false;
                menu(t(SPELL) + " · " + typed);
                for (String v : Drafts.parse(raw, "", 0)) {
                  String w = v.toUpperCase(Locale.ROOT);
                  if (w.matches("[A-Z]+")
                      && w.startsWith(prefix)
                      && w.length() > prefix.length()
                      && typed.length() - prefix.length() + w.length() <= 24
                      && !Drafts.sensitive(w))
                    add(
                        v,
                        () -> {
                          typed = typed.substring(0, typed.length() - prefix.length()) + w;
                          spell();
                        });
                }
                if (labels.isEmpty()) spell();
                else scan(this::spell);
              });
        });
  }

  void spell() {
    menu(t(SPELL) + " · " + typed);
    String prefix = typed.substring(typed.lastIndexOf(' ') + 1);
    if (prefix.length() >= 2) {
      if (engine.ready() && prefix.matches("[A-Z]{2,23}") && !Drafts.sensitive(prefix))
        add(
            new String[] {
                  "Suggest words", "शब्द सुझाएँ", "വാക്കുകൾ നിർദ്ദേശിക്കുക", "சொற்களைப் பரிந்துரை"
                }
                [l],
            () -> complete(prefix));
      Set<String> dict = new LinkedHashSet<>();
      for (int i = 0; i < 8; i++) Collections.addAll(dict, words(0, i));
      Collections.addAll(dict, board);
      for (int i = 0; i < 8; i++) dict.add(custom(prefs, l, i));
      int n = 0;
      for (String w : dict)
        if (w.toUpperCase(Locale.ROOT).startsWith(prefix)
            && w.length() > prefix.length()
            && typed.length() - prefix.length() + w.length() <= 24) {
          add(
              w,
              () -> {
                typed =
                    typed.substring(0, typed.length() - prefix.length())
                        + w.toUpperCase(Locale.ROOT);
                spell();
              });
          if (++n == 3) break;
        }
    }
    if (!typed.trim().isEmpty())
      add(
          DONE,
          () -> {
            bits.add(typed.trim());
            typed = "";
            generate(false);
          });
    for (String group : new String[] {"ABCDE", "FGHIJ", "KLMNO", "PQRST", "UVWXYZ"})
      add(group.replace("", " ").trim(), () -> letters(group));
    if (!typed.isEmpty()) {
      add(
          DELETE,
          () -> {
            typed = typed.substring(0, typed.length() - 1);
            spell();
          });
      if (!typed.endsWith(" ") && typed.length() < 24)
        add(
            SPACE,
            () -> {
              typed += " ";
              spell();
            });
    }
    scan(
        () -> {
          typed = "";
          if (bits.isEmpty()) home();
          else generate(false);
        });
  }

  void letters(String group) {
    menu(t(SPELL) + " · " + typed);
    for (char c : group.toCharArray())
      add(
          String.valueOf(c),
          () -> {
            if (typed.length() < 24) typed += c;
            spell();
          });
    scan(this::spell);
  }

  void preview(String text) {
    interrupt();
    pending = text;
    destination = link() != null && link().ready ? link() : null;
    tone(1);
    draw();
    say(t(PREVIEW) + " " + text, () -> arm(window));
  }

  void cancel() {
    interrupt();
    tone(3);
    draw();
    round = 0;
    say(t(CANCEL), this::read);
  }

  boolean needsFollow, completing;

  void confirm() {
    if (pending.isEmpty() || busy || !active) return;
    String msg = pending;
    if (!inbound.isEmpty()) {
      if (ui != null) {
        ui.chat.question = "";
        ui.chat.unread = false;
        if (ui.chat.entry != null) ui.chat.entry.setText(ui.chat.label());
      } else {
        bg.question = "";
        bg.unread = false;
      }
      inbound = "";
      questionVoiceMissing = false;
    }
    CareLink target = destination;
    interrupt();
    history.add(msg);
    if (history.size() > 3) history.remove(0);
    count(base);
    count(templateId(msg));
    if (topic >= 0 && topic < 8) count(topic + 6);
    last = msg;
    source = "";
    tone(2);
    menu(msg);
    draw();
    // Start local speech before dispatch. A missing voice may finish synchronously.
    boolean[] prepared = {false};
    say(
        msg,
        () -> {
          if (prepared[0]) read();
        });
    boolean send = target != null && target == link() && target.ready && !waiting();
    if (send) {
      if (ui != null) {
        ui.care.send(msg);
        send = ui.care.waiting;
      } else {
        send = target.request(msg);
        if (send) {
          bg.waiting = true;
          bg.outgoing = msg;
          bg.status = "Sending";
        }
      }
    }
    waitingReply = send;
    if (send) {
      title = t(SENT);
      notices.add(t(SENT));
      add(WITHDRAW, this::withdraw);
      add(FINISH, () -> leave(false));
      add(STOP, this::stop);
    } else {
      notices.add(t(LOCAL));
      needsFollow = true;
    }
    prepared[0] = true;
    draw();
    if (current != null) current.setText(msg);
    if (!busy) read();
  }

  void followup() {
    waitingReply = false;
    follow = true;
    variation = 0;
    if (bits.isEmpty()) suggestions(Collections.emptyList());
    else askModel();
  }

  boolean event(String type, String msg) {
    if (!waitingReply) return false;
    if (!active) {
      if (expires == 0
          || !Arrays.asList("delivered", "ack", "custom", "lost", "cancelled").contains(type))
        return false;
      active = true;
      expires = 0;
      draw();
    }
    switch (type) {
      case "delivered":
        if (ui != null ? ui.care.withdrawing : bg.withdrawing) return true;
        title = t(DELIVERED);
        if (ui != null) draw();
        notices.remove(t(SENT));
        notices.add(t(DELIVERED));
        last = t(DELIVERED);
        break;
      case "ack":
        int i = Arrays.asList(CareLink.REPLIES).indexOf(msg);
        if (i < 0) return false;
        reply = Care.SPOKEN_REPLIES[l][i];
        break;
      case "custom":
        reply = t(CARE) + " " + msg;
        break;
      case "lost":
      case "cancelled":
        waitingReply = needsFollow = false;
        terminal = true;
        notices.clear();
        clearDraft();
        last = reply = "";
        menu(t(type.equals("lost") ? LOST : WITHDRAWN));
        notices.add(title);
        draw();
        if (bg != null && !voice().ready) needsRead = true;
        else announce();
        return true;
      default:
        return false;
    }
    if (!reply.isEmpty()) {
      last = reply;
      notices.add(reply);
      reply = "";
      needsFollow = true;
      waitingReply = false;
    }
    if (!busy) {
      interrupt();
      if (bg != null && !voice().ready) {
        needsRead = true;
        return true;
      }
      announce();
    }
    return true;
  }

  void warning() {
    if (active) {
      if (!pending.isEmpty()) {
        interrupt();
        draw();
      }
      notices.add(t(EXPIRE));
      if (!busy && !thinking) {
        interrupt();
        draw();
        announce();
      }
    } else {
      open = Long.MAX_VALUE;
      say(t(EXPIRE), () -> open = now() + 400);
    }
  }
}
