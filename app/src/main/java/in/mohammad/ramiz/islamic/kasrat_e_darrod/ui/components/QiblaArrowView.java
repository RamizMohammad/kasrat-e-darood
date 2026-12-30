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

/**
 * A large arrow on a ring of beads. The mark at the top is where the phone points; the arrow
 * points to the Qibla, so the two meet when you face it (the ring then turns gold).
 */
public final class QiblaArrowView extends View {
    private static final int BEADS = 36;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path(), mark = new Path();
    private final int panel, bead, white, gold;
    private float angle;
    private boolean facing;

    public QiblaArrowView(@NonNull Context c) { this(c, null); }

    public QiblaArrowView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        panel = ContextCompat.getColor(c, R.color.d_tb_panel);
        bead = ContextCompat.getColor(c, R.color.d_qibla_dot);
        white = ContextCompat.getColor(c, R.color.d_on_teal);
        gold = ContextCompat.getColor(c, R.color.d_gold);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);        // the words above say it
    }

    /** Degrees clockwise from the top of the phone. */
    public void setAngle(float degrees, boolean facing) {
        angle = degrees;
        this.facing = facing;
        invalidate();
    }

    /** Shortest signed turn from {@code from} to {@code to}, in (−180, 180]. */
    public static float turn(float from, float to) {
        float d = (to - from) % 360f;
        if (d > 180f) d -= 360f;
        if (d <= -180f) d += 360f;
        return d;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        float r = Math.min(w, h) / 2f, cx = w / 2f, cy = h / 2f;
        arrow.rewind();
        arrow.moveTo(cx, cy - r * 0.67f);
        arrow.lineTo(cx + r * 0.25f, cy + r * 0.23f);
        arrow.lineTo(cx, cy + r * 0.08f);
        arrow.lineTo(cx - r * 0.25f, cy + r * 0.23f);
        arrow.close();
        mark.rewind();
        mark.moveTo(cx - r * 0.07f, cy - r * 0.99f);
        mark.lineTo(cx + r * 0.07f, cy - r * 0.99f);
        mark.lineTo(cx, cy - r * 0.87f);
        mark.close();
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        float r = Math.min(getWidth(), getHeight()) / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f;
        fill.setColor(panel);
        c.drawCircle(cx, cy, r, fill);
        for (int i = 1; i < BEADS; i++) {                       // the mark stands in for the first bead
            boolean big = i % 9 == 0;
            double a = Math.toRadians(i * 360.0 / BEADS);
            fill.setColor(facing ? gold : big ? white : bead);
            c.drawCircle(cx + (float) Math.sin(a) * r * 0.87f, cy - (float) Math.cos(a) * r * 0.87f,
                    r * (big ? 0.042f : 0.024f), fill);
        }
        fill.setColor(facing ? gold : white);
        c.drawPath(mark, fill);
        c.save();
        c.rotate(angle, cx, cy);
        fill.setColor(gold);
        c.drawPath(arrow, fill);
        c.restore();
    }
}
