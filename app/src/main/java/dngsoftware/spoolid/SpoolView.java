package dngsoftware.spoolid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

/** A spool seen from the side: two flanges with the filament wound between them. */
public class SpoolView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int color = Color.GRAY;
    private int grams = 1000;

    public SpoolView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setFilament(int color, int grams) {
        this.color = color;
        this.grams = grams;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float height = Math.min(getHeight(), getWidth() * 0.9f);
        float width = height * 0.8f;
        float left = (getWidth() - width) / 2f, top = (getHeight() - height) / 2f;
        float centre = getHeight() / 2f;
        float flange = height * 0.075f;
        float hub = height * 0.42f;
        // Wound area grows with the square of the radius, so half a kilo is more than half as thick.
        float full = height * 0.88f;
        double share = Math.min(1f, grams / 1000f);
        float wound = (float) Math.sqrt(hub * hub + share * (full * full - hub * hub));

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ContextCompat.getColor(getContext(), R.color.spool_flange_edge));
        canvas.drawRect(left + flange, centre - hub / 2, left + width - flange, centre + hub / 2, paint);

        int lines = 26;
        float x0 = left + flange + height * 0.008f, x1 = left + width - flange - height * 0.008f;
        float step = (x1 - x0) / lines;
        boolean dark = ColorUtils.calculateLuminance(color) < 0.06;
        int groove = ColorUtils.blendARGB(color, dark ? Color.WHITE : Color.BLACK, 0.17f);
        for (int i = 0; i < lines; i++) {
            float x = x0 + i * step;
            rect.set(x, centre - wound / 2, x + step, centre + wound / 2);
            paint.setColor(groove);
            canvas.drawRoundRect(rect, step / 2, step / 2, paint);
            rect.right -= step * 0.24f;
            paint.setColor(color);
            canvas.drawRoundRect(rect, step / 2, step / 2, paint);
        }

        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? left : left + width - flange;
            rect.set(x, top, x + flange, top + height);
            paint.setColor(ContextCompat.getColor(getContext(), R.color.spool_flange));
            canvas.drawRoundRect(rect, flange * 0.3f, flange * 0.3f, paint);
        }
    }
}
