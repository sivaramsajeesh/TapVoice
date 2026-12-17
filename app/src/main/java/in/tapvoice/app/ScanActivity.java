package in.tapvoice.app;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.camera2.*;
import android.os.*;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Private, short-lived camera preview. Decode only while visible, never persist frames. */
public final class ScanActivity extends Activity implements TextureView.SurfaceTextureListener {
  private final Handler main = new Handler(Looper.getMainLooper());
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private CameraDevice device;
  private CameraCaptureSession session;
  private Surface surface;
  private TextureView preview;
  private TextView tips;
  private boolean opening, visible;
  private int generation, attempt;
  private int width = 640, height = 480;
  private Runnable frame;

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(MainActivity.INK);
    root.setPadding(dp(20), dp(60), dp(20), dp(50));
    TextView title = new TextView(this);
    boolean slides = getIntent().getBooleanExtra("slides", false);
    title.setText(slides ? "Scan slide viewer code" : "Scan caregiver code");
    title.setTextSize(25);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    title.setTextColor(Color.WHITE);
    root.addView(title);
    tips = new TextView(this);
    tips.setText(
        slides
            ? "Choose Pair phone on the computer and scan its QR code."
            : "Point at the QR code on the other phone. Frames stay in memory on this phone.");
    tips.setTextSize(16);
    tips.setTextColor(MainActivity.SOFT);
    tips.setPadding(0, dp(12), 0, dp(14));
    root.addView(tips);
    FrameLayout holder = new FrameLayout(this);
    root.addView(holder, new LinearLayout.LayoutParams(-1, 0, 1));
    preview = new TextureView(this);
    preview.setSurfaceTextureListener(this);
    holder.addView(preview, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    Button cancel = new Button(this);
    cancel.setText(slides ? "Cancel" : "Back to manual pairing");
    cancel.setAllCaps(false);
    cancel.setOnClickListener(v -> finish());
    root.addView(cancel, new LinearLayout.LayoutParams(-1, dp(56)));
    setContentView(root);
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
      requestPermissions(new String[] {Manifest.permission.CAMERA}, 9);
  }

  @Override
  public void onRequestPermissionsResult(int request, String[] names, int[] grants) {
    super.onRequestPermissionsResult(request, names, grants);
    if (grants.length == 0 || grants[0] != PackageManager.PERMISSION_GRANTED) {
      problem("Camera permission declined. Enter the code manually.");
      return;
    }
    open();
  }

  public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
    open();
  }

  public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}

  public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
    release();
    return true;
  }

  public void onSurfaceTextureUpdated(SurfaceTexture s) {}

  @Override
  protected void onResume() {
    super.onResume();
    visible = true;
    open();
  }

  @Override
  protected void onPause() {
    visible = false;
    release();
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    worker.shutdownNow();
    super.onDestroy();
  }

  void problem(String message) {
    release();
    tips.setText(
        getIntent().getBooleanExtra("slides", false)
            ? "Check camera access and reopen the slide scanner."
            : message);
  }

  void release() {
    generation++;
    opening = false;
    if (frame != null) main.removeCallbacks(frame);
    if (session != null) session.close();
    session = null;
    if (device != null) device.close();
    device = null;
    if (surface != null) surface.release();
    surface = null;
  }

  void open() {
    if (!visible
        || !preview.isAvailable()
        || opening
        || device != null
        || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
      return;
    opening = true;
    int g = ++generation;
    try {
      CameraManager manager = getSystemService(CameraManager.class);
      String chosen = null;
      for (String id : manager.getCameraIdList()) {
        CameraCharacteristics c = manager.getCameraCharacteristics(id);
        if (!Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK)
            .equals(c.get(CameraCharacteristics.LENS_FACING))) continue;
        android.hardware.camera2.params.StreamConfigurationMap map =
            c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map == null || map.getOutputSizes(SurfaceTexture.class) == null) continue;
        Size best = null;
        for (Size sz : map.getOutputSizes(SurfaceTexture.class))
          if (best == null || Math.abs(sz.getWidth() - 960) < Math.abs(best.getWidth() - 960))
            best = sz;
        if (best == null) continue;
        width = best.getWidth();
        height = best.getHeight();
        chosen = id;
        break;
      }
      if (chosen == null) {
        problem("No rear camera available. Pair manually instead.");
        return;
      }
      manager.openCamera(
          chosen,
          new CameraDevice.StateCallback() {
            public void onOpened(CameraDevice d) {
              if (g != generation || !visible) {
                d.close();
                return;
              }
              device = d;
              opening = false;
              try {
                SurfaceTexture st = preview.getSurfaceTexture();
                if (st == null) {
                  release();
                  return;
                }
                st.setDefaultBufferSize(width, height);
                surface = new Surface(st);
                CaptureRequest.Builder b = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                b.addTarget(surface);
                b.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                d.createCaptureSession(
                    Collections.singletonList(surface),
                    new CameraCaptureSession.StateCallback() {
                      public void onConfigured(CameraCaptureSession s) {
                        if (g != generation) {
                          s.close();
                          return;
                        }
                        session = s;
                        try {
                          s.setRepeatingRequest(b.build(), null, main);
                          begin(g);
                        } catch (Exception e) {
                          problem("Preview unavailable. Use manual pairing.");
                        }
                      }

                      public void onConfigureFailed(CameraCaptureSession s) {
                        if (g == generation) problem("Camera unavailable. Use manual pairing.");
                      }
                    },
                    main);
              } catch (Exception e) {
                problem("Could not start the camera. Pair manually.");
              }
            }

            public void onDisconnected(CameraDevice d) {
              d.close();
              if (g == generation) problem("Camera disconnected.");
            }

            public void onError(CameraDevice d, int error) {
              d.close();
              if (g == generation) problem("Camera unavailable. Use manual pairing.");
            }
          },
          main);
    } catch (Exception e) {
      problem("Camera unavailable. Use manual pairing.");
    }
  }

  void begin(int g) {
    frame =
        () -> {
          if (g != generation || !visible) return;
          boolean portrait = (preview.getHeight() > preview.getWidth()) ^ (attempt++ % 3 == 2);
          int longSide = Math.min(width, 960), shortSide = Math.max(1, longSide * height / width);
          int w = portrait ? shortSide : longSide, h = portrait ? longSide : shortSide;
          Bitmap b;
          try {
            b = preview.getBitmap(w, h);
          } catch (IllegalStateException e) {
            problem("Preview unavailable. Pair manually.");
            return;
          }
          if (b == null) {
            main.postDelayed(frame, 370);
            return;
          }
          worker.execute(
              () -> {
                int[] pixels = new int[w * h];
                b.getPixels(pixels, 0, w, 0, 0, w, h);
                b.recycle();
                Pairing result = Pairing.decode(pixels, w, h);
                main.post(
                    () -> {
                      if (g != generation || !visible) return;
                      if (result != null) {
                        setResult(RESULT_OK, new Intent().putExtra("pair", result.payload()));
                        release();
                        finish();
                      } else main.postDelayed(frame, 370);
                    });
              });
        };
    main.postDelayed(frame, 500);
  }
}
