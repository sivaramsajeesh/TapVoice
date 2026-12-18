package in.tapvoice.app;

import static org.junit.Assert.*;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(
    manifest = Config.NONE,
    sdk = {34, 35},
    qualifiers = "w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiTest {
  @Test
  public void calibrationToPhraseAndPause() {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    CoreTest data = new CoreTest();
    a.mic = new Capture(a, a, false);
    a.shortSetup = false;
    a.phase = MainActivity.LEARN;
    a.voice = false;
    for (Detector.Sample s : data.training()) {
      a.next = 0;
      a.sound(new Detector.Sample(a.now(), s.f, s.motion));
    }
    assertTrue(a.fused());
    assertEquals(MainActivity.LISTEN, a.phase);
    a.next = 0;
    Detector.Sample event = data.make(true, 9, .5);
    a.sound(new Detector.Sample(a.now(), event.f, .001));
    assertEquals(-1, a.choice.pending);
    a.sound(new Detector.Sample(a.now(), event.f, .5));
    assertEquals(0, a.choice.pending);
    a.choice.lock = 0;
    a.sound(new Detector.Sample(a.now(), event.f, .5));
    assertEquals(1, a.confirmed);
    assertEquals("Yes", a.spoken);
    Capture capture = a.mic;
    ctl.pause();
    assertFalse(capture.running);
    assertNull(a.mic);
    ctl.stop().destroy();
  }

  @Test
  public void launch() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    assertEquals("Yes", a.tiles[0].getText().toString());
    snap(a, "home");
    a.surfaceButton.performClick();
    android.app.AlertDialog dialog =
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(dialog.isShowing());
    dialog.dismiss();
    a.large = true;
    a.show(0);
    snap(a, "large");
    assertTrue(a.tiles[0].getTextSize() > 20);
    a.large = false;
    a.show(0);
    a.tiles[0].performClick();
    assertEquals(0, a.choice.pending);
    a.auxBtn.performClick();
    assertEquals(-1, a.choice.pending);
    a.voice = false;
    a.tiles[2].performClick();
    a.choice.lock = 0;
    a.tiles[2].performClick();
    assertEquals(1, a.confirmed);
    assertEquals("Please wait", a.spoken);
    a.show(1);
    snap(a, "lab");
    a.show(2);
    snap(a, "settings");
    a.language = 1;
    a.loadWords();
    a.show(0);
    assertEquals("हाँ", a.words[0]);
    a.hold = 0;
    a.phase = MainActivity.LISTEN;
    a.choice.clear(a.now());
    a.render();
    snap(a, "scan");
    ctl.pause();
    assertEquals(MainActivity.REST, a.phase);
    ctl.stop().destroy();
  }

  @Test
  public void trialUsesSameSoundTwice() {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    CoreTest data = new CoreTest();
    a.model = new Detector.Model(data.training());
    a.paired = true;
    a.show(1);
    a.target = false;
    a.testing = true;
    a.latency = -1;
    Detector.Sample air = data.make(true, 7, .001);
    a.recordEvent(air, a.model.predict(air, true), 123);
    a.finishTrial();
    assertTrue(
        a.rows
            .get(a.rows.size() - 1)
            .startsWith("Desk,paired,noise,0,,1,123,1,Other,No matching vibration,0.0010,"));
    a.rows.add("Desk,audio,tap,1,106,1,106,1");
    a.rows.add("Desk,audio,tap,1,106,1,106,1,Tap,Sound matched,0.1,0.1,3,0.1,0.1,1.2");
    for (String line : a.csv().split("\n")) assertEquals(19, line.split(",", -1).length);
    assertTrue(a.labStats.getText().toString().contains("Same trials without motion"));
    a.rows.clear();
    a.saveRows();
    ctl.pause().stop().destroy();
  }

  @Test
  public void permissionAndSettings() {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    a.micBtn.performClick();
    assertTrue(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().isShowing());
    org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().dismiss();
    a.nav.getChildAt(2).performClick();
    assertEquals(2, a.page);
    a.nav.getChildAt(0).performClick();
    assertEquals(0, a.page);
    assertNull(a.mic);
    ctl.pause().stop().destroy();
  }

  void snap(MainActivity a, String file) throws Exception {
    if (System.getProperty("tapvoice.screens") == null) return;
    View v = a.root;
    v.measure(
        View.MeasureSpec.makeMeasureSpec(390, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(844, View.MeasureSpec.EXACTLY));
    v.layout(0, 0, 390, 844);
    Bitmap bmp = Bitmap.createBitmap(390, 844, Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(bmp));
    try (FileOutputStream out =
        new FileOutputStream(new File(System.getProperty("tapvoice.screens"), file + ".png"))) {
      bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
    }
  }

  @Test
  public void profileAndLab() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    a.prefs
        .edit()
        .putString(a.profileKey(), new Detector.Model(new CoreTest().training()).encode())
        .apply();
    a.surface = "Tray";
    a.loadProfile();
    assertNull(a.model);
    a.surface = "Desk";
    a.loadProfile();
    assertTrue(a.fused());
    assertNull(a.mic);
    a.mic = new Capture(a, a, false);
    a.mic.latest = a.now();
    a.phase = MainActivity.LISTEN;
    a.show(1);
    snap(a, "active");
    a.trial(true);
    assertFalse(a.negative.isEnabled());
    a.finishTrial();
    assertTrue(a.csv().contains("No sound detected"));
    ctl.pause().stop().destroy();
  }

  @Test
  public void newModes() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    a.show(3);
    snap(a, "care");
    a.show(0);
    a.movement = 2;
    assertFalse(a.profileKey().equals(a.profileFor("Desk", 0)));
    a.mic = new Capture(a, a, false);
    a.phase = MainActivity.LEARN;
    CoreTest data = new CoreTest();
    java.util.List<Detector.Sample> samples = data.training();
    for (int i : new int[] {0, 1, 2, 5}) {
      a.next = 0;
      Detector.Sample s = samples.get(i);
      a.sound(new Detector.Sample(a.now(), s.f, s.motion));
    }
    assertEquals(MainActivity.LISTEN, a.phase);
    assertEquals(3, a.model.positives);
    a.setMode(2);
    a.voice = false;
    a.cueIndex = 3;
    a.cueDue = a.now() + 2500;
    a.next = 0;
    Detector.Sample e = data.make(true, 8, .5);
    a.sound(new Detector.Sample(a.now(), e.f, .5));
    assertEquals(3, a.choice.pending);
    assertEquals(0, a.confirmed);
    a.choice.lock = 0;
    a.sound(new Detector.Sample(a.now(), e.f, .5));
    assertEquals(1, a.confirmed);
    a.rhythm.begin(2, 3);
    for (int i = 0; i < 3; i++) {
      a.rhythm.add(100);
      a.rhythm.add(450);
      a.rhythm.add(1300);
      a.finishRhythm();
    }
    assertEquals(3, a.mode);
    assertEquals(2, Rhythm.match(new double[] {350, 850}, a.bank()));
    a.stopListening();
    a.show(0);
    a.care.event("ack", "On my way");
    assertTrue(a.care.status.contains("On my way"));
    ctl.pause().stop().destroy();
  }

  @Test
  public void controlAndComparison() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    a.model = new Detector.Model(new CoreTest().training());
    a.voice = false;
    a.mic = new Capture(a, a, false);
    a.listen();
    a.show(0);
    a.story = true;
    a.body.removeAllViews();
    a.storyView();
    a.next = 0;
    a.nextPage();
    assertEquals(1, a.storyIndex);
    assertEquals(0, a.confirmed);
    snap(a, "story");
    a.show(1);
    for (int i = 0; i < 5; i++) {
      a.rows.add("Desk,paired,tap,1,106,1,106,1,Tap,Sound matched,0.1,0.1,3,0.1,0.1,1.3,Wrist,3");
      a.rows.add("Desk,paired,noise,0,,0,,1,Clap,Rejected,0.1,0.1,3,0.1,0.1,1.3,Wrist,3");
    }
    assertTrue(a.comparison().contains("balance: Wrist"));
    a.show(0);
    ListeningService service = Robolectric.buildService(ListeningService.class).create().get();
    a.background = true;
    a.boundService = service;
    service.attach(a);
    Capture original = a.mic;
    ctl.pause();
    assertNull(a.mic);
    assertSame(original, service.session.mic);
    assertSame(service.session, original.sink);
    ctl.resume();
    assertSame(original, a.mic);
    assertSame(a, original.sink);
    a.endBackground();
    service.finishSession();
    ctl.pause();
    ctl.resume().pause();
    assertNull(a.mic);
    ctl.stop().destroy();
  }

  @Test
  public void directBoardAndGuidedRun() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    CoreTest data = new CoreTest();
    a.chooseBoard(1);
    a.setMode(4);
    a.voice = false;
    a.choosePin(1);
    assertEquals("I need water", a.words[1]);
    String pattern = a.rhythmKey(0);
    a.chooseBoard(2);
    assertNotEquals(pattern, a.rhythmKey(0));
    a.chooseBoard(1);
    assertEquals(1, a.pinned);
    a.language = 3;
    a.loadWords();
    assertEquals("இங்கே வாருங்கள்", a.words[0]);
    a.care.event("ack", "On my way");
    assertTrue(a.care.status.contains("வருகிறேன்"));
    a.language = 0;
    a.loadWords();
    a.model = new Detector.Model(data.training());
    a.mic = new Capture(a, a, false);
    a.listen();
    a.show(0);
    snap(a, "pinned");
    a.next = 0;
    Detector.Sample e = data.make(true, 8, .5);
    a.sound(new Detector.Sample(a.now(), e.f, .5));
    assertEquals(1, a.choice.pending);
    assertEquals(0, a.confirmed);
    a.choice.lock = 0;
    a.sound(new Detector.Sample(a.now(), e.f, .5));
    assertEquals("I need water", a.spoken);
    a.show(1);
    a.toggleRun();
    for (int j = 0; j < 10; j++) {
      assertTrue(a.testing);
      assertTrue(a.run.active);
      if (a.target) a.recordEvent(e, a.model.predict(e, true), 130);
      a.finishTrial();
      if (j < 9) a.guidedStep();
    }
    assertFalse(a.run.active);
    assertEquals(10, a.rows.size());
    assertTrue(a.runReport.getText().toString().contains("5 / 5 movements"));
    assertTrue(a.runReport.getText().toString().contains("0 / 5 distractions"));
    for (String row : a.csv().split("\n")) assertEquals(19, row.split(",", -1).length);
    a.toggleRun();
    a.toggleRun();
    assertEquals(10, a.rows.size());
    assertFalse(a.testing);
    ctl.pause().stop().destroy();
  }

  @Test
  public void previousProfileAndCareStates() {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    Detector.Model prior = new Detector.Model(new CoreTest().training());
    a.prefs.edit().putString(a.profileKey(), prior.encode()).apply();
    a.training = true;
    a.model = null;
    a.failure("Unclear examples.");
    assertNotNull(a.model);
    assertTrue(a.notice.contains("retained"));
    a.care.waiting = true;
    a.care.event("delivered", "Delivered");
    assertTrue(a.care.waiting);
    assertEquals("", a.care.announcement);
    a.care.event("cancelled", "Request withdrawn");
    assertFalse(a.care.waiting);
    assertEquals("Request withdrawn", a.care.announcement);
    a.care.waiting = true;
    a.care.event("lost", "Disconnected");
    assertTrue(a.care.status.contains("No acknowledgement"));
    assertFalse(a.care.waiting);
    ctl.pause().stop().destroy();
  }

  @Test
  public void boardsAndControl() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    a.prefs
        .edit()
        .putString("en0", "Hello")
        .putString("profile.Desk", "secret")
        .putString("trials", "private")
        .putString("rhythm.profile.Desk.en.0", "250")
        .apply();
    org.json.JSONObject obj = Backup.export(a.prefs);
    assertFalse(obj.toString().contains("secret"));
    assertFalse(obj.toString().contains("private"));
    assertEquals("Hello", Backup.validate(obj).get("en0"));
    for (String key :
        new String[] {"rhythm.profile.Desk.en.1", "lang", "trials", "mode", "pin.en"}) {
      org.json.JSONObject bad = Backup.export(a.prefs);
      bad.getJSONObject("settings").put(key, "1100");
      try {
        Backup.validate(bad);
        fail(key);
      } catch (java.io.IOException expected) {
      }
    }
    a.model = new Detector.Model(new CoreTest().training());
    a.voice = false;
    a.mic = new Capture(a, a, false);
    a.listen();
    a.show(0);
    a.control.open(null);
    assertTrue(a.control.active);
    snap(a, "control");
    a.control.command(2);
    assertTrue(a.control.timer.running);
    assertEquals(0, a.confirmed);
    a.show(0);
    assertFalse(a.control.active);
    assertFalse(a.control.timer.running);
    a.setMode(4);
    a.next = 0;
    Detector.Sample e = new CoreTest().make(true, 3, .5);
    assertFalse(a.fastSend());
    a.prefs.edit().putBoolean("fastSend", true).apply();
    a.sound(new Detector.Sample(a.now(), e.f, .5));
    assertTrue(a.choice.scheduled);
    a.sound(new Detector.Sample(a.now() + 800, e.f, .5));
    assertFalse(a.choice.scheduled);
    assertEquals(0, a.confirmed);
    ctl.pause().stop().destroy();
  }

  @Test
  public void receiverHandoff() {
    ListeningService service = Robolectric.buildService(ListeningService.class).create().get();
    service.receiver = true;
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    a.care.link = new CareLink(true, CareLink.token(), (t, m) -> {});
    a.care.link.ready = true;
    a.show(3);
    a.background = true;
    a.boundService = service;
    service.attach(a);
    ctl.pause().stop().destroy();
    assertNull(service.visible);
    assertNotNull(service.session.link);
    service.session.event("request", "Test only");
    org.robolectric.android.controller.ActivityController<MainActivity> fresh =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity b = fresh.get();
    b.boundService = service;
    service.attach(b);
    assertEquals("Test only", b.care.incoming);
    assertEquals(3, b.page);
    assertNull(b.mic);
    service.finishSession();
    assertNull(b.care.link);
    fresh.pause().stop().destroy();
  }

  @Test
  public void typedForegroundStop() {
    for (boolean receiver : new boolean[] {true, false}) {
      ListeningService service = Robolectric.buildService(ListeningService.class).create().get();
      Shadows.shadowOf(service.getApplication())
          .grantPermissions(
              android.Manifest.permission.RECORD_AUDIO,
              android.Manifest.permission.POST_NOTIFICATIONS);
      service.onStartCommand(
          new android.content.Intent(service, ListeningService.class)
              .putExtra("receiver", receiver),
          0,
          1);
      assertTrue(ListeningService.live);
      assertTrue(service.wake.isHeld());
      assertEquals(
          receiver
              ? android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
              : android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
          service.getForegroundServiceType());
      service.onStartCommand(new android.content.Intent().setAction("stop"), 0, 2);
      assertFalse(ListeningService.live);
      assertFalse(service.wake.isHeld());
    }
  }

  @Test
  public void waterRhythmTeachingAndReplay() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    CoreTest data = new CoreTest();
    a.model = new Detector.Model(data.training());
    a.voice = false;
    a.mic = new Capture(a, a, false);
    a.chooseBoard(1);
    a.setMode(4);
    a.listen();
    a.show(0);
    assertEquals("I need water", a.words[1]);
    a.teach();
    android.app.AlertDialog phrase =
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
    Shadows.shadowOf(phrase).clickOnItem(1);
    android.app.AlertDialog length =
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
    Shadows.shadowOf(length).clickOnItem(0);
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertEquals(2, a.rhythm.target);
    assertFalse(a.choosingRhythm);
    Detector.Sample tap = data.make(true, 3, .5);
    long t = a.now() + 1000;
    for (int k = 0; k < 3; k++) {
      a.sound(new Detector.Sample(t, tap.f, .5));
      assertEquals(1, a.rhythm.times.size());
      if (k == 0) {
        a.next = 0;
        a.render();
        assertTrue(a.subtitle.getText().toString().contains("1 of 2"));
        snap(a, "water-training");
      }
      a.sound(new Detector.Sample(t + 1400 + k * 100, tap.f, .5));
      if (k < 2) assertEquals(k + 1, a.rhythm.takes.size());
      t += 3500;
    }
    assertEquals(3, a.mode);
    assertEquals(-1, a.rhythm.learning);
    assertEquals(0, a.confirmed);
    assertEquals(1500, a.bank()[1][0], 0);
    a.sound(new Detector.Sample(t, tap.f, .5));
    assertFalse(a.rhythm.due(t + 1500));
    a.sound(new Detector.Sample(t + 1500, tap.f, .5));
    assertTrue(a.rhythm.due(t + 4500));
    a.finishRhythm();
    assertEquals(1, a.choice.pending);
    assertEquals(0, a.confirmed);
    a.choice.lock = 0;
    a.sound(new Detector.Sample(t + 5000, tap.f, .5));
    a.sound(new Detector.Sample(t + 6500, tap.f, .5));
    a.finishRhythm();
    assertEquals(1, a.confirmed);
    assertEquals("I need water", a.spoken);
    ctl.pause().stop().destroy();
  }

  @Test
  public void attributedCareResponsesAndSwitchScope() {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    for (int lang = 0; lang < 4; lang++) {
      a.language = lang;
      for (int i = 0; i < 4; i++) {
        a.care.event("ack", CareLink.REPLIES[i]);
        assertEquals(Care.SPOKEN_REPLIES[lang][i], a.care.announcement);
        assertNotEquals(Care.LOCAL_REPLIES[lang][i], a.care.announcement);
      }
    }
    a.language = 0;
    a.care.event("ack", "On my way");
    assertEquals("Your caregiver is on the way.", a.care.announcement);
    ListeningService service = Robolectric.buildService(ListeningService.class).create().get();
    ScreenSession session = new ScreenSession(service);
    session.away = true;
    session.event("ack", "On my way");
    assertEquals(a.care.announcement, session.announcement);
    a.model = new Detector.Model(new CoreTest().training());
    Shadows.shadowOf(a.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
    assertFalse(a.tapSwitch.eligible());
    a.prefs.edit().putBoolean("tapSwitch", true).apply();
    assertTrue(a.tapSwitch.eligible());
    assertNull(a.mic);
    a.show(2);
    assertFalse(a.tapSwitch.eligible());
    a.show(0);
    a.background = true;
    assertFalse(a.tapSwitch.eligible());
    a.background = false;
    a.mic = new Capture(a, a, false);
    a.listen();
    a.show(0);
    ctl.windowFocusChanged(true);
    a.tapSwitch.active = true;
    a.tapSwitch.sensors = a.getSystemService(android.hardware.SensorManager.class);
    for (int i = 0; i < 4; i++) {
      long t = a.now() - 1600 + 300 * i;
      a.tapSwitch.seq.hit(t);
      assertTrue(a.tapSwitch.hold(new Detector.Sample(t, new double[8], 1)));
    }
    assertEquals(0, a.confirmed);
    assertEquals(4, a.tapSwitch.held.size());
    a.tapSwitch.tick();
    assertNull(a.mic);
    assertEquals(0, a.confirmed);
    assertEquals(-1, a.choice.pending);
    a.tapSwitch.active = true;
    for (int i = 0; i < 4; i++) a.tapSwitch.seq.hit(a.now() - 1600 + 300 * i);
    a.tapSwitch.tick();
    assertNotNull(a.mic);
    assertTrue(a.startedByTaps);
    assertEquals(MainActivity.BASE, a.phase);
    a.stopListening();
    a.show(1);
    assertFalse(a.tapSwitch.active);
    assertTrue(a.tapSwitch.held.isEmpty());
    ctl.pause().stop().destroy();
  }

  @Test
  public void conversationNeedsFreshConfirmation() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    a.quick = true;
    a.voice = false;
    assertEquals("എനിക്ക് വെള്ളം വേണം", Drafts.known("I need water", 2));
    assertEquals("I need water", Drafts.known("എനിക്ക് വെള്ളം വേണം", 0));
    assertEquals("ദയവായി ലൈറ്റ് ഓഫ് ചെയ്യൂ", Drafts.known("Please turn off the light.", 2));
    Conversation c = a.chat;
    c.receive("Would you like tea or coffee?");
    c.open();
    snap(a, "conversation");
    assertTrue(c.active);
    assertEquals("tea, please", c.options.get(0));
    c.preview(0, false);
    c.confirm(a.now());
    assertEquals(0, a.confirmed);
    c.deadline = a.now();
    c.tick();
    assertEquals(-1, c.selected);
    assertEquals(0, a.confirmed);
    c.preview(1, false);
    c.receive("Would you like something else?");
    assertFalse(c.active);
    c.confirm(a.now() + 900);
    assertEquals(0, a.confirmed);
    c.open();
    c.preview(0, false);
    c.unlock = 0;
    c.confirm(a.now());
    assertEquals("Yes", a.spoken);
    assertEquals(1, a.confirmed);
    assertFalse(c.active);
    c.record(4);
    assertEquals(0, c.score(4));
    a.prefs.edit().putBoolean("learnChoices", true).apply();
    c.record(4);
    assertTrue(c.score(4) > 0);
    c.open();
    c.frequent();
    assertEquals(a.words[4], c.options.get(0));
    c.preview(0, false);
    c.disconnect();
    assertFalse(c.active);
    ctl.pause().stop().destroy();
  }

  @Test
  public void practiceNeverSurvivesNavigation() throws Exception {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    a.voice = false;
    Conversation c = a.chat;
    c.open();
    snap(a, "conversation-menu");
    c.practice = true;
    c.question = "Tea or coffee?";
    c.answer();
    c.preview(0, false);
    a.show(2);
    assertFalse(c.active);
    assertTrue(c.question.isEmpty());
    assertEquals(0, a.confirmed);
    a.show(0);
    c.open();
    c.compose(false);
    snap(a, "compose");
    ctl.pause().stop().destroy();
  }

  private MainActivity independent() {
    MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
    a.model = new Detector.Model(new CoreTest().training());
    a.mic = new Capture(a, a, false);
    a.setMode(5);
    a.listen();
    a.show(0);
    return a;
  }

  private void move(Talk t, String name) {
    int n = t.labels.indexOf(name);
    assertTrue(name + " missing from " + t.labels, n >= 0);
    t.index = n;
    t.quiet = false;
    t.tap(t.open);
  }

  @Test
  public void independentConversation() throws Exception {
    MainActivity a = independent();
    Talk t = a.talk;
    t.idle(a.rhythm, a.now());
    assertTrue(t.active);
    move(t, "Food and drinks");
    move(t, "Water");
    snap(a, "independent");
    move(t, "Add a detail");
    move(t, "Cold");
    assertEquals("Water Cold", Lex.exact(t.bits));
    move(t, "Undo last word");
    assertEquals("Water", Lex.exact(t.bits));
    move(t, "Add a detail");
    move(t, "Cold");
    move(t, "Please bring me cold water.");
    assertTrue(t.history.isEmpty());
    assertFalse(a.care.waiting);
    t.end = -1000;
    t.open = 0;
    t.tick();
    assertEquals("", t.pending);
    assertTrue(t.history.isEmpty());
    move(t, "Please bring me cold water.");
    t.quiet = false;
    t.tap(t.open - 1);
    assertTrue(t.history.isEmpty());
    t.tap(t.open);
    assertEquals("Please bring me cold water.", t.history.get(0));
    assertTrue(t.labels.contains("Thank you"));
    move(t, "New topic");
    move(t, "Spell something");
    move(t, "U V W X Y Z");
    move(t, "W");
    move(t, "A B C D E");
    move(t, "A");
    assertTrue(t.labels.contains("Water"));
    move(t, "Water");
    move(t, "Use spelling");
    assertEquals("WATER", t.bits.get(0));
    move(t, "Finish");
    assertFalse(t.active);
    assertTrue(t.history.isEmpty());
  }

  @Test
  public void independentShortcutsAndBackups() throws Exception {
    MainActivity a = independent();
    a.discardTalk();
    a.prefs
        .edit()
        .putString(a.rhythmKey(20), "360")
        .putString(a.rhythmKey(7), "310,300")
        .putString("concept.0.2", "Amma")
        .apply();
    a.show(0);
    Talk t = a.talk;
    t.idle(a.rhythm, 1000);
    assertFalse(t.active);
    t.idle(a.rhythm, 1360);
    t.group(a.rhythm);
    assertEquals(20, t.base);
    t.leave(false);
    t.open = 0;
    t.idle(a.rhythm, 1000);
    t.idle(a.rhythm, 1310);
    t.idle(a.rhythm, 1610);
    t.group(a.rhythm);
    assertEquals(1, t.topic);
    org.json.JSONObject data = Backup.export(a.prefs);
    assertEquals(2, data.getInt("tapvoice"));
    assertEquals("Amma", Backup.validate(data).get("concept.0.2"));
    assertEquals("360", Backup.validate(data).get(a.rhythmKey(20)));
    data.getJSONObject("settings").put(a.rhythmKey(21), "350");
    try {
      Backup.validate(data);
      fail();
    } catch (java.io.IOException expected) {
    }
    assertEquals(
        3,
        Backup.validate(
                new org.json.JSONObject()
                    .put("tapvoice", 1)
                    .put("settings", new org.json.JSONObject().put("mode", 3)))
            .get("mode"));
  }

  @Test
  public void handoffRetainsThoughtAndRevokesPreview() {
    MainActivity a = independent();
    Talk t = a.talk;
    t.start(20);
    move(t, "Add a detail");
    move(t, "Cold");
    move(t, t.labels.get(0));
    assertFalse(t.pending.isEmpty());
    ListeningService service = Robolectric.buildService(ListeningService.class).create().get();
    ScreenSession session = new ScreenSession(service);
    session.take(a);
    assertNull(a.talk);
    assertSame(t, session.talk);
    assertNull(t.ui);
    assertEquals("", t.pending);
    assertTrue(t.history.isEmpty());
    MainActivity b = Robolectric.buildActivity(MainActivity.class).setup().get();
    b.setMode(5);
    session.restore(b);
    assertSame(t, b.talk);
    assertEquals("Water Cold", Lex.exact(t.bits));
    assertTrue(t.history.isEmpty());
  }

  @Test
  public void independentTimeoutAndResume() {
    MainActivity a = independent();
    Talk t = a.talk;
    t.start(30);
    t.thinking = true;
    t.limit = -1;
    t.tick();
    assertFalse(t.thinking);
    assertTrue(t.labels.contains("Please adjust my pillow."));
    for (int k = 0; k < 2; k++) {
      t.index = t.labels.size() - 1;
      t.end = -1000;
      t.open = 0;
      t.tick();
    }
    assertFalse(t.active);
    assertTrue(t.expires > t.now());
    t.start(-1);
    assertEquals("Pillow", t.bits.get(0));
    t.leave(true);
    t.expires = -1;
    t.tick();
    assertTrue(t.bits.isEmpty());
  }

  @Test
  public void deliveredIsNotCaregiverAcknowledgement() {
    MainActivity a = independent();
    Talk t = a.talk;
    t.start(20);
    t.waitingReply = true;
    a.care.waiting = true;
    a.care.event("delivered", "Delivered");
    assertTrue(t.waitingReply);
    assertFalse(t.follow);
    a.care.event("custom", "At noon");
    assertFalse(t.waitingReply);
    assertTrue(t.follow);
    assertEquals("Your caregiver says At noon", t.last);
    assertTrue(t.labels.contains("Thank you"));
    assertFalse(t.event("custom", "stale"));
    assertEquals("Your caregiver says At noon", t.last);
  }

  @Test
  public void independentTrainingRejectsConflicts() {
    MainActivity a = independent();
    a.prefs.edit().putString(a.rhythmKey(20), "350").apply();
    a.rhythm.begin(7, 2);
    for (int i = 0; i < 3; i++) {
      a.rhythm.add(500);
      a.rhythm.add(860);
      a.finishRhythm();
    }
    assertFalse(a.prefs.contains(a.rhythmKey(7)));
    assertTrue(a.feedback.contains("Water"));
    a.prefs.edit().putBoolean("tapSwitch", true).apply();
    a.rhythm.begin(7, 4);
    for (int i = 0; i < 3; i++) {
      for (int j = 1; j < 5; j++) a.rhythm.add(j * 300);
      a.finishRhythm();
    }
    assertFalse(a.prefs.contains(a.rhythmKey(7)));
    assertTrue(a.feedback.contains("rapid"));
  }

  static final class VoiceProbe extends Speech {
    java.util.List<String> lines = new java.util.ArrayList<>();
    Runnable completion;
    String language;

    VoiceProbe(MainActivity a) {
      super(a, () -> {});
      ready = true;
    }

    @Override
    boolean say(String text, String code, Runnable done, Runnable fail) {
      lines.add(text);
      language = code;
      completion = done;
      return true;
    }

    void finish() {
      Runnable callback = completion;
      completion = null;
      callback.run();
    }
  }

  VoiceProbe probe(MainActivity a) {
    a.speech.close();
    VoiceProbe voice = new VoiceProbe(a);
    a.speech = voice;
    return voice;
  }

  @Test
  public void questionBeforeChoicesThenTapOnlyConfirmation() {
    MainActivity a = independent();
    VoiceProbe voice = probe(a);
    a.care.event("question", "Would you like tea or coffee?");
    Talk t = a.talk;
    assertTrue(t.active);
    assertEquals("Your caregiver asks. Would you like tea or coffee?", voice.lines.get(0));
    t.tap(a.now());
    assertTrue(t.pending.isEmpty());
    voice.finish();
    assertEquals("tea, please", voice.lines.get(1));
    voice.finish();
    t.tap(t.open);
    assertEquals("tea, please", t.pending);
    assertTrue(t.history.isEmpty());
    voice.finish();
    t.tap(t.open);
    assertEquals("tea, please", t.history.get(0));
    assertTrue(a.chat.question.isEmpty());
  }

  @Test
  public void replaceQuestionAndRespectPrivacy() {
    MainActivity a = independent();
    VoiceProbe voice = probe(a);
    a.prefs.edit().putBoolean("autoReadQuestion", false).apply();
    a.chat.receive("Would you like tea?");
    assertTrue(voice.lines.isEmpty());
    a.prefs.edit().putBoolean("autoReadQuestion", true).apply();
    a.cueBusy = true;
    a.chat.pump();
    assertTrue(voice.lines.isEmpty());
    a.cueBusy = false;
    a.chat.pump();
    voice.finish();
    voice.finish();
    Talk old = a.talk;
    old.tap(old.open);
    Runnable stale = voice.completion;
    a.chat.receive("Do you need a pillow?");
    stale.run();
    assertFalse(old.active);
    assertTrue(old.pending.isEmpty());
    assertTrue(a.talk.title.contains("pillow"));
    assertTrue(a.talk.history.isEmpty());
    voice.finish();
    voice.finish();
    move(a.talk, "Hear the question again");
    assertTrue(voice.lines.get(voice.lines.size() - 1).contains("pillow"));
    a.chat.disconnect();
    assertFalse(a.talking());
  }

  @Test
  public void lockedQuestionsAndHandoff() {
    MainActivity a = independent();
    a.setMode(2);
    a.show(0);
    ListeningService service = Robolectric.buildService(ListeningService.class).create().get();
    ScreenSession bg = new ScreenSession(service);
    bg.take(a);
    bg.speech.close();
    VoiceProbe voice = new VoiceProbe(a);
    bg.speech = voice;
    bg.event("question", "Would you like tea or coffee?");
    bg.run();
    assertTrue(bg.talk.active);
    assertTrue(voice.lines.get(0).contains("tea or coffee"));
    VoiceProbe front = probe(a);
    bg.restore(a);
    a.talk.tick();
    assertTrue(front.lines.get(0).contains("tea or coffee"));
    front.finish();
    front.finish();
    assertFalse(a.chat.unread);
    assertEquals("tea, please", a.talk.labels.get(0));
    a.talk.tap(a.talk.open);
    assertEquals("tea, please", a.talk.pending);
  }

  @Test
  public void questionWhileMicOffWaitsForListening() {
    MainActivity a = independent();
    VoiceProbe voice = probe(a);
    a.stopListening();
    a.show(0);
    a.chat.receive("Are you ready?");
    assertTrue(voice.lines.isEmpty());
    a.mic = new Capture(a, a, false);
    a.listen();
    a.show(0);
    a.chat.pump();
    assertEquals("Your caregiver asks. Are you ready?", voice.lines.get(0));
  }

  private MainActivity scanningPhone(int mode) {
    org.robolectric.android.controller.ActivityController<MainActivity> ctl =
        Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    ctl.windowFocusChanged(true);
    Shadows.shadowOf(a.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
    a.prefs.edit().putBoolean("tapSwitch", true).apply();
    a.model = new Detector.Model(new CoreTest().training());
    a.setMode(mode);
    a.mic = new Capture(a, a, false);
    a.listen();
    a.show(0);
    a.next = 0;
    a.mic.ignoreBefore = 0;
    return a;
  }

  private void burst(MainActivity a, int count, long first, int spacing) {
    Detector.Sample sample = new CoreTest().make(true, 8, .5);
    for (int n = 0; n < count; n++) a.sound(new Detector.Sample(first + n * spacing, sample.f, .5));
  }

  @Test
  public void scanReadsExactlyTheVisiblePhrase() {
    MainActivity a = scanningPhone(0);
    VoiceProbe v = probe(a);
    a.cueDue = -999;
    a.accessTick();
    assertTrue(a.cueBusy);
    assertTrue(a.tiles[0].isSelected());
    assertEquals("Yes", v.lines.get(0));
    a.accessTick();
    assertEquals(1, v.lines.size());
    v.finish();
    assertEquals(MainActivity.SPEED[a.speedIndex], a.cueDue - a.cueOpen);
    a.cueDue = -999;
    a.accessTick();
    assertEquals("No", v.lines.get(1));
    assertTrue(a.tiles[1].isSelected());
    assertFalse(a.tiles[0].isSelected());
    v.finish();
    a.prefs.edit().putBoolean("readScan", false).apply();
    a.cueDue = -999;
    a.accessTick();
    assertEquals(2, v.lines.size());
  }

  @Test
  public void fourthBeatWinsBeforePreviewEvenWithNoMotionCallback() {
    MainActivity a = scanningPhone(0);
    VoiceProbe v = probe(a);
    a.cueIndex = 0;
    a.cueOpen = 0;
    a.cueDue = a.now() + 3000;
    burst(a, 4, a.now(), 240);
    assertEquals(-1, a.choice.pending);
    assertEquals(4, a.tapSwitch.seq.count);
    assertTrue(v.lines.isEmpty());
    a.tapSwitch.tick();
    assertNull(a.mic);
    assertEquals(0, a.confirmed);
    assertTrue(v.lines.isEmpty());
  }

  @Test
  public void incompleteBurstIsIgnoredAndSingleUsesOriginalOption() {
    MainActivity a = scanningPhone(2);
    VoiceProbe voice = probe(a);
    org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
    a.cueIndex = 1;
    a.cueOpen = 0;
    a.cueDue = a.now() + 2000;
    burst(a, 3, a.now() - 1200, 260);
    a.tapSwitch.tick();
    assertEquals(-1, a.choice.pending);
    assertTrue(voice.lines.isEmpty());
    a.cueDue = a.now() - 350;
    burst(a, 1, a.now() - 600, 260);
    assertTrue(voice.lines.isEmpty());
    a.tapSwitch.tick();
    assertEquals(1, a.choice.pending);
    assertTrue(voice.lines.get(0).contains("No"));
    voice.finish();
    burst(a, 4, a.cueOpen + 5, 270);
    a.tapSwitch.tick();
    assertNull(a.mic);
    assertEquals(0, a.confirmed);
  }

  @Test
  public void fourTapsCannotSelectAnIncomingAnswer() {
    MainActivity a = scanningPhone(5);
    VoiceProbe voice = probe(a);
    a.chat.receive("Are you ready?");
    voice.finish();
    voice.finish();
    Talk t = a.talk;
    assertTrue(t.active);
    assertTrue(a.tapSwitch.eligible());
    int before = voice.lines.size();
    burst(a, 4, t.open + 5, 260);
    assertTrue(t.pending.isEmpty());
    a.tapSwitch.tick();
    assertNull(a.mic);
    assertTrue(t.history.isEmpty());
    assertEquals(before, voice.lines.size());
    assertFalse(a.care.waiting);
  }

  @Test
  public void breakShortcutBuildsDraftBeforePreview() {
    MainActivity a = independent();
    Talk t = a.talk;
    t.start(3);
    assertEquals("", t.pending);
    move(t, "Add a detail");
    assertFalse(t.labels.contains("Cold"));
    move(t, "Short");
    move(t, "I need a short break.");
    assertEquals("I need a short break.", t.pending);
    assertFalse(a.care.waiting);
    assertTrue(t.history.isEmpty());
  }

  @Test
  public void reassignLearnedPairToWater() {
    MainActivity a = independent();
    a.prefs.edit().putString(a.rhythmKey(3), "340").apply();
    assertTrue(a.reassignShortcut(3, 20));
    assertFalse(a.prefs.contains(a.rhythmKey(3)));
    assertEquals("340", a.prefs.getString(a.rhythmKey(20), ""));
    assertFalse(a.reassignShortcut(3, 20));
    Talk t = a.session();
    t.idle(a.rhythm, 1000);
    t.idle(a.rhythm, 1340);
    t.group(a.rhythm);
    assertEquals(20, t.base);
    move(t, "Add a detail");
    move(t, "Cold");
    assertTrue(t.labels.contains("Please bring me cold water."));
    assertEquals("", t.pending);
    assertFalse(a.care.waiting);
  }

  @Test
  public void withdrawnMessageDoesNotOpenTopicsOrFollowUp() {
    MainActivity a = independent();
    VoiceProbe v = probe(a);
    Talk t = a.talk;
    t.start(20);
    Runnable stale = v.completion;
    t.waitingReply = a.care.waiting = a.care.withdrawing = true;
    t.withdraw();
    assertTrue(t.labels.isEmpty());
    assertTrue(t.event("delivered", ""));
    assertTrue(t.labels.isEmpty());
    t.event("cancelled", "");
    stale.run();
    assertEquals("Message withdrawn", v.lines.get(v.lines.size() - 1));
    v.finish();
    assertFalse(t.active);
    assertFalse(t.follow);
    assertFalse(t.event("ack", CareLink.REPLIES[0]));
    assertFalse(v.lines.contains("Thank you"));
  }

  @Test
  public void lossIsNotAReply() {
    MainActivity a = independent();
    Talk t = a.talk;
    t.start(20);
    t.waitingReply = true;
    assertTrue(t.event("lost", ""));
    assertFalse(t.active);
    assertFalse(t.needsFollow);
  }
}
