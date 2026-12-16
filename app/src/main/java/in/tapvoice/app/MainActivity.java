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
  static final String[] CODES = {"en", "hi", "ml"}, LANGS = {"English", "हिन्दी", "മലയാളം"};
  static final String[][] DEFAULTS = {
    {"Yes", "No", "Please wait", "I need a break", "Please repeat", "Come closer"},
    {"हाँ", "नहीं", "ज़रा रुकिए", "मुझे आराम चाहिए", "फिर से कहिए", "पास आइए"},
    {"അതെ", "ഇല്ല", "കാത്തിരിക്കൂ", "വിശ്രമം വേണം", "വീണ്ടും പറയൂ", "അടുത്തു വരൂ"}
  };
  static final int[] SPEED = {1600, 2600, 4000, 6000};
  final Handler handler = new Handler(Looper.getMainLooper());
  SharedPreferences prefs;
  final Choice choice = new Choice();
  final List<Detector.Sample> examples = new ArrayList<>();
  final ArrayList<String> rows = new ArrayList<>();
  final String[] words = new String[6];
  Capture mic;
  Detector.Model model;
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
    return "profile." + surface;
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
    if (model == null) return "Learn five taps and three off-table sounds to check motion.";
    return model.matches
        + " of 5 taps crossed the motion threshold. "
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
            ? ""
            : "Last trial   ·   " + reason + "   ·   " + value(eventPeak) + " m/s²");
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
    for (int i = 0; i < 6; i++) words[i] = prefs.getString(lang() + i, DEFAULTS[language][i]);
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

  void show(int p) {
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
    String[] labels = {"Speak", "Test lab", "Settings"};
    for (int i = 0; i < 3; i++) {
      final int n = i;
      Button item =
          button(
              labels[i],
              i == page ? PALE : WHITE,
              i == page ? RUST : MUTED,
              () -> {
                if (n == page) return;
                if (phase == LEARN || phase == BASE) {
                  stopListening();
                  notice = "Setup paused. Start again on the same surface.";
                }
                if (n == 2 && mic != null) {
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
      item.setSelected(n == page);
      equal(nav, item, 2);
    }
    if (page == 0) home();
    else if (page == 1) lab();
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
      if (prefs.contains("profile." + types[i])) labels[i] += "   ·   Saved";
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

  void home() {

    LinearLayout hero = add(body, box(false), 10);
    hero.setGravity(Gravity.CENTER_HORIZONTAL);
    surfaceButton =
        add(
            hero,
            button(
                surface + (model == null ? "   ·   New surface" : "   ·   Saved profile") + "    ▾",
                PALE,
                RUST,
                this::selectSurface),
            0);
    surfaceButton.setContentDescription(
        "Change surface, " + surface + (model == null ? ", new" : ", saved"));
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
              feedback = "Choice cancelled";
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
    row.addView(label(LANGS[language] + "  •  " + (quick ? "2 / 3 taps" : "Scan"), 13, RUST, true));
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
              outcome(choice.choose(n, t, t));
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
        "Touch any phrase twice to speak it. For table taps, keep the phone flat and the screen"
            + " visible.");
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
            + "2   Follow the prompts for five separate taps and three different sounds away from"
            + " the surface.\n\n"
            + "3   Wait for a phrase to light up. Tap once to choose and again to confirm. Let it"
            + " expire to cancel.");
    info(
        guide,
        "For everyday communication with a partner. Nearby knocks can cause mistakes. Keep an"
            + " alternative available for emergencies and consent decisions.");
  }

  void set(TextView t, String s) {
    if (t != null && !s.contentEquals(t.getText())) t.setText(s);
  }

  void render() {
    if (page == 2) return;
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
      boolean pos = n < 5;
      a =
          pos
              ? "02   /   YOUR TAP     " + n + " OF 5"
              : "03   /   OTHER SOUNDS     " + (n - 5) + " OF 3";
      b = t < next ? "Sample saved" : pos ? "Tap the table once" : "Clap or snap once";
      c =
          t < next
              ? "Wait for the next prompt."
              : pos
                  ? "Use your usual movement, in the same spot each time."
                  : "A helper can make a short sound away from the table. Do not touch the"
                      + " surface.";
      pct = n * 125;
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
      pct = (int) Math.max(0, (choice.until - t) / 8);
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
    surfaceButton.setVisibility(canChange ? View.VISIBLE : View.GONE);
    setupCount.setVisibility(canChange ? View.GONE : View.VISIBLE);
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
            : mic == null ? "On this device   ·   No audio saved" : feedback);

    set(
        micBtn,
        mic != null ? "Stop microphone" : model == null ? "Start setup" : "Resume listening");
    auxBtn.setVisibility(pending >= 0 ? View.VISIBLE : View.GONE);
    bar.setVisibility(learning || phase == REST && pending < 0 ? View.GONE : View.VISIBLE);
    int high =
        learning
            ? -4
            : pending >= 0
                ? pending + 10
                : phase == LISTEN && !quick && !speaking && hold <= t
                    ? choice.index(t, SPEED[speedIndex])
                    : -1;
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
    stopListening();
    notice = cause;
    show(0);
  }

  void listen() {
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
    if (mic == null || e.time < next || e.time < voiceGate || speaking || e.time < hold) return;
    if (phase == LEARN) {
      if (mic.worker != null && !mic.movingData()) motionMissing = true;
      examples.add(e);
      next = now() + 850;
      mic.ignoreBefore = next;
      feedback = "Example " + examples.size() + " / 8";
      if (examples.size() == 8) {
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
    if (v.accepted) accepted++;
    else rejected++;
    if (page == 1) {
      if (testing && e.time >= begin && e.time < end) recordEvent(e, v, now() - e.time);
    } else if (page == 0 && v.accepted) {
      outcome(choice.tap(e.time, now(), SPEED[speedIndex], quick));
    } else if (!v.accepted) choice.count = 0;
    render();
  }

  void outcome(int i) {
    if (i == -2) {
      feedback = "Preview expired or group ignored";
      return;
    }
    if (i < 0) return;
    confirmed++;
    spoken = words[i];
    speaking = true;
    notice = "Speaking on this phone";
    if (mic != null) mic.ignoreBefore = Long.MAX_VALUE;
    if (!voice
        || !speech.say(
            spoken,
            lang(),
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
    painted = -99;
    render();
  }

  @Override
  public boolean dispatchTouchEvent(MotionEvent e) {
    if (mic != null && !speaking && e.getActionMasked() == MotionEvent.ACTION_DOWN)
      mic.ignoreBefore = Math.max(mic.ignoreBefore, now() + 390);
    return super.dispatchTouchEvent(e);
  }

  final Runnable tick =
      new Runnable() {
        @Override
        public void run() {
          if (!resumed) return;
          if (mic != null) {
            if (wave != null) wave.push(mic.level);
            if (phase == BASE && mic.ready) {
              if (training) {
                phase = LEARN;
                feedback = "Wait between samples";
                next = 0;
              } else if (fused() && !mic.movingData())
                failure("Motion unavailable. Choose microphone only in Settings or retrain.");
              else listen();
            } else if (phase == LISTEN && fused() && !mic.movingData())
              failure("Motion signal lost. Check placement or select microphone only.");
          }
          if (page == 0) outcome(choice.update(now()));
          if (testing && now() >= end + 520) finishTrial();
          render();
          handler.postDelayed(this, 75);
        }
      };

  @Override
  protected void onResume() {
    super.onResume();
    resumed = true;
    handler.removeCallbacks(tick);
    handler.post(tick);
    if (permissionStart) {
      permissionStart = false;
      start();
    }
  }

  @Override
  protected void onPause() {
    resumed = false;
    handler.removeCallbacks(tick);
    boolean wasOn = mic != null;
    stopListening();
    if (wasOn) notice = "Listening paused for privacy. Check the surface before resuming.";
    if (page != 2) show(0);
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    stopListening();
    speech.close();
    super.onDestroy();
  }

  @Override
  public void onBackPressed() {
    if (page != 0) {
      speech.stop();
      show(0);
    } else super.onBackPressed();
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
    sensorPanel();
    LinearLayout report = panel(WHITE);
    text(report, "Labelled trials", 18, INK, true, 0);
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
                          rows.clear();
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
    positive.setEnabled(!testing);
    noiseLabel.setEnabled(!testing);
    negative.setEnabled(!testing);
    if (toggle != null) toggle.setEnabled(!testing);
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
    begin = now() + 1100;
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
            + ",1.2");
    saveRows();
    summary();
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
            "surface,mode,expected,accepted,latency_ms,audio_only_accepted,audio_only_latency_ms,event_count,stimulus,decision,peak_delta_ms2,threshold_ms2,calibration_hits,noise_max_ms2,tap_median_ms2,version\n");
    for (String row : rows)
      out.append(row).append(row.split(",", -1).length == 8 ? ",,,,,,,," : "").append("\n");
    return out.toString();
  }

  void export() {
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
    info(body, "TapVoice 1.2   ·   Listening pauses here.");
    LinearLayout general = panel(WHITE);
    text(general, "Communication", 18, INK, true, 0);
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
        quick ? "Mode   ·   Two or three taps" : "Mode   ·   One-tap scanning",
        () ->
            picker(
                "Table input",
                new String[] {"One-tap scanning", "Two or three taps"},
                quick ? 1 : 0,
                n -> {
                  quick = n == 1;
                  prefs.edit().putBoolean("quick", quick).apply();
                }));
    String[] speeds = {"1.6 seconds", "2.6 seconds", "4 seconds", "6 seconds"};
    if (!quick)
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
    else
      info(
          general,
          "Tap twice for the first phrase or three times for the second. Space taps 0.2–0.6 seconds"
              + " apart. Repeat the group after the preview. Other tiles remain available by"
              + " touch.");
    option(
        general,
        voice ? "Speech   ·   On" : "Speech   ·   Off",
        () -> {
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
        "Automatic mode requires motion only when at least four of five calibration taps produce"
            + " distinct vibrations. Audio-only mode may accept more distractions.");
    info(
        sensors,
        "Each surface saves features on this phone. Retrain whenever the phone moves. Trial"
            + " summaries and phrases stay in private app storage. Speech uses an installed Android"
            + " voice. No camera or internet permission.");
    option(
        sensors,
        "Forget " + surface + " profile",
        () -> {
          model = null;
          examples.clear();
          prefs.edit().remove(profileKey()).apply();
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
                      prefs.edit().putString(lang() + n, value).apply();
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
                      for (int i = 0; i < 6; i++) editor.remove(lang() + i);
                      editor.apply();
                      loadWords();
                      show(2);
                    })
                .show());
  }
}
