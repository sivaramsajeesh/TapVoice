package in.tapvoice.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class MainActivity extends Activity implements Capture.Sink {
  static final int BG = 0xfffaf7f0,
      INK = 0xff24221f,
      MUTED = 0xff655f58,
      WHITE = 0xfffffefa,
      RUST = 0xffa42e0a,
      PALE = 0xffffe8d9,
      APRICOT = 0xffffcc99,
      SOFT = 0xffe8dfd7,
      BORDER = 0xffded8ce,
      ORANGE = 0xfff64d1e;
  static final String[] CODES = {"en", "hi", "ml", "ta"},
      LANGS = {"English", "हिन्दी", "മലയാളം", "தமிழ்"};
  static final String[][] DEFAULTS = {
    {"Yes", "No", "Please wait", "I need a break", "Please repeat", "Come closer"},
    {"हाँ", "नहीं", "ज़रा रुकिए", "मुझे आराम चाहिए", "फिर से कहिए", "पास आइए"},
    {"അതെ", "ഇല്ല", "കാത്തിരിക്കൂ", "വിശ്രമം വേണം", "വീണ്ടും പറയൂ", "അടുത്തു വരൂ"},
    {
      "ஆம்",
      "இல்லை",
      "கொஞ்சம் பொறுங்கள்",
      "எனக்கு ஓய்வு வேண்டும்",
      "மீண்டும் சொல்லுங்கள்",
      "அருகில் வாருங்கள்"
    }
  };
  static final String[][] NEEDS = {
    {
      "Please come here",
      "I need water",
      "Help me sit up",
      "Please adjust my pillow",
      "I feel uncomfortable",
      "Thank you"
    },
    {
      "यहाँ आइए",
      "मुझे पानी चाहिए",
      "बैठने में मदद कीजिए",
      "तकिया ठीक कर दीजिए",
      "मुझे परेशानी हो रही है",
      "धन्यवाद"
    },
    {
      "ഇവിടെ വരൂ",
      "എനിക്ക് വെള്ളം വേണം",
      "ഇരിക്കാൻ സഹായിക്കൂ",
      "തലയണ ശരിയാക്കൂ",
      "എനിക്ക് അസ്വസ്ഥതയുണ്ട്",
      "നന്ദി"
    },
    {
      "இங்கே வாருங்கள்",
      "எனக்குத் தண்ணீர் வேண்டும்",
      "உட்கார உதவுங்கள்",
      "தலையணையைச் சரி செய்யுங்கள்",
      "எனக்கு அசௌகரியமாக இருக்கிறது",
      "நன்றி"
    }
  };
  static final String[][] CLASSROOM = {
    {
      "I have a question",
      "I know the answer",
      "Please slow down",
      "I need help",
      "Please explain again",
      "I am finished"
    },
    {
      "मेरा एक सवाल है",
      "मुझे जवाब पता है",
      "धीरे बोलिए",
      "मुझे मदद चाहिए",
      "फिर से समझाइए",
      "मेरा काम पूरा हुआ"
    },
    {
      "ഒരു ചോദ്യം ഉണ്ട്",
      "എനിക്ക് ഉത്തരം അറിയാം",
      "പതുക്കെ പറയൂ",
      "സഹായം വേണം",
      "വീണ്ടും വിശദീകരിക്കൂ",
      "ഞാൻ പൂർത്തിയാക്കി"
    },
    {
      "எனக்கு ஒரு கேள்வி உள்ளது",
      "எனக்குப் பதில் தெரியும்",
      "மெதுவாகப் பேசுங்கள்",
      "எனக்கு உதவி வேண்டும்",
      "மீண்டும் விளக்குங்கள்",
      "முடித்துவிட்டேன்"
    }
  };
  static final String[] BOARDS = {"Everyday", "Care needs", "Classroom"};
  static final int[] DURATIONS = {5000, 8000, 12000, 20000};
  int board, pinned, window;

  String boardKey() {
    return lang() + (board == 0 ? "" : "_b" + board + "_");
  }

  void chooseBoard(int n) {
    board = n;
    prefs.edit().putInt("board", n).apply();
    loadWords();
  }

  void choosePin(int n) {
    pinned = n;
    prefs.edit().putInt("pin." + boardKey(), n).apply();
  }

  void boardPicker() {
    new AlertDialog.Builder(this)
        .setTitle("Phrase board")
        .setSingleChoiceItems(
            BOARDS,
            board,
            (d, i) -> {
              d.dismiss();
              chooseBoard(i);
              show(page);
            })
        .show();
  }

  static final int[] SPEED = {1600, 2600, 4000, 6000};
  final Handler handler = new Handler(Looper.getMainLooper());
  SharedPreferences prefs;
  final Choice choice = new Choice();
  final List<Detector.Sample> examples = new ArrayList<>();
  final ArrayList<String> rows = new ArrayList<>();
  final String[] words = new String[6];
  Capture mic;
  Detector.Model model;
  final Conversation chat = new Conversation(this);
  Speech speech;
  LinearLayout root, body, nav;
  ScrollView scroll;
  TextView badge, title, subtitle, signal, labStatus, labStats, voiceStatus, setupCount;
  TextView[] tiles = new TextView[6];
  Button micBtn, auxBtn, positive, negative;
  ProgressBar bar;
  Wave wave;
  int page, language, speedIndex, phase, painted = -99, confirmed, accepted, rejected;
  boolean quick,
      paired = true,
      voice = true,
      speaking,
      resumed,
      training,
      testing,
      target,
      detected;
  long next, begin, end, hold, latency, voiceGate;
  String surface = "Desk", notice = "", feedback = "", spoken = "";
  static final int REST = 0, BASE = 1, LEARN = 2, LISTEN = 3;

  ProgressBar setupBar;
  TextView sensorStatus, motionText, decision, noiseLabel;
  ProgressBar motionBar, soundBar;
  String[] distractions = {"Clap", "Speech", "Playback", "Nearby knock", "Other"};
  int noiseIndex = 4;
  String reason = "";
  double eventPeak;

  String profileKey() {
    return profileFor(surface, movement);
  }

  void loadProfile() {
    model = Detector.Model.decode(prefs.getString(profileKey(), ""));
    lastResult = "Choose a test below";
    feedback = "";
    notice =
        model == null
            ? ""
            : "Use this profile only with the same placement. Retrain if the phone moved.";
  }

  String value(double x) {
    return String.format(Locale.US, "%.4f", x);
  }

  String details() {
    if (model == null) return "Complete setup to compare movement with off-table sounds.";
    return model.matches
        + " of "
        + model.positives
        + " movements crossed the motion threshold. "
        + (!paired
            ? "Motion check is off in Settings."
            : model.paired
                ? "Both signals required."
                : model.tapMedian == 0
                    ? "No tap vibration measured. Check the sensor and placement."
                    : "Weak separation. Try tapping closer on a firm surface and retrain.");
  }

  void sensorPanel() {
    LinearLayout panel = panel(WHITE);
    text(panel, "Sensor check", 18, INK, true, 0);
    sensorStatus = text(panel, "", 14, MUTED, false, 7);
    soundBar = meter(panel, ORANGE);
    motionText = text(panel, "", 14, MUTED, false, 10);
    motionBar = meter(panel, 0xff117565);
    if (model != null) {
      text(
          panel,
          "Tap median  " + value(model.tapMedian) + "   ·   Noise max  " + value(model.background),
          13,
          MUTED,
          false,
          10);
      text(panel, "Motion threshold  " + value(model.threshold) + " m/s²", 14, INK, true, 5);
    }
    info(panel, details());
    decision = text(panel, "", 14, RUST, true, 9);
  }

  ProgressBar meter(LinearLayout parent, int color) {
    ProgressBar m =
        add(parent, new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal), 4);
    m.setMax(1000);
    m.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
    m.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return m;
  }

  long lastMeter;

  void meters(long t) {
    if (sensorStatus == null || t - lastMeter < 150) return;
    lastMeter = t;
    boolean active = mic != null, live = active && mic.movingData();
    double peak = live ? mic.recentPeak(t - 350, t) : 0;
    set(sensorStatus, active ? "Microphone   ·   Live input" : "Microphone   ·   Paused");
    soundBar.setProgress(active ? (int) (mic.level * 1000) : 0);
    set(
        motionText,
        "Accelerometer   ·   "
            + (!active ? "Paused" : !live ? "No recent readings" : value(peak) + " m/s²"));
    motionBar.setProgress(
        (int) (1000 * Math.min(1, peak / (model == null ? .1 : model.threshold))));
    set(
        decision,
        reason.isEmpty()
            ? diagnostics
            : "Last trial   ·   "
                + reason
                + "   ·   "
                + value(eventPeak)
                + " m/s²"
                + (diagnostics.isEmpty() ? "" : "\n" + diagnostics));
  }

  long now() {
    return SystemClock.elapsedRealtime();
  }

  int dp(float d) {
    return Math.round(d * getResources().getDisplayMetrics().density);
  }

  GradientDrawable bg(int color, int r, int stroke) {
    GradientDrawable b = new GradientDrawable();
    b.setColor(color);
    b.setCornerRadius(dp(r));
    if (stroke != 0) b.setStroke(dp(2), stroke);
    return b;
  }

  LinearLayout box(boolean row) {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    if (row) v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  <T extends View> T add(LinearLayout host, T v, int gap) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.topMargin = dp(gap);
    host.addView(v, lp);
    return v;
  }

  void equal(LinearLayout h, View v, int gap) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
    lp.leftMargin = dp(gap);
    h.addView(v, lp);
  }

  TextView label(String s, int size, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
    t.setIncludeFontPadding(false);
    t.setLineSpacing(0, 1.09f);
    return t;
  }

  TextView text(LinearLayout host, String s, int size, int color, boolean bold, int gap) {
    return add(host, label(s, size, color, bold), gap);
  }

  Button button(String s, int color, int ink, Runnable run) {
    Button v = new Button(this);
    v.setAllCaps(false);
    v.setText(s);
    v.setTextSize(15);
    v.setTextColor(ink);
    v.setTypeface(Typeface.DEFAULT_BOLD);
    v.setMinHeight(dp(48));
    v.setMinimumHeight(dp(48));
    v.setMinWidth(0);
    v.setPadding(dp(9), dp(8), dp(9), dp(8));
    v.setStateListAnimator(null);
    v.setBackground(bg(color, 14, 0));
    v.setOnClickListener(z -> run.run());
    return v;
  }

  LinearLayout panel(int color) {
    LinearLayout p = add(body, box(false), 12);
    p.setPadding(dp(16), dp(15), dp(16), dp(15));
    p.setBackground(bg(color, 21, 0));
    return p;
  }

  void info(LinearLayout h, String t) {
    text(h, t, 14, MUTED, false, 7);
  }

  void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }

  String lang() {
    return CODES[language];
  }

  void loadWords() {
    String[][] defaults = board == 1 ? NEEDS : board == 2 ? CLASSROOM : DEFAULTS;
    pinned = prefs.getInt("pin." + boardKey(), board == 0 ? 5 : 0);
    for (int i = 0; i < 6; i++) words[i] = prefs.getString(boardKey() + i, defaults[language][i]);
  }

  @Override
  public void onCreate(Bundle saved) {
    super.onCreate(saved);
    prefs = getSharedPreferences("board", MODE_PRIVATE);
    large = prefs.getBoolean("large", false);
    language = prefs.getInt("lang", 0);
    speedIndex = prefs.getInt("speed", 1);
    quick = prefs.getBoolean("quick", false);
    paired = prefs.getBoolean("paired", true);
    voice = prefs.getBoolean("voice", true);
    surface = prefs.getString("surface", "Desk");
    movement = prefs.getInt("movement", 0);
    mode = prefs.getInt("mode", quick ? 1 : 0);
    shortSetup = prefs.getBoolean("shortSetup", true);
    board = prefs.getInt("board", 0);
    window = prefs.getInt("window", 1);
    choice.duration = DURATIONS[window];
    care = new Care(this);
    loadProfile();
    loadWords();
    String savedRows = prefs.getString("trials", "");
    if (!savedRows.isEmpty()) Collections.addAll(rows, savedRows.split("\n"));
    getWindow().setStatusBarColor(BG);
    getWindow().setNavigationBarColor(WHITE);
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    root = box(false);
    root.setBackgroundColor(BG);
    root.setOnApplyWindowInsetsListener(
        (v, i) -> {
          int top = i.getSystemWindowInsetTop(),
              left = i.getSystemWindowInsetLeft(),
              right = i.getSystemWindowInsetRight(),
              bottom = i.getSystemWindowInsetBottom();
          if (Build.VERSION.SDK_INT >= 28 && i.getDisplayCutout() != null) {
            DisplayCutout d = i.getDisplayCutout();
            top = Math.max(top, d.getSafeInsetTop());
            left = Math.max(left, d.getSafeInsetLeft());
            right = Math.max(right, d.getSafeInsetRight());
          }
          v.setPadding(left, top, right, bottom);
          return i;
        });
    LinearLayout header = add(root, box(true), 0);
    header.setPadding(dp(18), dp(11), dp(18), dp(5));
    ImageView logo =
        new ImageView(this) {
          @Override
          protected void onDraw(Canvas canvas) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(ORANGE);
            p.setStrokeWidth(dp(3f));
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = -2; i <= 2; i++) {
              float x = getWidth() / 2f + i * dp(5),
                  y = getHeight() / 2f,
                  h = dp(12 - Math.abs(i) * 4.8f);
              canvas.drawLine(x, y - h, x, y + h, p);
            }
          }
        };

    header.addView(logo, dp(30), dp(34));
    equal(header, label("TapVoice", 23, INK, true), 9);
    badge = label("", 12, RUST, true);
    badge.setPadding(dp(11), dp(7), dp(11), dp(7));
    header.addView(badge);
    scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    body = box(false);
    body.setPadding(dp(15), 0, dp(15), dp(18));
    scroll.addView(body);
    nav = add(root, box(true), 0);
    nav.setBackgroundColor(WHITE);
    nav.setPadding(dp(10), dp(6), dp(10), dp(6));
    setContentView(root);
    speech = new Speech(this, this::voiceLabel);
    show(0);
  }

  final TapSwitch tapSwitch = new TapSwitch(this);
  boolean startedByTaps;

  Talk talk;

  boolean talking() {
    return talk != null && talk.active;
  }

  void discardTalk() {
    if (talk != null && (talk.active || talk.expires != 0 || talk.busy)) talk.close();
    talk = null;
  }

  Talk session() {
    if (talk == null) talk = new Talk(this);
    return talk;
  }

  String shortcutLabel(int id) {
    return id < 6 ? words[id] : Lex.label(prefs, language, id);
  }

  void editConcept() {
    String[] items = new String[8];
    for (int i = 0; i < 8; i++) items[i] = (i + 1) + "   " + Lex.custom(prefs, language, i);
    new AlertDialog.Builder(this)
        .setTitle("My words · " + LANGS[language])
        .setItems(
            items,
            (d, i) -> {
              android.widget.EditText field = new android.widget.EditText(this);
              field.setSingleLine();
              field.setFilters(
                  new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(24)});
              field.setText(Lex.custom(prefs, language, i));
              new AlertDialog.Builder(this)
                  .setTitle("Name or object · blank to remove")
                  .setView(field)
                  .setPositiveButton(
                      "Save",
                      (dlg, n) -> {
                        String v = field.getText().toString().trim();
                        if (v.equals(Lex.custom(prefs, language, i))) return;
                        android.content.SharedPreferences.Editor ed = prefs.edit();
                        for (String k : prefs.getAll().keySet())
                          if (k.startsWith("rhythm.")
                              && k.matches(".*[.]" + lang() + "(_b[12]_)?[.]" + (100 + i)))
                            ed.remove(k);
                        if (v.isEmpty()) ed.remove(Lex.key(language, i));
                        else ed.putString(Lex.key(language, i), v);
                        ed.apply();
                        show(2);
                      })
                  .setNegativeButton("Cancel", null)
                  .show();
            })
        .show();
  }

  void show(int p) {
    if (p != 0 || talking() || talk != null && talk.expires == 0) discardTalk();
    if (chat.active) chat.close();
    tapSwitch.stop();
    if (control.active) control.close();
    if (run.active) {
      run.stop();
      lastResult = "Guided check stopped · Completed trials kept";
    }
    guideButton = null;
    runReport = null;
    story = false;
    if (p != 3 && care.receiving()) care.close();
    if (p != 0 && background && !(p == 3 && care.receiving())) endBackground();
    if (cueBusy) {
      speech.stop();
      cueBusy = false;
      if (mic != null) mic.ignoreBefore = now() + 450;
    }
    cueIndex = -1;
    cueDue = now() + 750;
    rhythm.reset();
    if (mode == 3) rhythm.configure(bank());
    else if (mode == 5 && p == 0) rhythm.configure(session().bank);
    care.banner = null;
    care.withdrawButton = null;
    testing = false;
    page = p;
    choice.clear(now());
    painted = -99;
    toggle = null;
    sensorStatus = null;
    lastMeter = -1000;
    body.removeAllViews();
    nav.removeAllViews();
    voiceStatus = null;
    wave = null;
    signal = null;
    labStatus = null;
    labStats = null;
    title = null;
    bar = null;
    auxBtn = null;
    micBtn = null;
    String[] labels = {"Speak", "Test lab", "Settings", "Care"};
    for (int i = 0; i < labels.length; i++) {
      final int n = i;
      Button item =
          button(
              labels[i],
              i == page ? PALE : WHITE,
              i == page ? RUST : MUTED,
              () -> {
                if (n == page) {
                  if (control.active || chat.active || talking()) show(0);
                  return;
                }
                if (phase == LEARN || phase == BASE) {
                  stopListening();
                  notice = "Setup paused. Start again on the same surface.";
                }
                if (n >= 2 && mic != null) {
                  stopListening();
                  notice = "Microphone paused. Resume on the same surface.";
                }
                speech.stop();
                if (speaking) {
                  speaking = false;
                  voiceGate = now() + 550;
                  if (mic != null) mic.ignoreBefore = voiceGate;
                }
                hold = 0;
                show(n);
              });
      item.setTextSize(13);
      item.setPadding(dp(2), dp(6), dp(2), dp(6));
      item.setSelected(n == page);
      equal(nav, item, 2);
    }
    if (page == 0) home();
    else if (page == 1) lab();
    else if (page == 3) care.page();
    else settings();
    updateBadge();
    scroll.scrollTo(0, 0);
    render();
  }

  void updateBadge() {
    badge.setText(
        mic == null
            ? "Mic off"
            : phase != LISTEN ? "Learning" : fused() ? "Mic + motion" : "Mic only");
    badge.setBackground(bg(mic == null ? BG : PALE, 18, mic == null ? BORDER : 0));
  }

  boolean fused() {
    return model != null && model.paired && paired;
  }

  boolean large;
  Button surfaceButton;

  void selectSurface() {
    String[] types = {"Desk", "Tray", "Counter", "Other"};
    String[] labels = types.clone();
    for (int i = 0; i < types.length; i++)
      if (prefs.contains(profileFor(types[i], movement))) labels[i] += "   ·   Saved";
    new AlertDialog.Builder(this)
        .setTitle("Choose a surface")
        .setSingleChoiceItems(
            labels,
            Arrays.asList(types).indexOf(surface),
            (d, i) -> {
              d.dismiss();
              surface = types[i];
              examples.clear();
              reason = "";
              loadProfile();
              prefs.edit().putString("surface", surface).apply();
              show(page);
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  boolean story, awaitSession;
  int storyIndex;
  TextView storyText, storyCount;
  static final String[] STORY = {
    "A seed waited under the soil.",
    "Rain seeped into the ground.",
    "A green shoot pushed into the light.",
    "Two leaves unfolded in the sun.",
    "A sunflower opened. A bee flew in.",
    "The wind carried new seeds away."
  };

  void nextPage() {
    if (!story || cueBusy || now() < next) return;
    storyIndex = (storyIndex + 1) % STORY.length;
    set(storyCount, "THE SUNFLOWER    /    " + (storyIndex + 1) + " OF " + STORY.length);
    set(storyText, STORY[storyIndex]);
    next = now() + 850;
    if (voice && speech.local("en") != null) cue(STORY[storyIndex], "en", false);
  }

  void storyView() {
    LinearLayout panel = panel(INK);
    storyCount =
        text(
            panel,
            "THE SUNFLOWER    /    " + (storyIndex + 1) + " OF " + STORY.length,
            12,
            APRICOT,
            true,
            0);
    storyText = text(panel, STORY[storyIndex], 28, WHITE, true, 18);
    storyText.setMinHeight(dp(190));
    storyText.setGravity(Gravity.CENTER_VERTICAL);
    Button advance = add(panel, button("Next page", APRICOT, INK, this::nextPage), 16);
    advance.setMinimumHeight(dp(105));
    advance.setTextSize(23);
    infoLight(
        panel,
        "Move once after the narration or press Next page. This activity sends no requests.");
    add(body, button("Return to phrases", PALE, RUST, () -> show(0)), 12);
    add(
        body,
        button(
            "Stop microphone",
            WHITE,
            RUST,
            () -> {
              stopListening();
              show(0);
            }),
        8);
  }

  void home() {

    if (care.link != null || !care.status.equals("Local only")) {
      care.banner = text(body, care.status, 15, WHITE, true, 5);
      care.banner.setBackground(bg(INK, 13, 0));
      care.banner.setPadding(dp(12), dp(10), dp(12), dp(10));
      care.banner.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      care.withdrawButton = add(body, button("Withdraw request", PALE, RUST, care::withdraw), 5);
      care.withdrawButton.setVisibility(
          care.waiting && !care.withdrawing ? View.VISIBLE : View.GONE);
    }
    if (mode == 5 && phase == LISTEN) {
      add(
          body,
          button(
              Lex.at(language, Lex.TOPIC),
              INK,
              WHITE,
              () -> {
                if (!speaking && !cueBusy && rhythm.learning < 0) session().start(-1);
              }),
          8);
    }
    chat.entry = add(body, button(chat.label(), PALE, RUST, chat::open), 8);
    if (tapSwitch.enabled()) {
      if (model == null || !model.paired)
        info(
            body,
            "Four-tap switch needs a profile with distinct vibrations. Train on a firm surface.");
      else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != 0)
        info(
            body,
            "Allow microphone access once using Resume listening to set up the four-tap switch.");
      else if (!background)
        text(
            body,
            "Four quick taps switch the mic on or off · Speak screen only",
            14,
            RUST,
            true,
            7);
    }
    LinearLayout hero = add(body, box(false), 10);
    hero.setGravity(Gravity.CENTER_HORIZONTAL);
    surfaceButton = add(hero, button(surface + "    ▾", PALE, RUST, this::selectSurface), 0);
    hero.removeView(surfaceButton);
    LinearLayout picks = add(hero, box(true), 0);
    equal(picks, surfaceButton, 0);
    movementButton = button(MOVES[movement] + "    ▾", PALE, RUST, this::pickMove);
    equal(picks, movementButton, 8);
    pickRow = picks;
    surfaceButton.setContentDescription(
        "Change surface, " + surface + (model == null ? ", new" : ", saved"));
    boardSwitch =
        add(
            hero,
            button(
                BOARDS[board] + "   ·   " + LANGS[language] + "    ▾",
                WHITE,
                RUST,
                this::boardPicker),
            5);
    setupCount = text(hero, "", 11, RUST, true, 0);
    setupCount.setLetterSpacing(.12f);
    title = text(hero, "", 30, INK, true, 5);
    title.setLetterSpacing(-.035f);
    title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    subtitle = text(hero, "", 15, MUTED, false, 6);
    setupBar = meter(hero, RUST);
    wave = add(hero, new Wave(this), 6);
    boolean compact = large || getResources().getConfiguration().screenHeightDp < 730;
    if (large) wave.setVisibility(View.GONE);
    wave.getLayoutParams().height = dp(compact ? 32 : 54);
    LinearLayout.LayoutParams waveParams = (LinearLayout.LayoutParams) wave.getLayoutParams();
    waveParams.leftMargin = waveParams.rightMargin = -dp(15);
    LinearLayout actions = add(hero, box(true), 3);
    actions.setGravity(Gravity.CENTER);
    micBtn = new MicControl(this, compact ? 60 : 72);
    micBtn.setOnClickListener(
        v -> {
          if (mic != null) {
            stopListening();
            notice = "Microphone off. The board still works by touch.";
            show(0);
          } else requestMic();
        });
    actions.addView(micBtn, new LinearLayout.LayoutParams(-2, -2));
    auxBtn =
        button(
            "Cancel",
            PALE,
            RUST,
            () -> {
              choice.clear(now());
              hold = 0;
              if (rhythm.learning >= 0) {
                show(0);
                return;
              }
              feedback = "Choice cancelled";
              cueIndex = -1;
              cueDue = now() + 700;
              rhythm.times.clear();
              if (cueBusy) {
                speech.stop();
                cueBusy = false;
                if (mic != null) mic.ignoreBefore = cueDue;
              }
              render();
            });
    actions.addView(auxBtn);
    signal = text(hero, "", 13, MUTED, false, 4);
    signal.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    for (TextView t : new TextView[] {title, setupCount, subtitle, signal})
      t.setGravity(Gravity.CENTER);
    LinearLayout boardPanel = panel(WHITE);
    boardPanel.setPadding(dp(12), dp(14), dp(12), dp(10));
    LinearLayout row = add(boardPanel, box(true), 0);
    equal(row, label("Phrase board", 19, INK, true), 0);
    row.addView(
        label(
            LANGS[language]
                + "  •  "
                + (mode == 2
                    ? "Audio"
                    : mode == 5
                        ? "Talk"
                        : mode == 3
                            ? "Rhythm"
                            : mode == 4 ? "Pinned" : quick ? "2 / 3 taps" : "Scan"),
            13,
            RUST,
            true));
    for (int i = 0; i < 6; i += 2) {
      LinearLayout r = add(boardPanel, box(true), 8);
      r.setBaselineAligned(false);
      for (int j = i; j < i + 2; j++) {
        int n = j;
        TextView v = label(words[n], large ? 23 : 19, INK, true);
        v.setMinimumHeight(dp(large ? 76 : compact ? 53 : 61));
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(9), dp(10), dp(9), dp(10));
        v.setFocusable(true);
        v.setOnClickListener(
            view -> {
              if (phase == LEARN || phase == BASE || speaking || now() < voiceGate) return;
              hold = 0;
              long t = now();
              if (cueBusy || rhythm.learning >= 0) return;
              outcome(choice.choose(n, t, t));
              if (choice.pending >= 0 && mic != null && (spokenScan() || mode == 3)) {
                cueIndex = n;
                preview();
              }
              render();
            });
        v.setAccessibilityDelegate(
            new View.AccessibilityDelegate() {
              @Override
              public void onInitializeAccessibilityNodeInfo(
                  View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
              }
            });
        tiles[n] = v;
        equal(r, v, j == i ? 0 : 8);
      }
    }
    bar =
        add(boardPanel, new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal), 6);
    bar.setMax(1000);
    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(RUST));
    info(
        body,
        "Touch a phrase twice to speak. Choose a surface and movement above for hands-free use.");
    if (phase == LISTEN) {
      LinearLayout tools = panel(WHITE);
      text(tools, "Listening tools", 18, INK, true, 0);
      option(tools, "Control · timer and slides", () -> control.open(null));
      option(
          tools,
          background ? "End screen-off session" : "Listen with screen off · 30 min",
          this::toggleBackground);
      if (mode == 5) {
        option(
            tools,
            "Start a conversation",
            () -> {
              if (!speaking && rhythm.learning < 0 && !cueBusy) session().start(-1);
            });
        for (int id : Lex.ids(prefs, language))
          if (prefs.contains(rhythmKey(id))) {
            option(tools, shortcutLabel(id) + " · Change shortcut", () -> changeShortcut(id));
            option(
                tools,
                shortcutLabel(id) + " · Remove shortcut",
                () -> {
                  prefs.edit().remove(rhythmKey(id)).apply();
                  discardTalk();
                  show(0);
                });
          }
      }
      option(tools, "Teach a rhythm", this::teach);
      option(
          tools,
          "Control   ·   Turn story pages",
          () -> {
            if (speaking || background || rhythm.learning >= 0) {
              toast("End the current session first");
              return;
            }
            show(0);
            story = true;
            storyIndex = 0;
            next = now() + 650;
            body.removeAllViews();
            wave = null;
            storyView();
            scroll.scrollTo(0, 0);
          });
      if (mode == 3) {
        double[][] saved = bank();
        for (int k = 0; k < 6; k++) {
          int index = k;
          if (saved[k].length > 0)
            option(
                tools,
                words[k] + "   ·   " + (saved[k].length + 1) + " moves   ·   Remove",
                () -> {
                  prefs.edit().remove(rhythmKey(index)).apply();
                  show(0);
                });
        }
      }
      info(tools, "Start a session before locking the phone. Stop anytime from the notification.");
    }
    if (model != null) {
      LinearLayout profile = panel(WHITE);
      text(profile, surface + "   ·   Saved profile", 17, INK, true, 0);
      info(profile, details());
      add(
          body,
          button(
              "Retrain " + surface,
              PALE,
              RUST,
              () -> {
                stopListening();
                model = null;
                examples.clear();
                notice = "";
                show(0);
                requestMic();
              }),
          10);
    }
    LinearLayout guide = panel(WHITE);
    text(guide, "How to start", 17, INK, true, 0);
    info(
        guide,
        "1   Place the phone on a firm surface. Keep the microphone clear.\n\n"
            + "2   Follow the prompts for separate movements and background sounds away from"
            + " the surface.\n\n"
            + "3   "
            + new String[] {
                  spokenScan()
                      ? "Listen to the highlighted phrase. Move once after the tone, then again"
                          + " after the preview."
                      : "Move when a phrase lights up. Move again to confirm.",
                  "Use two or three taps. Repeat the group to confirm.",
                  "Listen to an option. Move after the voice finishes, then confirm after the"
                      + " preview.",
                  fastSend()
                      ? "Use a learned rhythm. Move again within three seconds to cancel."
                      : "Use Listening tools to teach a rhythm. Repeat it after the preview.",
                  fastSend()
                      ? "Move once for your pinned phrase. Move again within three seconds to"
                          + " cancel."
                      : "Move once for your pinned phrase and again to confirm.",
                  "Move once to begin. After each choice, wait for the tone and move once to"
                      + " select."
                }
                [mode]
            + " Wait to cancel.");
    info(
        guide,
        "For everyday communication with a partner. Nearby knocks can cause mistakes. Keep an"
            + " alternative available for emergencies and consent decisions.");
  }

  void set(TextView t, String s) {
    if (t != null && !s.contentEquals(t.getText())) t.setText(s);
  }

  void render() {
    if (control.active || chat.active || talking()) return;
    if (page >= 2 || story) return;
    long t = now();
    if (page == 1) {
      renderLab(t);
      return;
    }
    boolean learning = phase == BASE || phase == LEARN;
    int pending = choice.pending;
    String a, b, c;
    int pct = 0;
    if (phase == BASE) {
      a = "01   /   ROOM CHECK";
      b = "Stay quiet for a moment";
      c = "Measuring background sound before listening for taps.";
    } else if (phase == LEARN) {
      int n = examples.size();
      boolean pos = n < positives();
      a =
          pos
              ? MOVES[movement].toUpperCase(Locale.ROOT) + "   /   " + n + " OF " + positives()
              : "OTHER SOUNDS   /   " + (n - positives()) + " OF " + (total() - positives());
      b = t < next ? "Sample saved" : pos ? "Move once" : "Clap or snap once";
      c =
          t < next
              ? "Wait for the next prompt."
              : pos
                  ? "Use your "
                      + MOVES[movement].toLowerCase(Locale.ROOT)
                      + " movement in the same spot each time."
                  : "A helper can make a short sound away from the table. Do not touch the"
                      + " surface.";
      pct = n * 1000 / total();
    } else if (rhythm.learning >= 0) {
      a = "EXAMPLES SAVED   ·   " + rhythm.takes.size() + " / 3";
      b = shortcutLabel(rhythm.learning);
      c = t < next ? "Wait for Ready…" : rhythm.progress();
      pct =
          (rhythm.takes.size() * rhythm.target + rhythm.times.size()) * 1000 / (3 * rhythm.target);
    } else if (speaking || hold > t) {
      a = "MESSAGE CONFIRMED";
      b = spoken;
      c = notice;
    } else if (pending >= 0) {
      a = "YOUR CHOICE    /    " + Math.max(0, (choice.until - t + 999) / 1000) + " s";
      b = words[pending];
      c =
          t < choice.lock
              ? "Wait a moment…"
              : quick && mic != null && pending < 2
                  ? "Repeat the tap group to confirm, or wait to cancel."
                  : mic == null || quick
                      ? "Touch the same phrase again to confirm."
                      : "Tap again to speak. Wait to cancel.";
      if (mode == 3 && mic != null) c = "Repeat the rhythm to confirm or wait to cancel.";
      if ((spokenScan() || mode == 4) && mic != null)
        c = cueBusy ? "Listen for the preview…" : "Move again to confirm or wait to cancel.";
      if (choice.scheduled) {
        a = "QUICK SEND   /   " + Math.max(0, (choice.until - t + 999) / 1000) + " s";
        c = "Move again or touch anywhere to cancel.";
      }
      if (cueBusy) a = "YOUR CHOICE";
      pct = cueBusy ? 1000 : (int) Math.max(0, (choice.until - t) * 1000 / choice.duration);
    } else if (phase == LISTEN) {
      a =
          (fused() ? "PAIRED INPUT" : "AUDIO ONLY")
              + "    /    "
              + surface.toUpperCase(Locale.ROOT);
      b = quick ? "Two taps or three?" : words[choice.index(t, SPEED[speedIndex])];
      c =
          quick
              ? "Two taps select the first phrase. Three select the second. Pause, then repeat to"
                  + " confirm."
              : "Tap the table to select this phrase. Then tap again to confirm.";
      if (!quick) pct = (int) ((t - choice.start) % SPEED[speedIndex] * 1000 / SPEED[speedIndex]);
      if (spokenScan()) {
        b = cueIndex < 0 ? "Listen for a phrase" : words[cueIndex];
        c =
            cueBusy
                ? "Wait until the voice finishes."
                : "Move after the tone. Confirm after the preview.";
        pct =
            cueBusy
                ? 0
                : (int) Math.max(0, Math.min(1000, (cueDue - t) * 1000 / SPEED[speedIndex]));
      }
      if (mode == 0 && scanVoiceFailed)
        c = "Visual scan only. Install an offline voice in Android settings.";
      if (mode == 4) {
        a = "PINNED   /   " + MOVES[movement].toUpperCase(Locale.ROOT);
        b = words[pinned];
        c =
            fastSend()
                ? "Quick Send · Move once to start a 3-second countdown."
                : "Move once to preview. Move again to confirm, or wait to cancel.";
        pct = 0;
      }
      if (mode == 5) {
        b = "Start a conversation";
        c = "Move once or use a saved shortcut. Wait for the tone before choosing.";
        pct = 0;
      }
      if (mode == 3) {
        b = "Your rhythms";
        c =
            fastSend()
                ? "Quick Send · Use a learned rhythm. Move again to cancel."
                : "Use a saved rhythm or scroll down to teach one.";
        pct = 0;
      }
    } else {
      a =
          surface.toUpperCase(Locale.ROOT)
              + "   /   "
              + (model == null ? "NEW SURFACE" : "SAVED PROFILE");
      b = model == null ? "Speak with a tap" : "Ready to resume";
      c =
          !notice.isEmpty()
              ? notice
              : model == null
                  ? "Teach the phone your tap or choose a phrase by touch."
                  : "Resume only if the phone and surface have stayed in place.";
    }
    boolean canChange = mic == null && !speaking && hold <= t && pending < 0;
    pickRow.setVisibility(canChange ? View.VISIBLE : View.GONE);
    boardSwitch.setVisibility(canChange ? View.VISIBLE : View.GONE);
    setupCount.setVisibility(canChange ? View.GONE : View.VISIBLE);
    if (tapSwitch.unavailable && tapSwitch.enabled() && mic == null)
      c = "Motion sensor unavailable. Use the microphone button.";
    if (tapSwitch.active && !speaking && hold <= t && pending < 0) {
      if (mic == null) {
        b = "Mic off · Tap to start";
        c = "Four taps on the surface, about a third of a second apart. Keep Speak open.";
      }
      if (tapSwitch.seq.count > 0) c = "Mic switch · " + tapSwitch.seq.count + " / 4 taps";
    }
    set(setupCount, a);
    set(title, b);
    set(subtitle, c);
    setupBar.setVisibility(learning ? View.VISIBLE : View.GONE);
    setupBar.setProgress(pct);
    bar.setProgress(pct);
    if (learning && mic != null)
      feedback = mic.movingData() ? "Accelerometer connected" : "Checking for motion data…";
    set(
        signal,
        choice.count > 0
            ? "Group • " + choice.count + " taps"
            : mic == null && tapSwitch.active
                ? "Motion standby · Microphone off"
                : mic == null ? "On this device   ·   No audio saved" : feedback);

    set(
        micBtn,
        mic != null ? "Stop microphone" : model == null ? "Start setup" : "Resume listening");
    auxBtn.setVisibility(pending >= 0 || rhythm.learning >= 0 ? View.VISIBLE : View.GONE);
    bar.setVisibility(learning || phase == REST && pending < 0 ? View.GONE : View.VISIBLE);
    int high =
        learning
            ? -4
            : pending >= 0
                ? pending + 10
                : phase == LISTEN && !quick && !speaking && hold <= t
                    ? choice.index(t, SPEED[speedIndex])
                    : -1;
    if (phase == LISTEN
        && pending < 0
        && !speaking
        && hold <= t
        && (mode >= 2 || spokenScan() || rhythm.learning >= 0))
      high = rhythm.learning >= 0 ? -1 : spokenScan() ? cueIndex : mode == 4 ? pinned : -1;
    if (high != painted) {
      painted = high;
      for (int i = 0; i < 6; i++) {
        TextView tile = tiles[i];
        boolean pick = pending == i, on = high == i;
        tile.setEnabled(!learning && !speaking);
        tile.setAlpha(learning ? .55f : 1f);
        tile.setSelected(pick || on);
        tile.setTextColor(pick ? WHITE : INK);
        tile.setBackground(bg(pick ? RUST : on ? PALE : BG, 14, on ? RUST : 0));
        tile.setText(
            (on ? "▶  " : pick ? "✓  " : quick && i < 2 ? (i + 2) + "×  " : "") + words[i]);
        tile.setContentDescription(
            words[i] + (pick ? ", selected, touch again to confirm" : on ? ", highlighted" : ""));
      }
    }
  }

  void requestMic() {
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
        != PackageManager.PERMISSION_GRANTED) {
      new AlertDialog.Builder(this)
          .setTitle("Learn taps on this surface")
          .setMessage(
              "TapVoice listens while this screen is active. It compares short sounds with your"
                  + " examples on this phone. Audio is never saved. You can also use the phrase"
                  + " board by touch.")
          .setNegativeButton("Touch only", null)
          .setPositiveButton(
              "Continue",
              (d, w) -> requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, 11))
          .show();
    } else start();
  }

  boolean motionMissing, permissionStart;

  @Override
  public void onRequestPermissionsResult(int code, String[] names, int[] grants) {
    super.onRequestPermissionsResult(code, names, grants);
    if (code == 54 && grants.length > 0 && grants[0] == 0) {
      show(3);
      care.bluetooth();
      return;
    }
    if (code == 54 || code == 55 || code == 78) {
      care.permissionDialog = false;
      toast(
          grants.length > 0 && grants[0] == 0
              ? "Permission enabled. Choose the option again."
              : "Permission unavailable.");
      return;
    }
    if (code == 19) {
      if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
        if (resumed) {
          if (mic == null) start();
        } else awaitSession = true;
        toast("Notifications enabled. Tap Listen with screen off again.");
      } else toast("Notifications are needed for a visible stop button.");
      return;
    }
    if (code != 11) return;
    if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
      if (resumed) start();
      else permissionStart = true;
    } else {
      notice = "Microphone permission is off. Touch a phrase twice to use the board.";
      show(0);
      if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO))
        new AlertDialog.Builder(this)
            .setMessage("Microphone access can be enabled in Android app settings.")
            .setNegativeButton("Close", null)
            .setPositiveButton(
                "App settings",
                (d, w) ->
                    startActivity(
                        new Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName()))))
            .show();
    }
  }

  void start() {
    stopListening();
    motionMissing = false;
    training = model == null;
    if (training) examples.clear();
    phase = BASE;
    feedback = "Checking the room";
    notice = "";
    mic = new Capture(this, this);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    show(0);
  }

  void stopListening() {
    discardTalk();
    startedByTaps = false;
    tapSwitch.stop();
    choosingRhythm = false;
    slideStart = null;
    endBackground();
    cueBusy = false;
    rhythm.reset();
    if (training && model == null && prefs.contains(profileKey())) loadProfile();
    if (mic != null) mic.stop();
    mic = null;
    phase = REST;
    testing = false;
    training = false;
    if (speech != null) speech.stop();
    speaking = false;
    hold = voiceGate = 0;
    choice.clear(now());
    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  }

  @Override
  public void failure(String cause) {
    boolean restoring = training && model == null;
    stopListening();
    if (restoring) loadProfile();
    notice = cause + (restoring && model != null ? " Previous profile retained." : "");
    show(0);
  }

  boolean scanVoiceFailed;

  boolean spokenScan() {
    return mode == 2
        || mode == 0 && voice && !scanVoiceFailed && prefs.getBoolean("readScan", true);
  }

  void listen() {
    scanVoiceFailed = false;
    cueIndex = -1;
    cueDue = now() + 800;
    phase = LISTEN;
    training = false;
    choice.clear(now());
    next = now() + 650;
    mic.ignoreBefore = next;
    feedback =
        fused()
            ? "Sound and surface motion required"
            : model.paired ? "Audio only by preference" : "Audio only • weak or unavailable motion";
    updateBadge();
    render();
  }

  @Override
  public void sound(Detector.Sample e) {
    if (cueBusy || mic == null || e.time < next || e.time < voiceGate || speaking || e.time < hold)
      return;
    if (phase == LEARN) {
      if (mic.worker != null && !mic.movingData()) motionMissing = true;
      examples.add(e);
      next = now() + 850;
      mic.ignoreBefore = next;
      feedback = "Example " + examples.size() + " / " + total();
      if (examples.size() == total()) {
        if (motionMissing) {
          for (int i = 0; i < examples.size(); i++) {
            Detector.Sample old = examples.get(i);
            examples.set(i, new Detector.Sample(old.time, old.f, 0));
          }
        }
        Detector.Model candidate = new Detector.Model(examples);
        if (candidate.reliableExamples() < 3) {
          model = null;
          failure(
              "The examples overlap. Try closer, more consistent taps and different background"
                  + " sounds.");
          return;
        }
        model = candidate;
        prefs.edit().putString(profileKey(), model.encode()).apply();
        reason = "";
        lastResult = "Choose a test below";
        listen();
        show(0);
      }
      render();
      return;
    }
    if (phase != LISTEN) return;
    if (fused() && !mic.movingData() && mic.worker != null) {
      failure("Motion signal lost. Check placement or retrain.");
      return;
    }
    Detector.Verdict v = model.predict(e, fused());
    feedback = v.why + "  •  " + (now() - e.time) + " ms";
    diagnostics =
        v.why
            + " · Sound distance "
            + value(v.distance)
            + " / "
            + value(model.radius)
            + " · Motion "
            + value(e.motion)
            + " m/s²"
            + (e.f.length > 7 ? " · Low band " + Math.round(e.f[7] * 100) + "%" : "")
            + (model.set[0].f.length == 7 ? " · Legacy profile" : "");
    if (!v.accepted
        && page == 0
        && (rhythm.learning >= 0 || mode == 3)
        && !control.active
        && !chat.active)
      feedback =
          "Tap ignored · "
              + v.why
              + (v.why.contains("vibration") ? ". Try closer." : ". Try the trained spot.");
    if (v.accepted) accepted++;
    else rejected++;
    if (page == 1) {
      if (testing && e.time >= begin && e.time < end) recordEvent(e, v, now() - e.time);
    } else if (page == 0 && v.accepted) {
      if ((talking() || chat.active) && tapSwitch.hold(e)) return;
      if (talking()) {
        talk.tap(e.time);
        return;
      }
      if (chat.active) {
        chat.tap(e.time);
        return;
      }
      if (control.active) {
        control.taps.add(e.time);
        return;
      }
      if (choice.scheduled) {
        cancelSend();
        return;
      }
      if (!tapSwitch.hold(e)) acceptMovement(e);
    } else if (!v.accepted) choice.count = 0;
    render();
  }

  void acceptMovement(Detector.Sample e) {
    if (mode == 1 && rhythm.learning < 0 && !tapSwitch.active)
      Feedback.play(this, mic, 0, haptic());
    if (story) {
      nextPage();
      return;
    }
    if (mode == 5 && rhythm.learning < 0) {
      if (!talking()) session().idle(rhythm, e.time);
      return;
    }
    if (rhythm.learning >= 0 || mode == 3) {
      if (rhythm.learning >= 0
          && !rhythm.times.isEmpty()
          && e.time - rhythm.times.get(rhythm.times.size() - 1) > Rhythm.MAX_GAP)
        rhythm.times.clear();
      rhythm.add(e.time);
      feedback = "Heard " + rhythm.times.size() + " tap" + (rhythm.times.size() == 1 ? "" : "s");
      if (rhythm.learning >= 0 && rhythm.times.size() == rhythm.target) finishRhythm();
    } else if (mode == 4) {
      if (e.time < choice.lock || e.time < choice.start) return;
      if (schedule(pinned)) return;
      outcome(choice.choose(pinned, e.time, now()));
      if (choice.pending >= 0) preview();
    } else if (spokenScan()) {
      if (!cueBusy
          && cueIndex >= 0
          && e.time >= cueOpen
          && e.time <= cueDue
          && e.time >= choice.lock) {
        int pick = choice.pending >= 0 ? choice.pending : cueIndex;
        outcome(choice.choose(pick, e.time, now()));
        if (choice.pending >= 0) preview();
      }
    } else outcome(choice.tap(e.time, now(), SPEED[speedIndex], quick));
  }

  void outcome(int i) {
    if (i == -2) {
      if (mic != null) Feedback.play(this, mic, 3, haptic());
      feedback = "Preview expired or group ignored";
      return;
    }
    if (i < 0) return;
    rhythm.times.clear();
    confirmed++;
    if (mic != null) Feedback.play(this, mic, 2, haptic());
    chat.record(i);
    speakConfirmed(words[i], lang());
  }

  void speakConfirmed(String phrase, String code) {
    care.send(phrase);
    spoken = phrase;
    speaking = true;
    notice = "Speaking on this phone";
    if (mic != null) mic.ignoreBefore = Long.MAX_VALUE;
    if (!voice
        || !speech.say(
            spoken,
            code,
            () -> afterVoice("Spoken • ready for the next phrase"),
            () -> afterVoice("Text only • voice unavailable")))
      afterVoice(
          voice
              ? "Text only • install an offline voice in Android settings"
              : "Text only • voice turned off");
  }

  void afterVoice(String message) {
    speaking = false;
    notice = message;
    hold = now() + (message.startsWith("Text only") ? 3500 : 1650);
    voiceGate = now() + 650;
    if (mic != null) mic.ignoreBefore = voiceGate;
    choice.clear(hold);
    cueIndex = -1;
    cueDue = hold + 250;
    painted = -99;
    render();
  }

  @Override
  public boolean dispatchTouchEvent(MotionEvent e) {
    if (tapSwitch.active
        && (e.getActionMasked() == MotionEvent.ACTION_DOWN
            || e.getActionMasked() == MotionEvent.ACTION_UP)) tapSwitch.reset();
    if (choice.scheduled && e.getActionMasked() == MotionEvent.ACTION_DOWN) {
      cancelSend();
      return true;
    }
    if (mic != null
        && !speaking
        && (e.getActionMasked() == MotionEvent.ACTION_DOWN
            || e.getActionMasked() == MotionEvent.ACTION_UP))
      mic.ignoreBefore = Math.max(mic.ignoreBefore, now() + 390);
    return super.dispatchTouchEvent(e);
  }

  final Runnable tick =
      new Runnable() {
        @Override
        public void run() {
          if (!resumed) return;
          tapSwitch.tick();
          if (mic != null) {
            if (wave != null) wave.push(mic.level);
            if (phase == BASE && mic.ready) {
              if (training) {
                phase = LEARN;
                feedback = "Wait between samples";
                next = 0;
              } else if (fused() && !mic.movingData())
                failure("Motion unavailable. Choose microphone only in Settings or retrain.");
              else {
                listen();
                show(0);
                if (startedByTaps) {
                  startedByTaps = false;
                  Feedback.play(MainActivity.this, mic, 2, false);
                }
                if (slideStart != null) {
                  Pairing p = slideStart;
                  slideStart = null;
                  control.open(p);
                }
              }
            } else if (phase == LISTEN && fused() && !mic.movingData())
              failure("Motion signal lost. Check placement or select microphone only.");
          }
          if (page == 2) chat.refresh();
          // Keep the original option and its timestamp until the gesture settles.
          if (tapSwitch.seq.count > 0 && mic != null && !choice.scheduled) {
            render();
            handler.postDelayed(this, 75);
            return;
          }
          chat.pump();
          if (talk != null) talk.tick();
          if (chat.active) chat.tick();
          else if (!talking() && page == 0) {
            int old = choice.pending;
            outcome(choice.update(now()));
            if (quick && old < 0 && choice.pending >= 0 && mic != null && voice && background)
              preview();
            if (old >= 0 && choice.pending < 0) {
              cueDue = now() + 300;
              cueIndex = -1;
            }
            if (control.active) control.tick();
            else accessTick();
          }
          if (testing && now() >= end + 520) finishTrial();
          if (run.active && !testing && now() >= run.resumeAt) guidedStep();
          render();
          handler.postDelayed(this, 75);
        }
      };

  @Override
  protected void onResume() {
    super.onResume();
    resumed = true;
    if (boundService != null && boundService.ending) sessionEnded();
    else if (boundService != null && boundService.visible != this) boundService.attach(this);
    else if (ListeningService.live && !bound) bindSession();
    if (slidesPending != null) {
      Pairing p = slidesPending;
      slidesPending = null;
      if (model != null && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == 0) {
        new AlertDialog.Builder(this)
            .setTitle("Connect to slide viewer?")
            .setMessage(
                "Return the phone to the same position on "
                    + surface
                    + ". Only slide navigation and page numbers are shared with "
                    + p.ip
                    + ".")
            .setNegativeButton("Cancel", null)
            .setPositiveButton(
                "Connect",
                (d, n) -> {
                  if (page == 0 && care.link == null) {
                    start();
                    slideStart = p;
                  }
                })
            .show();
      }
    }
    handler.removeCallbacks(tick);
    handler.post(tick);
    if (awaitSession) {
      awaitSession = false;
      start();
      return;
    }
    if (permissionStart) {
      permissionStart = false;
      start();
    }
  }

  @Override
  protected void onPause() {
    if (chat.active) show(0);
    chat.stopVoice();
    resumed = false;
    tapSwitch.stop();
    if (care.permissionDialog && care.receiving()) {
      handler.removeCallbacks(tick);
      super.onPause();
      return;
    }
    if (background
        && boundService != null
        && !boundService.ending
        && !isFinishing()
        && (phase == LISTEN && page == 0 || page == 3 && care.receiving())) {
      handler.removeCallbacks(tick);
      boundService.detach(this);
      super.onPause();
      return;
    }
    if (care.receiving()) care.close();
    handler.removeCallbacks(tick);
    boolean wasOn = mic != null;
    stopListening();
    if (wasOn) notice = "Listening paused for privacy. Check the surface before resuming.";
    if (page != 2) show(0);
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    chat.engine.close();
    chat.stopVoice();
    if (background && boundService != null && boundService.visible == null) {
      unbindSession();
      background = false;
    }
    stopListening();
    care.close();
    handler.removeCallbacksAndMessages(null);
    speech.close();
    tapSwitch.stop();
    super.onDestroy();
  }

  @Override
  public void onBackPressed() {
    if (control.active || chat.active || talking()) {
      show(0);
      return;
    }
    if (story) {
      show(0);
      return;
    }
    if (page != 0) {
      speech.stop();
      show(0);
    } else super.onBackPressed();
  }

  final FieldRun run = new FieldRun();
  Button guideButton;
  TextView runReport;

  void guidedStep() {
    if (!run.active || mic == null || page != 1 || testing) return;
    int stimulus = FieldRun.PLAN[run.index];
    if (stimulus >= 0) noiseIndex = stimulus;
    noiseLabel.setText("Noise type   ·   " + distractions[noiseIndex]);
    trial(stimulus < 0);
  }

  void toggleRun() {
    if (run.active) {
      run.stop();
      testing = false;
      lastResult = "Stopped · Completed trials kept";
      render();
      return;
    }
    if (testing || mic == null) return;
    run.start(UUID.randomUUID().toString().substring(0, 8));
    runReport.setText(FieldRun.report(rows, run.id));
    runReport.setVisibility(View.VISIBLE);
    scroll.scrollTo(0, 0);
    guidedStep();
  }

  boolean audioDetected;
  int events;
  long audioDelay;
  String lastResult = "Choose the expected sound before each test.";
  Button toggle;

  void lab() {
    text(body, "Test lab", 26, INK, true, 10);
    info(body, "Compare sound alone with sound + motion. Speech output stays off during tests.");
    LinearLayout card = panel(INK);
    text(
        card,
        surface.toUpperCase(Locale.ROOT)
            + "   /   "
            + (mic == null ? "PAUSED" : fused() ? "MIC + MOTION" : "MIC ONLY"),
        12,
        APRICOT,
        true,
        0);
    labStatus = text(card, "", 20, WHITE, true, 8);
    labStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    wave = add(card, new Wave(this), 9);
    wave.getLayoutParams().height = dp(mic == null ? 46 : 28);
    signal = text(card, "", 14, SOFT, false, 6);
    if (mic == null) {
      add(
          card,
          button(
              model == null ? "Set up on Speak tab" : "Resume on Speak tab",
              APRICOT,
              INK,
              () -> show(0)),
          13);
    } else {
      LinearLayout r = add(card, box(true), 13);
      positive = button("Test tap", APRICOT, INK, () -> trial(true));
      negative = button("Test noise", PALE, INK, () -> trial(false));
      equal(r, positive, 0);
      equal(r, negative, 8);
      if (model.paired) {
        toggle =
            add(
                card,
                button(
                    paired ? "Use microphone only" : "Use vibration check",
                    0xff504943,
                    WHITE,
                    () -> {
                      if (!paired && !mic.movingData()) {
                        toast("Motion unavailable. Retrain first.");
                        return;
                      }
                      paired = !paired;
                      prefs.edit().putBoolean("paired", paired).apply();
                      feedback = "Mode changed";
                      show(1);
                    }),
                9);
      } else
        infoLight(
            card, "Vibration did not separate reliably during setup. Paired tests unavailable.");
      micBtn =
          add(
              card,
              button(
                  "Stop microphone",
                  0xff504943,
                  WHITE,
                  () -> {
                    stopListening();
                    show(1);
                  }),
              8);
    }
    if (mic != null) {
      noiseLabel =
          add(
              body,
              button(
                  "Noise type   ·   " + distractions[noiseIndex],
                  PALE,
                  RUST,
                  () -> {
                    if (testing) return;
                    new AlertDialog.Builder(this)
                        .setTitle("Label the next noise")
                        .setSingleChoiceItems(
                            distractions,
                            noiseIndex,
                            (d, i) -> {
                              noiseIndex = i;
                              noiseLabel.setText("Noise type   ·   " + distractions[i]);
                              d.dismiss();
                            })
                        .show();
                  }),
              10);
    }
    LinearLayout guided = panel(WHITE);
    text(guided, "Guided check", 18, INK, true, 0);
    info(
        guided,
        "Follow 10 timed prompts. Move as trained, clap, speak or knock elsewhere on the table."
            + " Wait for the countdown before acting.");
    if (mic != null)
      guideButton = add(guided, button("Start 10 trials", INK, WHITE, this::toggleRun), 12);
    runReport = text(guided, FieldRun.report(rows, run.id), 15, INK, true, 10);
    if (run.id.isEmpty()) runReport.setVisibility(View.GONE);
    sensorPanel();
    compareMoves();
    LinearLayout report = panel(WHITE);
    text(report, "All trials on " + surface, 18, INK, true, 0);
    info(report, "Includes previous runs and movement profiles on this surface.");
    labStats = text(report, "", 15, INK, false, 8);
    summary();
    info(
        report,
        "Test one tap or one distraction per window. Try speech, a clap and another person tapping"
            + " nearby. Each trial records whether any event was accepted. Latency runs from"
            + " detected audio onset to the decision.");
    add(report, button("Export results as CSV", PALE, RUST, this::export), 12);
    add(
        report,
        button(
            "Clear results",
            WHITE,
            RUST,
            () ->
                new AlertDialog.Builder(this)
                    .setMessage("Clear all labelled trials on this phone?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton(
                        "Clear",
                        (d, w) -> {
                          testing = false;
                          run.stop();
                          run.id = "";
                          if (runReport != null) runReport.setVisibility(View.GONE);
                          rows.clear();
                          if (compare != null) compare.setText(comparison());
                          reason = "";
                          saveRows();
                          lastResult = "Results cleared";
                          summary();
                        })
                    .show()),
        5);
    info(
        body,
        "Test records stay on this phone until cleared. They contain no phrase text, recordings or"
            + " personal identifiers.");
  }

  void infoLight(LinearLayout card, String msg) {
    text(card, msg, 14, SOFT, false, 10);
  }

  void renderLab(long t) {
    meters(t);
    if (mic == null) {
      set(labStatus, "Listening is off");
      set(signal, "Calibrate or resume, then return here.");
      return;
    }
    boolean idle = !testing && !run.active;
    positive.setEnabled(idle);
    noiseLabel.setEnabled(idle);
    negative.setEnabled(idle);
    if (toggle != null) toggle.setEnabled(idle);
    if (guideButton != null) {
      guideButton.setEnabled(run.active || !testing);
      set(guideButton, run.active ? "Stop guided check" : "Start 10 trials");
    }
    if (run.active) {
      String task =
          target
              ? "Move once"
              : noiseIndex == 1
                  ? "Speak once"
                  : noiseIndex == 3 ? "Knock farther away" : "Clap once";
      set(
          labStatus,
          !testing
              ? lastResult
              : (run.index + 1)
                  + " / 10   ·   "
                  + (t < begin
                      ? "Wait"
                      : t >= end ? "Checking" : task + "  " + ((end - t + 999) / 1000) + " s"));
      set(
          signal,
          !testing ? "Prepare for the next prompt" : t < begin ? "Next   ·   " + task : feedback);
      return;
    }
    set(
        labStatus,
        !testing
            ? lastResult
            : t < begin
                ? "Get ready…"
                : t >= end
                    ? "Checking…"
                    : (target
                            ? "Tap once"
                            : distractions[noiseIndex].equals("Other")
                                ? "Make a noise"
                                : distractions[noiseIndex])
                        + "  ·  "
                        + ((end - t + 999) / 1000)
                        + " s");
    set(signal, feedback);
  }

  void recordEvent(Detector.Sample e, Detector.Verdict v, long delay) {
    events++;
    if (!detected && (!audioDetected || v.accepted)) {
      reason = v.why;
      eventPeak = e.motion;
    }
    if (!audioDetected && model.predict(e, false).accepted) {
      audioDetected = true;
      audioDelay = delay;
    }
    if (!detected && v.accepted) {
      detected = true;
      latency = delay;
    }
  }

  void trial(boolean tap) {
    if (mic == null || testing) return;
    target = tap;
    testing = true;
    audioDetected = false;
    audioDelay = -1;
    events = 0;
    reason = "";
    eventPeak = 0;
    detected = false;
    latency = -1;
    begin = now() + (run.active ? 2100 : 1100);
    end = begin + 3000;
    render();
  }

  void finishTrial() {
    testing = false;
    lastResult =
        (target == detected ? "Correct" : "Mismatch")
            + "  ·  "
            + (detected
                ? "Tap accepted"
                : audioDetected ? "Motion veto" : events == 0 ? "No sound detected" : "Rejected");
    if (events == 0) reason = "No sound detected";
    rows.add(
        surface
            + ","
            + (fused() ? "paired" : "audio")
            + ","
            + (target ? "tap" : "noise")
            + ","
            + (detected ? 1 : 0)
            + ","
            + (latency < 0 ? "" : latency)
            + ","
            + (audioDetected ? 1 : 0)
            + ","
            + (audioDelay < 0 ? "" : audioDelay)
            + ","
            + events
            + ","
            + (target ? "Tap" : distractions[noiseIndex])
            + ","
            + reason
            + ","
            + (events == 0 ? "" : value(eventPeak))
            + ","
            + value(model.threshold)
            + ","
            + model.matches
            + ","
            + value(model.background)
            + ","
            + value(model.tapMedian)
            + ",2.1-rc4,"
            + MOVES[movement]
            + ","
            + model.positives
            + ","
            + (run.active ? run.id : ""));
    if (run.active) {
      run.advance(now());
      runReport.setText(FieldRun.report(rows, run.id));
      if (!run.active) {
        lastResult = "10 trials finished";
        feedback = "See Guided check for this run.";
      }
    }
    saveRows();
    summary();
    if (compare != null) compare.setText(comparison());
  }

  void saveRows() {
    prefs.edit().putString("trials", android.text.TextUtils.join("\n", rows)).apply();
  }

  void summary() {
    StringBuilder b = new StringBuilder();
    int blocked = 0, lost = 0;
    for (String row : rows) {
      String[] r = row.split(",", -1);
      if (r[0].equals(surface) && r[1].equals("paired") && r[3].equals("0") && r[5].equals("1")) {
        if (r[2].equals("tap")) lost++;
        else blocked++;
      }
    }
    if (blocked + lost > 0)
      b.append("Motion blocked ")
          .append(blocked)
          .append(" distractions and ")
          .append(lost)
          .append(" intended taps.\n\n");
    for (String mode : new String[] {"paired", "reference", "audio"}) {
      int tn = 0, tp = 0, nn = 0, fp = 0;
      List<Long> delay = new ArrayList<>();
      for (String row : rows) {
        String[] r = row.split(",", -1);
        boolean ref = mode.equals("reference");
        if (!r[0].equals(surface) || !r[1].equals(ref ? "paired" : mode)) continue;
        if (ref) {
          r[3] = r[5];
          r[4] = r[6];
        }
        if (r[2].equals("tap")) {
          tn++;
          if (r[3].equals("1")) {
            tp++;
            delay.add(Long.parseLong(r[4]));
          }
        } else {
          nn++;
          if (r[3].equals("1")) fp++;
        }
      }
      Collections.sort(delay);
      int n = delay.size();
      if (tn + nn == 0
          && (mode.equals("reference")
              || mode.equals("paired") && !fused()
              || mode.equals("audio") && fused())) continue;
      b.append(
              mode.equals("audio")
                  ? "Mic only"
                  : mode.equals("reference") ? "Same trials without motion" : "Mic + motion")
          .append("  ·  ")
          .append(surface)
          .append("\nTaps detected  ")
          .append(tn == 0 ? "—" : tp + " / " + tn)
          .append("\nFalse accepts  ")
          .append(nn == 0 ? "—" : fp + " / " + nn)
          .append("\nMedian latency  ")
          .append(n == 0 ? "—" : ((delay.get(n / 2) + delay.get((n - 1) / 2)) / 2) + " ms")
          .append("\n\n");
    }
    labStats.setText(b.toString().trim() + "\n\nAll surfaces  ·  " + rows.size() + " trials");
  }

  String csv() {
    StringBuilder out =
        new StringBuilder(
            "surface,mode,expected,accepted,latency_ms,audio_only_accepted,audio_only_latency_ms,event_count,stimulus,decision,peak_delta_ms2,threshold_ms2,calibration_hits,noise_max_ms2,tap_median_ms2,version,movement,training_count,run_id\n");
    for (String row : rows) {
      out.append(row);
      for (int i = row.split(",", -1).length; i < 19; i++) out.append(",");
      out.append("\n");
    }
    return out.toString();
  }

  void export() {
    if (run.active || testing) {
      toast("Finish or stop the trial first.");
      return;
    }
    if (rows.isEmpty()) {
      toast("Complete a labelled test first.");
      return;
    }
    Intent i =
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_TITLE, "TapVoice-trials.csv");
    try {
      startActivityForResult(i, 23);
    } catch (ActivityNotFoundException e) {
      toast("No file picker available");
    }
  }

  @Override
  protected void onActivityResult(int code, int result, Intent i) {
    super.onActivityResult(code, result, i);
    if (code == 77) {
      if (result == RESULT_OK
          && i != null
          && i.getData() != null
          && "content".equals(i.getData().getScheme())) LocalModel.install(this, i.getData());
      show(2);
      return;
    }
    if (code == 60 || code == 61) {
      if (result == RESULT_OK && i != null) Backup.file(this, i.getData(), code == 60);
      return;
    }
    if (code == 63) {
      if (result == RESULT_OK && i != null) {
        Pairing p = Pairing.parse(i.getStringExtra("pair"));
        if (p != null && p.slides) slidesPending = p;
        else toast("Scan a TapVoice viewer code");
      }
      return;
    }
    if (code == 37) {
      show(3);
      if (result == RESULT_OK && i != null) care.scanned(i.getStringExtra("pair"));
      return;
    }
    if (code != 23 || result != RESULT_OK || i == null || i.getData() == null) return;
    try (OutputStream out = getContentResolver().openOutputStream(i.getData())) {
      out.write(csv().getBytes(StandardCharsets.UTF_8));
      toast("Trials exported");
    } catch (Exception e) {
      toast("Could not save the CSV");
    }
  }

  interface Pick {
    void selected(int n);
  }

  void picker(String title, String[] options, int checked, Pick fn) {
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setSingleChoiceItems(
            options,
            checked,
            (d, i) -> {
              d.dismiss();
              fn.selected(i);
              show(2);
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void option(LinearLayout h, String s, Runnable r) {
    Button v = add(h, button(s, PALE, RUST, r), 9);
    v.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
  }

  void voiceLabel() {
    if (voiceStatus == null || speech == null) return;
    voiceStatus.setText(
        !voice
            ? "Display only"
            : speech.local(lang()) != null
                ? "Local voice available"
                : "No local voice detected yet. Install a voice in Android text-to-speech settings"
                    + " for offline speech.");
  }

  void settings() {
    text(body, "Settings", 26, INK, true, 10);
    info(body, "TapVoice 2.1 RC4   ·   Listening pauses here.");
    chat.settings();
    LinearLayout general = panel(WHITE);
    text(general, "Communication", 18, INK, true, 0);
    option(
        general,
        "Four-tap mic switch · " + (tapSwitch.enabled() ? "On" : "Off"),
        () -> {
          if (tapSwitch.enabled()) {
            prefs.edit().putBoolean("tapSwitch", false).apply();
            show(2);
            return;
          }
          new AlertDialog.Builder(this)
              .setTitle("Allow four taps to start the microphone?")
              .setMessage(
                  "After setup, leave Speak open. The screen stays awake and the motion sensor"
                      + " waits for four quick taps while the mic is off. Four more stop listening."
                      + " Start after the tone. Leave about 300 ms between taps, then pause. Other"
                      + " people knocking on this surface could also activate it. This reserves the"
                      + " four-tap pattern and briefly delays normal movements. It pauses in other"
                      + " tabs, training, Control and screen-off sessions.")
              .setNegativeButton("Cancel", null)
              .setPositiveButton(
                  "Enable",
                  (d, n) -> {
                    prefs.edit().putBoolean("tapSwitch", true).apply();
                    tapSwitch.unavailable = false;
                    show(2);
                  })
              .show();
        });
    option(
        general,
        "Quick Send · " + (fastSend() ? "On" : "Off"),
        () -> {
          if (fastSend()) {
            prefs.edit().putBoolean("fastSend", false).apply();
            show(2);
            return;
          }
          new AlertDialog.Builder(this)
              .setTitle("Enable Quick Send?")
              .setMessage(
                  "A pinned movement or learned rhythm will speak and share with a connected"
                      + " caregiver after three seconds. Move again or touch to cancel. Use only"
                      + " for routine messages.")
              .setNegativeButton("Cancel", null)
              .setPositiveButton(
                  "Enable",
                  (d, i) -> {
                    prefs.edit().putBoolean("fastSend", true).apply();
                    show(2);
                  })
              .show();
        });
    option(
        general,
        "Vibration feedback · " + (haptic() ? "On" : "Off"),
        () -> {
          prefs.edit().putBoolean("haptic", !haptic()).apply();
          show(2);
        });
    LinearLayout files = panel(WHITE);
    text(files, "Boards and preferences", 18, INK, true, 0);
    info(
        files,
        "Backup files contain private phrase text. Store them securely. Calibration and test"
            + " records stay here.");
    option(files, "Save backup", () -> Backup.pick(this, true));
    option(files, "Restore backup", () -> Backup.pick(this, false));
    option(
        general,
        "Language   ·   " + LANGS[language],
        () ->
            picker(
                "Phrase language",
                LANGS,
                language,
                n -> {
                  language = n;
                  prefs.edit().putInt("lang", n).apply();
                  loadWords();
                }));
    option(
        general,
        "Mode   ·   " + MODES[mode],
        () -> picker("Table input", MODES, mode, this::setMode));
    if (mode == 5) {
      option(general, "My words · Edit names and objects", this::editConcept);
      option(
          general,
          "Rhythm shortcuts · " + (prefs.getBoolean("shortcuts", true) ? "On" : "Off"),
          () -> {
            prefs.edit().putBoolean("shortcuts", !prefs.getBoolean("shortcuts", true)).apply();
            show(2);
          });
      info(
          general,
          "One movement opens the menu. Move after the tone to choose, then confirm after the"
              + " preview. Set up shortcuts in Speak → Listening tools.");
    }
    option(general, "Board   ·   " + BOARDS[board], this::boardPicker);
    if (mode == 4) {
      option(
          general,
          "Pinned   ·   " + words[pinned],
          () -> picker("Pin one phrase", words, pinned, this::choosePin));
      info(
          general,
          "Skip scanning. Make one movement to preview this phrase and a second to confirm. Touch"
              + " still works for any phrase.");
    }
    option(
        general,
        "Time to confirm   ·   " + choice.duration / 1000 + " s",
        () ->
            picker(
                "Time to confirm",
                new String[] {"5 seconds", "8 seconds", "12 seconds", "20 seconds"},
                window,
                n -> {
                  window = n;
                  choice.duration = DURATIONS[n];
                  prefs.edit().putInt("window", n).apply();
                }));
    if (mode == 0)
      option(
          general,
          "Read highlighted phrases · " + (prefs.getBoolean("readScan", true) ? "On" : "Off"),
          () -> {
            boolean on = !prefs.getBoolean("readScan", true);
            if (on) voice = true;
            prefs.edit().putBoolean("readScan", on).putBoolean("voice", voice).apply();
            show(2);
          });
    if (spokenScan())
      info(
          general,
          "Listen to each phrase. Move once after it finishes. Repeat after the spoken preview to"
              + " confirm. Requires a local voice.");
    if (mode == 3 && !fastSend())
      info(
          general,
          "After setup, scroll to Listening tools on Speak to teach rhythms. Repeat a recognised"
              + " rhythm to confirm.");
    option(general, "Movement   ·   " + MOVES[movement], this::pickMove);
    option(
        general,
        shortSetup ? "Setup   ·   Quick (3 + 1)" : "Setup   ·   Full (5 + 3)",
        () -> {
          shortSetup = !shortSetup;
          prefs.edit().putBoolean("shortSetup", shortSetup).apply();
          show(2);
        });
    String[] speeds = {"1.6 seconds", "2.6 seconds", "4 seconds", "6 seconds"};
    if (mode == 0 || mode == 2 || mode == 5)
      option(
          general,
          "Time per phrase   ·   " + speeds[speedIndex],
          () ->
              picker(
                  "Time per phrase",
                  speeds,
                  speedIndex,
                  n -> {
                    speedIndex = n;
                    prefs.edit().putInt("speed", n).apply();
                  }));
    else if (quick)
      info(
          general,
          "Tap twice for the first phrase or three times for the second. Space taps 0.2–0.6 seconds"
              + " apart. Repeat the group after the preview. Other tiles remain available by"
              + " touch.");
    option(
        general,
        voice ? "Speech   ·   On" : "Speech   ·   Off",
        () -> {
          if (mode == 5 && voice) {
            toast("Spoken menus need speech. Choose another mode to disable voice.");
            return;
          }
          voice = !voice;
          prefs.edit().putBoolean("voice", voice).apply();
          show(2);
        });
    voiceStatus = text(general, "", 14, MUTED, false, 9);
    voiceLabel();
    option(
        general,
        "Test local voice",
        () -> {
          if (!speech.say(words[0], lang(), () -> {}, () -> toast("Voice unavailable")))
            toast("No installed local voice");
        });
    LinearLayout sensors = panel(WHITE);
    text(sensors, "Surface and privacy", 18, INK, true, 0);
    option(sensors, "Surface   ·   " + surface, this::selectSurface);
    option(
        sensors,
        large ? "Large phrases   ·   On" : "Large phrases   ·   Off",
        () -> {
          large = !large;
          prefs.edit().putBoolean("large", large).apply();
          show(2);
        });
    option(
        sensors,
        paired ? "Motion check   ·   Automatic" : "Motion check   ·   Off",
        () -> {
          paired = !paired;
          prefs.edit().putBoolean("paired", paired).apply();
          show(2);
        });
    info(
        sensors,
        "Automatic mode uses motion when all three quick or four of five full examples produce"
            + " distinct vibrations. Audio-only mode may accept more distractions.");
    info(
        sensors,
        "Each surface saves features on this phone. Retrain whenever the phone moves. Trial"
            + " summaries and phrases stay in private app storage. Speech uses an installed Android"
            + " voice. Care shares questions and confirmed phrases via Wi-Fi or Bluetooth. Camera"
            + " access is optional for QR pairing.");
    option(
        sensors,
        "QR library licence",
        () -> {
          try (java.io.InputStream in =
                  getResources()
                      .openRawResource(
                          getResources().getIdentifier("zxing_license", "raw", getPackageName()));
              java.util.Scanner scanner = new java.util.Scanner(in, "UTF-8")) {
            String license = scanner.useDelimiter("\\A").next();
            new AlertDialog.Builder(this)
                .setTitle("ZXing Core 3.5.3")
                .setMessage(license)
                .setPositiveButton("Close", null)
                .show();
          } catch (Exception ex) {
            toast("Licence available in the repository under res/raw.");
          }
        });
    option(
        sensors,
        "Forget " + surface + " profile",
        () -> {
          model = null;
          examples.clear();
          SharedPreferences.Editor erase = prefs.edit().remove(profileKey());
          for (String key : prefs.getAll().keySet())
            if (key.startsWith("rhythm." + profileKey() + ".")) {
              String suffix = key.substring(("rhythm." + profileKey() + ".").length());
              if (suffix.matches("[a-z]{2}(_b[12]_)?[.][0-9]{1,3}")) erase.remove(key);
            }
          erase.apply();
          reason = "";
          notice = "Calibration cleared.";
          toast(notice);
          show(2);
        });
    LinearLayout edit = panel(WHITE);
    text(edit, "Edit phrases", 18, INK, true, 0);
    info(edit, "Changes save on this device for " + LANGS[language] + ".");
    for (int i = 0; i < 6; i++) {
      int n = i;
      option(
          edit,
          (i + 1) + "    " + words[i],
          () -> {
            EditText input = new EditText(this);
            input.setSingleLine(true);
            input.setText(words[n]);
            input.selectAll();
            input.setFilters(
                new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(60)});
            new AlertDialog.Builder(this)
                .setTitle("Phrase " + (n + 1))
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                    "Save",
                    (d, w) -> {
                      String value = input.getText().toString().trim();
                      if (value.isEmpty()) {
                        toast("Phrase unchanged");
                        return;
                      }
                      words[n] = value;
                      prefs.edit().putString(boardKey() + n, value).apply();
                      show(2);
                    })
                .show();
          });
    }
    option(
        edit,
        "Restore default phrases",
        () ->
            new AlertDialog.Builder(this)
                .setMessage("Restore the six default phrases for " + LANGS[language] + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                    "Restore",
                    (d, w) -> {
                      SharedPreferences.Editor editor = prefs.edit();
                      for (int i = 0; i < 6; i++) editor.remove(boardKey() + i);
                      editor.apply();
                      loadWords();
                      show(2);
                    })
                .show());
  }

  static final String[] MOVES = {
    "Fingertip", "Knuckle", "Wrist", "Elbow", "Side of hand", "Custom"
  };
  static final String[] MODES = {
    "Visual scan",
    "Two or three taps",
    "Eyes-free scan",
    "My rhythms",
    "Pinned phrase",
    "Start a conversation"
  };
  int movement, mode, cueIndex = -1;
  boolean shortSetup, background, cueBusy;
  long cueDue, cueOpen;
  Button boardSwitch, movementButton;
  LinearLayout pickRow;
  TextView compare;
  Care care;
  final Rhythm rhythm = new Rhythm();

  int positives() {
    return shortSetup ? 3 : 5;
  }

  int total() {
    return shortSetup ? 4 : 8;
  }

  String profileFor(String name, int m) {
    return "profile." + name + (m == 0 ? "" : "." + m);
  }

  void setMode(int n) {
    mode = n;
    quick = n == 1;
    if (n == 2 || n == 5 || n == 0 && prefs.getBoolean("readScan", true)) voice = true;
    prefs.edit().putInt("mode", mode).putBoolean("quick", quick).putBoolean("voice", voice).apply();
  }

  void pickMove() {
    String[] labels = MOVES.clone();
    for (int i = 0; i < labels.length; i++)
      if (prefs.contains(profileFor(surface, i))) labels[i] += "   ·   Saved";
    new AlertDialog.Builder(this)
        .setTitle("Choose a comfortable movement")
        .setSingleChoiceItems(
            labels,
            movement,
            (d, i) -> {
              d.dismiss();
              movement = i;
              prefs.edit().putInt("movement", i).apply();
              examples.clear();
              reason = "";
              loadProfile();
              show(page);
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void compareMoves() {
    LinearLayout panel = panel(WHITE);
    text(panel, "Movement comparison", 17, INK, true, 0);
    compare = text(panel, comparison(), 14, MUTED, false, 8);
  }

  String comparison() {
    StringBuilder b = new StringBuilder();
    double best = -1;
    String name = "";
    for (String m : MOVES) {
      int taps = 0, noise = 0, hits = 0, fp = 0;
      for (String row : rows) {
        String[] f = row.split(",", -1);
        if (f.length < 18
            || !f[0].equals(surface)
            || !f[16].equals(m)
            || !f[1].equals(fused() ? "paired" : "audio")) continue;
        if (f[2].equals("tap")) {
          taps++;
          if (f[3].equals("1")) hits++;
        } else {
          noise++;
          if (f[3].equals("1")) fp++;
        }
      }
      if (taps + noise > 0)
        b.append(
            m
                + "   ·   "
                + hits
                + "/"
                + taps
                + " hits   ·   "
                + fp
                + "/"
                + noise
                + " false accepts\n");
      if (taps >= 5 && noise >= 5) {
        double score = (double) hits / taps - (double) fp / noise;
        if (score > best && score > 0) {
          best = score;
          name = m;
        }
      }
    }
    return surface
        + "   ·   "
        + (fused() ? "Mic + motion" : "Mic only")
        + "\n"
        + b
        + (name.isEmpty()
            ? "Try 5 movements and 5 noises per profile. Choose the easiest comfortable movement."
            : "Best observed balance: " + name + ". Choose what feels comfortable.");
  }

  void toggleBackground() {
    if (background) {
      endBackground();
      show(0);
      return;
    }
    if (phase != LISTEN || rhythm.learning >= 0 || speaking || choice.pending >= 0) {
      toast("Wait for a listening gap after setup");
      return;
    }
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 19);
      return;
    }
    if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
      toast("Enable notifications for the Stop control");
      return;
    }
    if (mode == 0) {
      toast("Choose Eyes-free scan, Pinned phrase or a rhythm mode for screen-off use.");
      return;
    }
    if (!voice || speech.local(lang()) == null) {
      toast("Enable speech and install a local voice before locking.");
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("Listen for up to 30 minutes?")
        .setMessage(
            "The microphone stays active after you lock the phone. Voice prompts may play aloud."
                + " Stop from the notification. This uses additional battery.")
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Start session",
            (d, i) -> {
              if (!resumed || phase != LISTEN) return;
              try {
                beginSession(false);
              } catch (RuntimeException ex) {
                endBackground();
                toast("Could not start session");
              }
            })
        .show();
  }

  String diagnostics = "";
  final Control control = new Control(this);
  Pairing slidesPending, slideStart;

  boolean fastSend() {
    return prefs.getBoolean("fastSend", false);
  }

  boolean haptic() {
    return prefs.getBoolean("haptic", false);
  }

  boolean schedule(int i) {
    if (!fastSend() || choice.pending >= 0) return false;
    choice.schedule(i, now());
    Feedback.play(this, mic, 1, haptic());
    render();
    return true;
  }

  void cancelSend() {
    choice.clear(now());
    rhythm.times.clear();
    Feedback.play(this, mic, 3, haptic());
    feedback = "Quick Send cancelled";
    render();
  }

  ListeningService boundService;
  boolean bound;
  final ServiceConnection connection =
      new ServiceConnection() {
        public void onServiceConnected(ComponentName name, IBinder binder) {
          boundService = ((ListeningService.Local) binder).service();
          if (!resumed) {
            endBackground();
            return;
          }
          boundService.attach(MainActivity.this);
        }

        public void onServiceDisconnected(ComponentName name) {
          sessionEnded();
        }
      };

  void bindSession() {
    if (!bound) bound = bindService(new Intent(this, ListeningService.class), connection, 0);
  }

  void unbindSession() {
    if (bound) unbindService(connection);
    bound = false;
    boundService = null;
  }

  void beginSession(boolean receiver) {
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0) {
      care.permissionDialog = true;
      requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 55);
      return;
    }
    if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
      toast("Enable notifications first");
      return;
    }
    try {
      background = true;
      startForegroundService(
          new Intent(this, ListeningService.class).putExtra("receiver", receiver));
      bindSession();
      if (!bound) throw new IllegalStateException();
      show(receiver ? 3 : 0);
    } catch (RuntimeException ex) {
      endBackground();
      toast("Session unavailable");
    }
  }

  void sessionEnded() {
    background = false;
    unbindSession();
    if (care.receiving()) care.close();
    failure("Background session ended.");
  }

  void endBackground() {
    if (!background && !bound) return;
    background = false;
    if (boundService != null) boundService.visible = null;
    unbindSession();
    stopService(new Intent(this, ListeningService.class));
  }

  String rhythmKey(int i) {
    return "rhythm." + profileKey() + "." + boardKey() + "." + i;
  }

  double[][] bank() {
    double[][] b = new double[6][];
    for (int i = 0; i < 6; i++) b[i] = Rhythm.decode(prefs.getString(rhythmKey(i), ""));
    return b;
  }

  boolean reassignShortcut(int from, int to) {
    if (mode != 5 || !Lex.ids(prefs, language).contains(to) || prefs.contains(rhythmKey(to)))
      return false;
    String saved = prefs.getString(rhythmKey(from), "");
    if (Rhythm.decode(saved).length == 0) return false;
    prefs.edit().remove(rhythmKey(from)).putString(rhythmKey(to), saved).apply();
    discardTalk();
    rhythm.reset();
    show(0);
    return true;
  }

  void changeShortcut(int from) {
    if (background || speaking || rhythm.learning >= 0 || mic == null || phase != LISTEN) {
      toast("Use a foreground listening gap");
      return;
    }
    java.util.List<Integer> choices = new java.util.ArrayList<>(Lex.ids(prefs, language));
    choices.removeIf(i -> prefs.contains(rhythmKey(i)));
    if (choices.isEmpty()) {
      toast("Every shortcut is assigned");
      return;
    }
    String[] opts = new String[choices.size()];
    for (int i = 0; i < opts.length; i++) {
      int id = choices.get(i);
      opts[i] = (id < 6 ? "Phrase · " : id < 20 ? "Topic · " : "Word · ") + shortcutLabel(id);
    }
    choosingRhythm = true;
    rhythm.reset();
    mic.ignoreBefore = Long.MAX_VALUE;
    new AlertDialog.Builder(this)
        .setTitle("Move rhythm from " + shortcutLabel(from))
        .setItems(
            opts,
            (d, i) -> {
              if (mic != null && reassignShortcut(from, choices.get(i)))
                toast("Shortcut changed to " + shortcutLabel(choices.get(i)));
            })
        .setNegativeButton("Cancel", null)
        .setOnDismissListener(d -> finishPicker())
        .show();
  }

  void teach() {
    if (phase != LISTEN || background || speaking) {
      toast("Use a foreground listening gap");
      return;
    }
    if (cueBusy) {
      speech.stop();
      cueBusy = false;
    }
    java.util.List<Integer> ids = Lex.ids(prefs, language);
    String[] opts = new String[mode == 5 ? ids.size() : 6];
    for (int n = 0; n < opts.length; n++) {
      int id = ids.get(n);
      int count = Rhythm.decode(prefs.getString(rhythmKey(id), "")).length;
      opts[n] =
          (mode != 5 ? "" : id < 6 ? "Phrase · " : id < 20 ? "Topic · " : "Word · ")
              + shortcutLabel(id)
              + (count > 0 ? " · " + (count + 1) + " moves" : "");
    }
    choice.clear(now());
    choosingRhythm = true;
    rhythm.reset();
    cueDue = Long.MAX_VALUE;
    mic.ignoreBefore = Long.MAX_VALUE;
    new AlertDialog.Builder(this)
        .setOnCancelListener(d -> finishPicker())
        .setTitle(mode == 5 ? "Choose a shortcut" : "Choose a phrase to teach")
        .setItems(
            opts,
            (d, i) -> {
              if (mic == null) return;
              chooseRhythmLength(ids.get(i));
            })
        .show();
  }

  boolean choosingRhythm;

  void finishPicker() {
    choosingRhythm = false;
    if (mic != null) {
      next = now() + 400;
      mic.ignoreBefore = next;
      cueDue = next + 200;
      if (rhythm.learning < 0) rhythm.configure(mode == 5 ? session().bank : bank());
    }
  }

  void chooseRhythmLength(int i) {
    new AlertDialog.Builder(this)
        .setTitle("How many taps for “" + shortcutLabel(i) + "”?")
        .setItems(
            new String[] {"2 taps", "3 taps", "4 taps", "5 taps", "6 taps"},
            (d, n) -> {
              if (mic == null) return;
              rhythm.begin(i, n + 2);
              hold = 0;
              feedback = "Use the same spot. Leave 0.25–2.5 seconds between taps.";
              scroll.scrollTo(0, 0);
            })
        .setOnDismissListener(d -> finishPicker())
        .show();
  }

  void finishRhythm() {
    double[] x = rhythm.take();
    if (rhythm.learning >= 0) {
      if (x.length + 1 != rhythm.target) {
        feedback =
            "Only "
                + (x.length + 1)
                + " of "
                + rhythm.target
                + " taps heard. Retry this example closer together.";
        return;
      }
      if (!rhythm.takes.isEmpty() && !Rhythm.consistent(x, rhythm.takes.get(0))) {
        feedback = "Timing changed. Repeat the original rhythm.";
        return;
      }
      next = now() + 650;
      mic.ignoreBefore = next;
      rhythm.takes.add(x);
      feedback = "Saved example " + rhythm.takes.size() + " of 3";
      if (rhythm.takes.size() < 3) return;
      double[] pattern = rhythm.average();
      int i = rhythm.learning;
      if (tapSwitch.enabled() && Talk.reserved(pattern)) {
        rhythm.takes.clear();
        feedback = "Four rapid taps switch the mic. Try another rhythm.";
        return;
      }
      for (int j : Lex.ids(prefs, language))
        if (i != j && Rhythm.overlap(pattern, Rhythm.decode(prefs.getString(rhythmKey(j), "")))) {
          rhythm.takes.clear();
          feedback = "Too close to " + shortcutLabel(j) + ". Try a different count.";
          return;
        }
      prefs.edit().putString(rhythmKey(i), Rhythm.encode(pattern)).apply();
      setMode(mode == 5 ? 5 : 3);
      discardTalk();
      show(0);
      feedback = "Saved 3/3 · " + (pattern.length + 1) + " taps for " + shortcutLabel(i);
      return;
    }
    int i = Rhythm.match(x, bank());
    if (i < 0) {
      int saved = 0;
      boolean count = false;
      for (double[] pattern : bank()) {
        if (pattern.length > 0) saved++;
        if (pattern.length > 0 && pattern.length == x.length) count = true;
      }
      feedback =
          saved == 0
              ? "No rhythm here. Check board, language, surface and movement."
              : "Heard "
                  + (x.length + 1)
                  + " taps · "
                  + (count
                      ? "Timing unclear. Repeat the learned beat."
                      : "No saved pattern with this count.");
      return;
    }
    if (schedule(i)) return;
    outcome(choice.choose(i, now(), now()));
    if (choice.pending >= 0) preview();
  }

  void preview() {
    if (choice.pending >= 0 && mic != null) Feedback.play(this, mic, 1, haptic());
    if (choice.pending < 0 || !voice) return;
    cue(
        new String[] {"Selected. ", "चुना गया। ", "തിരഞ്ഞെടുത്തു. ", "தேர்வு. "}[language]
            + words[choice.pending]
            + new String[] {
                  " . Repeat to confirm.",
                  "। फिर से पुष्टि करें।",
                  " . ഉറപ്പിക്കാൻ ആവർത്തിക്കുക.",
                  " . உறுதிப்படுத்த மீண்டும் செய்யுங்கள்."
                }
                [language],
        lang(),
        true);
  }

  void cue(String phrase, String code, boolean preview) {
    if (preview) choice.until = now() + 24000;
    cueBusy = true;
    mic.ignoreBefore = Long.MAX_VALUE;
    Runnable done =
        () -> {
          cueBusy = false;
          if (mic == null) return;
          if (spokenScan() && cueIndex >= 0) Feedback.play(this, mic, 0, haptic());
          cueOpen = now() + (spokenScan() ? 160 : 350);
          mic.ignoreBefore = cueOpen;
          if (preview && choice.pending >= 0) {
            choice.until = cueOpen + choice.duration;
            choice.lock = cueOpen;
            cueDue = choice.until;
          } else cueDue = cueOpen + SPEED[speedIndex];
        };
    Runnable fail =
        () -> {
          done.run();
          if (mode == 0 && spokenScan() && cueIndex >= 0) {
            scanVoiceFailed = true;
            cueIndex = -1;
            choice.clear(now());
            feedback = "Offline voice unavailable · Visual scan only";
            render();
            return;
          }
          if (!story
              && (mode == 2 || mode == 4 && background)
              && mic != null
              && code.equals(lang()))
            failure(
                "Eyes-free scan needs an installed local voice. Check Settings or switch to Visual"
                    + " scan.");
        };
    if (!speech.say(phrase, code, done, fail)) fail.run();
  }

  void accessTick() {
    if (choosingRhythm || tapSwitch.seq.count > 0) return;
    if (speaking || cueBusy || now() < hold) return;
    if (!care.announcement.isEmpty()
        && voice
        && choice.pending < 0
        && rhythm.learning < 0
        && phase != BASE
        && phase != LEARN) {
      String message = care.announcement;
      String replyLang = care.replyIndex >= 0 ? lang() : "en";
      care.replyIndex = -1;
      care.announcement = "";
      if (mic != null && phase == LISTEN) {
        cueIndex = -1;
        cue(message, replyLang, false);
      } else if (mic == null) {
        cueBusy = true;
        Runnable done =
            () -> {
              cueBusy = false;
              tapSwitch.reset();
            };
        if (!speech.say(message, replyLang, done, done)) done.run();
      }
      return;
    }
    if (phase != LISTEN || mic == null || story) return;
    if (rhythm.learning >= 0 || mode == 3) {
      if (rhythm.due(now())) finishRhythm();
      return;
    }
    if (mode == 5 && rhythm.due(now())) session().group(rhythm);
    if (spokenScan() && choice.pending < 0 && now() >= cueDue + 160) {
      if (!voice) {
        failure("Enable speech to use eyes-free scan.");
        return;
      }
      if (!speech.ready && now() < cueDue + 4000) return;
      cueIndex = (cueIndex + 1) % 6;
      render();
      cue(words[cueIndex], lang(), false);
    }
  }
}
