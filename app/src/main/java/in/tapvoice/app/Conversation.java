package in.tapvoice.app;

import static in.tapvoice.app.MainActivity.*;

import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.speech.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Conversation {
  final MainActivity a;
  final LocalModel engine;

  Conversation(MainActivity a) {
    this.a = a;
    engine = new LocalModel(a);
  }

  String lastBoard = "", question = "", source = "", caption = "", original = "";
  Button entry;
  boolean active, reading, scanning, practice;
  int target, index, selected = -1, epoch;
  long unlock, deadline;
  List<String> options = new ArrayList<>();
  TextView modelStatus;
  LinearLayout setup;
  SpeechRecognizer recognizer;

  String label() {
    return question.isEmpty() ? "Conversation   ·   Reply & compose" : "Reply to caregiver   ›";
  }

  void receive(String q) {
    practice = false;
    question = q;
    if (entry != null) entry.setText(label());
    if (active) {
      a.show(0);
      a.toast("New question · Previous draft closed");
    }
    unread = true;
    if (a.talk != null) a.talk.revokeQuestion();
    pump();
  }

  boolean unread;

  void pump() {
    if (!unread
        || question.isEmpty()
        || !a.resumed
        || a.page != 0
        || a.phase != LISTEN
        || a.mic == null
        || !a.voice
        || !a.speech.ready
        || active
        || a.control.active
        || a.story
        || a.choosingRhythm
        || a.rhythm.learning >= 0
        || a.speaking
        || a.cueBusy
        || a.choice.pending >= 0
        || a.choice.count > 0
        || a.care.waiting
        || !a.care.announcement.isEmpty()
        || !a.prefs.getBoolean("autoReadQuestion", true)) return;
    if (a.session().offerQuestion(question)) unread = false;
  }

  void disconnect() {
    unread = false;
    if (a.talk != null) a.talk.revokeQuestion();
    practice = false;
    question = "";
    stopVoice();
    if (active) a.show(0);
    if (entry != null) entry.setText(label());
  }

  void open() {
    if (a.choosingRhythm
        || a.phase == BASE
        || a.phase == LEARN
        || a.rhythm.learning >= 0
        || a.speaking
        || a.choice.pending >= 0
        || a.background
        || a.care.waiting
        || a.control.active) {
      a.toast("Finish the current action or end background listening first.");
      return;
    }
    a.show(0);
    a.tapSwitch.stop();
    active = true;
    a.wave = null;
    a.care.banner = null;
    a.care.withdrawButton = null;
    if (question.isEmpty()) menu();
    else {
      unread = false;
      answer();
    }
  }

  void stopRead() {
    if (reading) {
      a.speech.stop();
      reading = false;
      if (a.mic != null) a.mic.ignoreBefore = a.now() + 450;
    }
    scanning = false;
    selected = -1;
  }

  void close() {
    if (practice) {
      question = "";
      practice = false;
    }
    active = false;
    epoch++;
    stopRead();
    if (engine.listener != null) engine.close();
    options.clear();
    original = "";
    caption = "";
    source = "";
  }

  void clear(String title) {
    stopRead();
    epoch++;
    a.body.removeAllViews();
    a.scroll.scrollTo(0, 0);
    a.text(a.body, title, 25, INK, true, 10);
    if (!question.isEmpty()) {
      LinearLayout card = a.panel(INK);
      a.text(card, practice ? "PRACTICE QUESTION" : "CAREGIVER", 12, APRICOT, true, 0);
      a.text(card, question, 21, WHITE, true, 6);
    }
  }

  void menu() {
    clear("Conversation");
    a.info(
        a.body,
        engine.ready()
            ? "On-device AI · Check each draft before speaking."
            : "Offline phrases · Add the optional AI model in Settings.");
    if (!question.isEmpty()) {
      a.option(a.body, "Suggest replies", this::answer);
      a.option(
          a.body,
          "Dismiss question",
          () -> {
            question = "";
            if (!practice) a.care.status = "Connected";
            practice = false;
            menu();
          });
    }
    if (question.isEmpty() && a.care.link == null)
      a.option(
          a.body,
          "Try a practice question",
          () -> {
            EditText box = field(160, "Type a question");
            box.setText("What would you like to do this evening?");
            int token = epoch;
            new AlertDialog.Builder(a)
                .setTitle("Practice on this phone")
                .setView(box)
                .setPositiveButton(
                    "Suggest replies",
                    (d, i) -> {
                      String q = box.getText().toString().trim();
                      if (active
                          && epoch == token
                          && a.care.link == null
                          && CareLink.validQuestion(q)) {
                        practice = true;
                        question = q;
                        answer();
                      }
                    })
                .setNegativeButton("Cancel", null)
                .show();
          });
    a.option(a.body, "Build a sentence", () -> compose(false));
    a.option(a.body, "Translate a phrase", () -> compose(true));
    a.option(a.body, "My usual phrases", this::frequent);
    if (learn() && engine.ready() && question.isEmpty())
      a.option(a.body, "Suggest what to say next", this::predict);
    a.option(a.body, "Back to Speak", () -> a.show(0));
  }

  boolean learn() {
    return a.prefs.getBoolean("learnChoices", false);
  }

  String key(int i) {
    return "use." + a.boardKey() + i;
  }

  String slot() {
    return "." + (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 6);
  }

  int count(String k) {
    return a.prefs.getInt(k, 0);
  }

  void record(int i) {
    if (learn()) {
      lastBoard = a.words[i];
      String k = key(i);
      a.prefs.edit().putInt(k, count(k) + 1).putInt(k + slot(), count(k + slot()) + 1).apply();
    }
  }

  int score(int i) {
    return count(key(i)) + 2 * count(key(i) + slot());
  }

  void predict() {
    List<Integer> ids = new ArrayList<>(Arrays.asList(0, 1, 2, 3, 4, 5));
    Collections.sort(ids, (i, j) -> Integer.compare(score(j), score(i)));
    List<String> words = new ArrayList<>();
    for (int i : ids) if (score(i) > 0 && words.size() < 3) words.add(a.words[i]);
    if (words.isEmpty()) {
      a.toast("Use a board phrase first to personalise suggestions.");
      return;
    }
    String context =
        "Time of day: "
            + new String[] {"night", "morning", "afternoon", "evening"}
                [Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 6]
            + ". Favourite phrases: "
            + String.join(", ", words)
            + ". Last phrase: "
            + lastBoard;
    if (Drafts.sensitive(context)) {
      frequent();
      return;
    }
    generate(
        "Suggest three short everyday follow-up requests for a communication board. Each on its own"
            + " line. Avoid medical decisions. Use "
            + Drafts.NAMES[a.language]
            + ".",
        context,
        "Follow up",
        a.language,
        words,
        "");
  }

  void frequent() {
    List<Integer> ids = new ArrayList<>(Arrays.asList(0, 1, 2, 3, 4, 5));
    if (learn()) Collections.sort(ids, (i, j) -> Integer.compare(score(j), score(i)));
    List<String> words = new ArrayList<>();
    for (int i : ids) words.add(a.words[i]);
    choices(
        words,
        a.language,
        learn()
            ? "Board · Ranked by use and time of day"
            : "Board · Enable personal ranking in Settings",
        "");
  }

  void answer() {
    final String q = question;
    final int l = a.language;
    List<String> basic = Drafts.fallback(q, l);
    if (Drafts.sensitive(q)) {
      choices(basic, l, "Clarify directly · AI replies skipped", "");
      return;
    }
    generate(Drafts.REPLY + Drafts.NAMES[l] + ".", "Question: " + q, q, l, basic, "");
  }

  void generate(String system, String prompt, String q, int l, List<String> basic, String orig) {
    if (!engine.ready()) {
      choices(basic, l, "Offline choices · No AI model", orig);
      return;
    }
    clear("Preparing drafts");
    int token = epoch;
    a.info(a.body, "Qwen is working on this phone. First use may take longer.");
    a.option(
        a.body,
        "Use offline choices now",
        () -> {
          engine.close();
          choices(basic, l, "Offline choices", orig);
        });
    a.option(
        a.body,
        "Cancel",
        () -> {
          engine.close();
          menu();
        });
    engine.request(
        system,
        Drafts.input(prompt),
        raw -> {
          if (!active || epoch != token) return;
          List<String> out = Drafts.parse(raw, q, l);
          if (out.isEmpty()) choices(basic, l, "No usable AI draft · Offline choices", orig);
          else {
            boolean translation = system.startsWith("Translate");
            if (translation && out.size() > 1) out = out.subList(0, 1);
            choices(
                out,
                l,
                translation
                    ? "Experimental translation · Check with a fluent speaker"
                    : "AI drafts · Check meaning before use",
                orig);
          }
        });
  }

  EditText field(int limit, String hint) {
    EditText input = new EditText(a);
    input.setSingleLine();
    input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(limit)});
    input.setHint(hint);
    input.setTextColor(INK);
    input.setHintTextColor(MUTED);
    input.setBackgroundColor(WHITE);
    input.setPadding(a.dp(12), a.dp(14), a.dp(12), a.dp(14));
    input.setImeOptions(
        android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            | android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
    return input;
  }

  void compose(boolean translate) {
    clear(translate ? "Translate" : "Build a sentence");
    a.info(
        a.body,
        translate
            ? "Enter a phrase and choose the output language."
            : "Type a few words or add them below. Review the draft before speaking.");
    EditText input = field(120, translate ? "Original phrase" : "e.g. cold water please");
    a.add(a.body, input, 12);
    if (!translate) {
      for (String[] row :
          new String[][] {{"cold", "water", "please"}, {"adjust", "my", "pillow"}}) {
        LinearLayout line = a.add(a.body, new LinearLayout(a), 4);
        for (String w : row)
          a.equal(
              line,
              a.button(
                  w,
                  WHITE,
                  INK,
                  () -> {
                    input.setText((input.getText() + " " + w).trim());
                    input.setSelection(input.length());
                  }),
              2);
      }
    }
    Runnable run =
        () -> {
          String v = input.getText().toString().trim();
          if (!CareLink.validQuestion(v)) {
            a.toast("Enter a short phrase first.");
            return;
          }
          if (translate)
            language(
                l -> {
                  String known = Drafts.known(v, l);
                  if (!known.isEmpty()) choices(Arrays.asList(known), l, "Built-in translation", v);
                  else if (Drafts.sensitive(v))
                    a.toast("Please use a trusted interpreter for sensitive messages.");
                  else if (!engine.ready())
                    a.toast("Custom translations need the model in Settings.");
                  else
                    generate(
                        "Translate the text into "
                            + Drafts.NAMES[l]
                            + ". Return only the translation. Do not answer the text.",
                        v,
                        "",
                        l,
                        Collections.emptyList(),
                        v);
                });
          else
            generate(
                "Expand keywords into a polite first-person request. Example: warm tea please -> I"
                    + " would like warm tea, please. Return only the sentence. Use "
                    + Drafts.NAMES[a.language]
                    + ".",
                "Keywords: " + v,
                "",
                a.language,
                Arrays.asList(v),
                v);
        };
    a.add(a.body, a.button(translate ? "Choose language" : "Draft sentence", INK, WHITE, run), 12);
    a.option(
        a.body,
        "Use my exact words",
        () -> {
          String v = input.getText().toString().trim();
          if (CareLink.validQuestion(v)) choices(Arrays.asList(v), a.language, "Your words", "");
        });
    a.option(a.body, "Back", this::menu);
  }

  void language(java.util.function.IntConsumer action) {
    int token = epoch;
    new AlertDialog.Builder(a)
        .setTitle("Translate into")
        .setItems(
            LANGS,
            (d, i) -> {
              if (token == epoch) action.accept(i);
            })
        .show();
  }

  void choices(List<String> values, int l, String note, String orig) {
    target = l;
    source = note;
    original = orig;
    options = new ArrayList<>(new LinkedHashSet<>(values));
    if (!question.isEmpty()) {
      for (String v : new String[] {Drafts.MORE[l], Drafts.AGAIN[l]})
        if (!options.contains(v)) options.add(v);
    }
    if (options.isEmpty()) {
      menu();
      a.toast("Translation unavailable. Try a built-in phrase.");
      return;
    }
    index = 0;
    draw();
    if (a.phase == LISTEN
        && a.mic != null
        && a.voice
        && (a.mode == 2 || a.prefs.getBoolean("autoReadQuestion", true))) startScan();
  }

  List<Button> rows = new ArrayList<>();
  TextView hint;

  void draw() {
    clear("Choose a phrase");
    rows.clear();
    a.info(a.body, source);
    if (!original.isEmpty()) a.text(a.body, "Original · " + original, 16, INK, false, 6);
    hint = a.text(a.body, "Select once to preview. Confirm separately.", 15, RUST, true, 8);
    for (int i = 0; i < options.size(); i++) {
      int n = i;
      rows.add(a.add(a.body, a.button(options.get(i), WHITE, INK, () -> preview(n, false)), 7));
    }
    if (a.phase == LISTEN && a.mic != null) a.option(a.body, "Read aloud & scan", this::startScan);
    a.option(a.body, "Other options", this::menu);
    a.option(a.body, "Back to Speak", () -> a.show(0));
  }

  void startScan() {
    if (reading || !a.voice || a.mic == null) {
      a.toast("Enable speech and listening first.");
      return;
    }
    scanning = true;
    index = 0;
    if (!question.isEmpty()) {
      int language = 0;
      for (int i = 1; i < 4; i++) if (Drafts.script(question, i)) language = i;
      read(
          new String[] {"Caregiver asks. ", "सवाल। ", "ചോദ്യം. ", "கேள்வி. "}[language] + question,
          CODES[language],
          this::next);
    } else next();
  }

  void next() {
    for (int i = 0; i < rows.size(); i++)
      rows.get(i).setBackground(a.bg(i == index ? APRICOT : WHITE, 15, 0));
    rows.get(index)
        .requestRectangleOnScreen(
            new android.graphics.Rect(
                0, 0, rows.get(index).getWidth(), rows.get(index).getHeight()));
    hint.setText("Tap after the phrase to preview it.");
    read(
        options.get(index),
        CODES[target],
        () -> {
          unlock = a.now() + 400;
          deadline = unlock + 2800;
        });
  }

  void read(String text, String lang, Runnable done) {
    reading = true;
    a.mic.ignoreBefore = Long.MAX_VALUE;
    Runnable fail =
        () -> {
          reading = false;
          scanning = false;
          if (a.mic != null) a.mic.ignoreBefore = a.now() + 500;
          hint.setText("Voice unavailable · Use touch or install an offline voice.");
        };
    if (!a.speech.say(
        text,
        lang,
        () -> {
          reading = false;
          if (a.mic != null) a.mic.ignoreBefore = a.now() + 400;
          done.run();
        },
        fail)) fail.run();
  }

  void preview(int n, boolean motion) {
    clear("Confirm phrase");
    selected = n;
    int token = epoch;
    String v = options.get(n);
    if (!original.isEmpty()) a.info(a.body, "Original · " + original);
    a.text(a.body, v, 26, INK, true, 16);
    boolean paired = a.care.link != null && a.care.link.ready;
    hint =
        a.text(
            a.body,
            paired
                ? "Confirmation shares this phrase with your caregiver."
                : "This phrase will stay on this phone.",
            16,
            RUST,
            true,
            10);
    unlock = a.now() + 550;
    deadline = unlock + 15000;
    a.add(
        a.body,
        a.button(
            paired ? "Confirm & share" : a.voice ? "Confirm & speak" : "Confirm & display",
            INK,
            WHITE,
            () -> {
              if (token == epoch) confirm(a.now());
            }),
        14);
    a.option(a.body, "Choose again", this::draw);
    a.option(a.body, "Cancel", () -> a.show(0));
    if (motion) {
      scanning = true;
      a.info(a.body, "Tap again after the preview to confirm. Wait to cancel.");
      read(
          new String[] {"Preview. ", "पूर्वावलोकन। ", "തിരഞ്ഞെടുത്തത്. ", "தேர்வு. "}[target]
              + v
              + new String[] {
                    ". Tap to confirm.",
                    ". पुष्टि करने के लिए टैप करें।",
                    ". ഉറപ്പിക്കാൻ തട്ടുക.",
                    ". உறுதிப்படுத்த தட்டவும்."
                  }
                  [target],
          CODES[target],
          () -> {
            unlock = a.now() + 550;
            deadline = unlock + 8500;
          });
    }
  }

  void confirm(long t) {
    if (!active
        || selected < 0
        || reading
        || t < unlock
        || t >= deadline
        || a.now() >= deadline
        || a.care.waiting) return;
    String v = options.get(selected);
    if (practice && a.care.link != null) {
      a.show(0);
      return;
    }
    question = "";
    a.confirmed++;
    a.show(0);
    a.speakConfirmed(v, CODES[target]);
  }

  void tap(long t) {
    if (!scanning || reading || t < unlock || t >= deadline || a.now() >= deadline) return;
    if (selected < 0) preview(index, true);
    else confirm(t);
  }

  void tick() {
    if (reading || a.now() < deadline) return;
    if (selected >= 0) {
      boolean again = scanning;
      draw();
      if (again) startScan();
    } else if (scanning) {
      index = (index + 1) % options.size();
      next();
    }
  }

  void settings() {
    setup = a.panel(WHITE);
    a.text(setup, "Offline conversation", 19, INK, true, 0);
    modelStatus = a.text(setup, "", 15, MUTED, false, 8);
    a.info(
        setup,
        "Qwen3 0.6B · 397 MB · Apache 2.0. Download once from Hugging Face or import the exact"
            + " Q4_K_M file. Keep this screen open. Prompts stay on this device.");
    a.option(
        setup,
        "Model options",
        () -> {
          if (LocalModel.loading) {
            new AlertDialog.Builder(a)
                .setTitle("Cancel model installation?")
                .setPositiveButton("Cancel install", (d, i) -> LocalModel.cancel = true)
                .setNegativeButton("Continue", null)
                .show();
            return;
          }
          if (engine.ready()) {
            new AlertDialog.Builder(a)
                .setTitle("Remove offline AI model?")
                .setMessage("Your boards and saved movements will stay available.")
                .setPositiveButton(
                    "Remove",
                    (d, i) -> {
                      engine.close();
                      LocalModel.status =
                          LocalModel.file(a).delete() ? "Model removed" : "Could not remove file";
                      refresh();
                    })
                .setNegativeButton("Keep", null)
                .show();
            return;
          }
          new AlertDialog.Builder(a)
              .setTitle("Install offline AI")
              .setItems(
                  new String[] {
                    "Download · 397 MB", "Import Q4_K_M file", "View model and licence"
                  },
                  (d, i) -> {
                    try {
                      if (i == 0) LocalModel.install(a, null);
                      else if (i == 1)
                        a.startActivityForResult(
                            new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("*/*"),
                            77);
                      else
                        a.startActivity(
                            new Intent(
                                Intent.ACTION_VIEW,
                                android.net.Uri.parse(
                                    "https://huggingface.co/unsloth/Qwen3-0.6B-GGUF")));
                    } catch (RuntimeException e) {
                      a.toast("No app available to open this option.");
                    }
                  })
              .show();
        });
    toggle("learnChoices", "Rank phrases by use & time");
    toggle("autoReadQuestion", "Read caregiver questions aloud");
    a.info(
        setup,
        "On by default during listening, including an active screen-off session. People nearby can"
            + " hear questions. Move after a reply tone to preview, then again to confirm.");
    a.option(
        setup,
        "Forget phrase counts and topic ranking",
        () -> {
          lastBoard = "";
          SharedPreferences.Editor ed = a.prefs.edit();
          for (String k : a.prefs.getAll().keySet()) if (k.startsWith("use.")) ed.remove(k);
          ed.apply();
          a.toast("Phrase counts cleared");
        });
    refresh();
  }

  void toggle(String k, String title) {
    boolean on = a.prefs.getBoolean(k, k.equals("autoReadQuestion"));
    a.option(
        setup,
        title + (on ? " · On" : " · Off"),
        () -> {
          if (k.equals("learnChoices")) lastBoard = "";
          a.prefs.edit().putBoolean(k, !on).apply();
          a.show(2);
        });
  }

  void refresh() {
    if (modelStatus != null)
      a.set(
          modelStatus,
          LocalModel.loading
              ? LocalModel.status + " · Model options to cancel"
              : engine.ready()
                  ? "Model installed · Ready for offline use"
                  : LocalModel.status.isEmpty() ? "Using built-in phrases" : LocalModel.status);
  }

  void customReply() {
    CareLink link = a.care.link;
    if (link == null || link.pending.isEmpty()) return;
    String id = link.pending;
    EditText input = field(160, "Type your reply");
    AlertDialog dialog =
        new AlertDialog.Builder(a)
            .setTitle("Reply to request")
            .setMessage("Review your reply before sending.")
            .setView(input)
            .setPositiveButton(
                "Send",
                (d, n) -> {
                  if (link == a.care.link && link.respond(id, input.getText().toString())) {
                    a.care.incoming = "";
                    a.care.status = "Sending reply…";
                    a.care.update();
                  } else a.toast("Reply not sent. Check the request and text.");
                })
            .setNeutralButton("Dictate offline", null)
            .setNegativeButton("Cancel", null)
            .create();
    dialog.setOnDismissListener(d -> stopVoice());
    dialog.show();
    dialog.getButton(-3).setOnClickListener(v -> dictate(input));
  }

  void ask() {
    CareLink link = a.care.link;
    EditText field = field(160, "What would you like to drink?");
    AlertDialog dialog =
        new AlertDialog.Builder(a)
            .setTitle("Ask a question")
            .setMessage("Review before sending. The other person chooses their own reply.")
            .setView(field)
            .setPositiveButton(
                "Send",
                (d, i) -> {
                  if (link != null && link == a.care.link && link.ask(field.getText().toString())) {
                    a.care.status = "Question queued · Awaiting a reply";
                    a.care.update();
                  } else a.toast("Question not sent. Check text and connection.");
                })
            .setNeutralButton("Dictate offline", null)
            .setNegativeButton("Cancel", null)
            .create();
    dialog.setOnDismissListener(d -> stopVoice());
    dialog.show();
    dialog.getButton(-3).setOnClickListener(v -> dictate(field));
  }

  void stopVoice() {
    if (recognizer != null) {
      recognizer.destroy();
      recognizer = null;
    }
  }

  void dictate(EditText input) {
    if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(a)) {
      a.toast("Offline dictation unavailable. Use the text field.");
      return;
    }
    if (a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) {
      a.care.permissionDialog = true;
      a.requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, 78);
      return;
    }
    stopVoice();
    try {
      SpeechRecognizer current = SpeechRecognizer.createOnDeviceSpeechRecognizer(a);
      recognizer = current;
      current.setRecognitionListener(
          new RecognitionListener() {
            public void onReadyForSpeech(Bundle b) {
              a.toast("Speak now");
            }

            public void onBeginningOfSpeech() {}

            public void onRmsChanged(float r) {}

            public void onBufferReceived(byte[] b) {}

            public void onEndOfSpeech() {}

            public void onPartialResults(Bundle b) {}

            public void onEvent(int e, Bundle b) {}

            public void onError(int e) {
              if (recognizer == current) {
                stopVoice();
                a.toast("Could not hear offline. Type or try again.");
              }
            }

            public void onResults(Bundle b) {
              if (recognizer != current) return;
              stopVoice();
              ArrayList<String> v = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
              if (v != null && !v.isEmpty()) input.setText(v.get(0));
            }
          });
      current.startListening(
          new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
              .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
              .putExtra(
                  RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
              .putExtra(RecognizerIntent.EXTRA_LANGUAGE, a.lang()));
    } catch (RuntimeException e) {
      stopVoice();
      a.toast("Offline dictation unavailable.");
    }
  }

  void translateIncoming() {
    String originalText = a.care.incoming;
    CareLink link = a.care.link;
    String id = link.pending;
    language(
        l -> {
          LocalModel.Result result =
              out -> {
                if (!a.resumed
                    || a.care.link != link
                    || !id.equals(link.pending)
                    || !originalText.equals(a.care.incoming)) return;
                List<String> lines = Drafts.parse(out, "", l);
                new AlertDialog.Builder(a)
                    .setTitle("Translation · Check with sender")
                    .setMessage(
                        originalText
                            + "\n\n"
                            + (lines.isEmpty()
                                ? "Translation unavailable. Check the model in Settings."
                                : lines.get(0)))
                    .setPositiveButton("Done", null)
                    .show();
              };
          String translated = Drafts.known(originalText, l);
          if (!translated.isEmpty()) result.show(translated);
          else if (Drafts.sensitive(originalText))
            a.toast("Please check with a trusted interpreter.");
          else {
            a.toast("Checking offline translation…");
            engine.request(
                "Translate into " + Drafts.NAMES[l] + ". Output only the translation.",
                Drafts.input(originalText),
                result);
          }
        });
  }
}
