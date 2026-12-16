package in.tapvoice.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** A static ribbon when idle. Its scale and phase follow the microphone envelope when running. */
final class Wave extends View {
  final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path path = new Path();
  float level, phase;
  boolean live;

  Wave(Context c) {
    super(c);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    ink.setStyle(Paint.Style.STROKE);
    ink.setStrokeWidth(.85f * getResources().getDisplayMetrics().density);
  }

  void push(float f) {
    live = true;
    level = Math.max(f, level * .82f);
    phase += .04f + .21f * f;
    invalidate();
  }

  @Override
  protected void onDraw(Canvas c) {
    double a = live ? .17 + .76 * level : .85;
    for (int j = 0; j < 29; j++) {
      double u = j / 28.0;
      path.rewind();
      for (int i = 0; i <= 148; i++) {
        double p = i / 148.0, q = p + .105 * (u - .5);
        double v =
            Math.sin(5.8 * Math.PI * q - 1.8 + phase + .6 * u)
                * (.12
                    + .86 * Math.exp(-39 * (q - .46) * (q - .46))
                    + .29 * Math.exp(-85 * (q - .79) * (q - .79)));
        float y =
            (float)
                (getHeight()
                    * (.5
                        + a
                            * .44
                            * (v * (1 - .45 * u)
                                + .32 * Math.sin(12 * p + 4 * u + phase) * Math.sin(Math.PI * p))));
        if (i == 0) path.moveTo(0, y);
        else path.lineTo((float) p * getWidth(), y);
      }
      ink.setARGB((int) (220 - 98 * u), 244, (int) (61 + 66 * u), 25);
      c.drawPath(path, ink);
    }
  }
}
