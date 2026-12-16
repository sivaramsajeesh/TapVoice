package in.tapvoice.app;

import android.content.Context;
import android.graphics.*;
import android.widget.Button;

final class MicControl extends Button {
  final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
  final int size;
  final float density;

  MicControl(Context c, int diameter) {
    super(c);
    density = getResources().getDisplayMetrics().density;
    size = Math.round(diameter * density);
    setBackground(null);
    setStateListAnimator(null);
    setAllCaps(false);
    setTextColor(MainActivity.INK);
    setTextSize(15);
    setTypeface(Typeface.DEFAULT_BOLD);
    setPadding(
        (int) (14 * density),
        size + (int) (7 * density),
        (int) (14 * density),
        (int) (2 * density));
    setMinWidth(size);
    setMinimumWidth(size);
    ink.setStrokeCap(Paint.Cap.ROUND);
  }

  @Override
  protected void onDraw(Canvas c) {
    c.save();
    c.translate(getWidth() / 2f, size / 2f);
    c.scale(size / 72f, size / 72f);
    ink.setColor(isPressed() ? MainActivity.RUST : MainActivity.ORANGE);
    ink.setStyle(Paint.Style.STROKE);
    ink.setStrokeWidth(1);
    c.drawCircle(0, 0, 35, ink);
    ink.setStyle(Paint.Style.FILL);
    c.drawCircle(0, 0, 31, ink);
    ink.setColor(Color.WHITE);
    if (getText().toString().startsWith("Stop")) c.drawRoundRect(-9, -9, 9, 9, 2, 2, ink);
    else {
      ink.setStyle(Paint.Style.STROKE);
      ink.setStrokeWidth(2.45f);
      c.drawRoundRect(-5, -12, 5, 4, 5, 5, ink);
      c.drawArc(-10, -10, 10, 10, 0, 180, false, ink);
      c.drawLine(0, 10, 0, 14, ink);
    }
    c.restore();
    super.onDraw(c);
  }
}
