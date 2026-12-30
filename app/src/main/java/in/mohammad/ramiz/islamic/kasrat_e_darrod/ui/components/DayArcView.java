package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/** The day as an arc with the five prayers on it, and the sun where the day is now. The words beside it say the same. */
public final class DayArcView extends View {
    /** Where the prayers sit along the arc, 0–1. */
    private static final float[] SPOT = {0.05f, 0.275f, 0.5f, 0.725f, 0.95f};
    private static final int STEPS = 48;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int gold, ahead, dotAhead, ground, white;
    private final float dp;
    private float now;
    private int next = -1;

    public DayArcView(@NonNull Context c) { this(c, null); }

    public DayArcView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        dp = getResources().getDisplayMetrics().density;
        gold = ContextCompat.getColor(c, R.color.d_gold);
        ahead = ContextCompat.getColor(c, R.color.d_saved_bead_off);
        dotAhead = ContextCompat.getColor(c, R.color.d_qibla_dot);
        ground = ContextCompat.getColor(c, R.color.d_teal);
        white = ContextCompat.getColor(c, R.color.d_on_teal);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(3 * dp);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** {@code passed}: how many prayers have begun today; {@code part}: 0–1 of the way from the last to the next. */
    public void setDay(int passed, float part) {
        float from = passed == 0 ? 0f : SPOT[passed - 1], to = passed == 5 ? 1f : SPOT[passed];
        now = from + (to - from) * Math.max(0f, Math.min(1f, part));
        next = passed;
        invalidate();
    }

    private float x(float t) {
        float side = 12 * dp, x = side + t * (getWidth() - 2 * side);
        return getLayoutDirection() == LAYOUT_DIRECTION_RTL ? getWidth() - x : x;
    }

    private float y(float t) {
        float low = getHeight() - 4 * dp, high = 14 * dp;
        return low - 4 * t * (1 - t) * (low - high);
    }

    private void stroke(@NonNull Canvas c, float from, float to, int color) {
        if (to <= from) return;
        path.rewind();
        path.moveTo(x(from), y(from));
        for (int i = 1; i <= STEPS; i++) {
            float t = from + (to - from) * i / STEPS;
            path.lineTo(x(t), y(t));
        }
        line.setColor(color);
        c.drawPath(path, line);
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        stroke(c, 0f, 1f, ahead);
        stroke(c, 0f, now, gold);
        for (int i = 0; i < SPOT.length; i++) {
            float x = x(SPOT[i]), y = y(SPOT[i]);
            if (i == next) {
                dot.setColor(white);
                c.drawCircle(x, y, 7.5f * dp, dot);
                dot.setColor(ground);
                c.drawCircle(x, y, 4.5f * dp, dot);
            } else {
                dot.setColor(i < next ? gold : dotAhead);
                c.drawCircle(x, y, 5 * dp, dot);
            }
        }
        dot.setColor(gold);
        c.drawCircle(x(now), y(now), 11 * dp, dot);
    }
}
