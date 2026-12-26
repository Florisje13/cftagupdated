package dngsoftware.spoolid;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.NonNull;

/** Brightness and saturation in a square, hue in a bar below it. */
public class ColorField extends View {

    interface Listener { void onColor(int color); }

    private static final int[] HUES = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF square = new RectF(), bar = new RectF();
    private final float[] hsv = {30f, 1f, 1f};
    private final float unit;
    private boolean onBar;
    private Listener listener;

    public ColorField(Context context, AttributeSet attrs) {
        super(context, attrs);
        unit = getResources().getDisplayMetrics().density;
    }

    void setListener(Listener listener) { this.listener = listener; }

    void setColor(int color) {
        float hue = hsv[0];
        Color.colorToHSV(color, hsv);
        if (hsv[1] == 0 || hsv[2] == 0) hsv[0] = hue; // greys have no hue of their own
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        square.set(0, 0, w, h - 44 * unit);
        bar.set(0, h - 28 * unit, w, h);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float r = 12 * unit;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        int pure = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
        paint.setShader(new LinearGradient(square.left, 0, square.right, 0, Color.WHITE, pure, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(square, r, r, paint);
        paint.setShader(new LinearGradient(0, square.top, 0, square.bottom, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(square, r, r, paint);
        paint.setShader(new LinearGradient(bar.left, 0, bar.right, 0, HUES, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bar, bar.height() / 2, bar.height() / 2, paint);
        paint.setShader(null);
        float knob = 11 * unit;
        knob(canvas, clamp(square.left + hsv[1] * square.width(), knob, getWidth() - knob),
                clamp(square.top + (1 - hsv[2]) * square.height(), knob, square.bottom - knob), Color.HSVToColor(hsv), knob);
        knob(canvas, clamp(hsv[0] / 360f * bar.width(), knob, getWidth() - knob), bar.centerY(), pure, knob);
    }

    private void knob(Canvas canvas, float x, float y, int color, float r) {
        paint.setColor(0x55000000);
        canvas.drawCircle(x, y, r + unit, paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, r, paint);
        paint.setColor(color);
        canvas.drawCircle(x, y, r - 3 * unit, paint);
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            onBar = e.getY() > (square.bottom + bar.top) / 2;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_MOVE) return true;
        if (onBar) {
            hsv[0] = clamp(e.getX() / bar.width(), 0, 1) * 359.9f;
        } else {
            hsv[1] = clamp(e.getX() / square.width(), 0, 1);
            hsv[2] = 1 - clamp(e.getY() / square.height(), 0, 1);
        }
        invalidate();
        if (listener != null) listener.onColor(Color.HSVToColor(hsv));
        return true;
    }
}
