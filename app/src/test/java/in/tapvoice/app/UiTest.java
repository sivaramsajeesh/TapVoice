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
    for (String line : a.csv().split("\n")) assertEquals(16, line.split(",", -1).length);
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
}
