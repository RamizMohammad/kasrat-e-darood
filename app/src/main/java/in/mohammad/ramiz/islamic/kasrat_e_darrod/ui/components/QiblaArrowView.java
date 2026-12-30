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
 * points to the Kaaba on the ring, so the two meet when you face it (the ring then turns gold).
 */
public final class QiblaArrowView extends View {
    private static final int BEADS = 36;
    /** Where the Kaaba sits, and the size of its disc, as parts of the radius. */
    private static final float AT = 0.81f, DISC = 0.18f;
    private static final int CLOTH_LEFT = 0xFF111111, CLOTH_RIGHT = 0xFF2B2B2B, ROOF = 0xFF4A4A4A;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path(), mark = new Path(), side = new Path();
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
        arrow.moveTo(cx, cy - r * 0.57f);
        arrow.lineTo(cx + r * 0.23f, cy + r * 0.25f);
        arrow.lineTo(cx, cy + r * 0.11f);
        arrow.lineTo(cx - r * 0.23f, cy + r * 0.25f);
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
        if (!facing) {                                          // else the Kaaba stands there
            fill.setColor(white);
            c.drawPath(mark, fill);
        }
        c.save();
        c.rotate(angle, cx, cy);
        fill.setColor(gold);
        c.drawPath(arrow, fill);
        c.restore();
        double a = Math.toRadians(angle);
        kaaba(c, cx + (float) Math.sin(a) * r * AT, cy - (float) Math.cos(a) * r * AT, r * DISC);
    }

    /** On a light disc at (x, y); always upright, wherever it is on the ring. */
    private void kaaba(@NonNull Canvas c, float x, float y, float disc) {
        fill.setColor(facing ? gold : white);
        c.drawCircle(x, y, disc, fill);
        float w = disc * 0.56f, slope = disc * 0.26f, h = disc * 0.72f, top = y - disc * 0.40f;
        // The roof, then the two walls; each wall from its top edge down.
        side.rewind();
        side.moveTo(x, top - slope);
        side.lineTo(x + w, top);
        side.lineTo(x, top + slope);
        side.lineTo(x - w, top);
        side.close();
        fill.setColor(ROOF);
        c.drawPath(side, fill);
        wall(c, x, top, -w, slope, 0f, h, CLOTH_LEFT);
        wall(c, x, top, w, slope, 0f, h, CLOTH_RIGHT);
        // The gold band around it.
        int band = facing ? white : gold;
        wall(c, x, top, -w, slope, h * 0.20f, h * 0.38f, band);
        wall(c, x, top, w, slope, h * 0.20f, h * 0.38f, band);
    }

    /** From the middle edge out by {@code w}, between two heights below the roof. */
    private void wall(@NonNull Canvas c, float x, float top, float w, float slope, float from, float to, int colour) {
        side.rewind();
        side.moveTo(x, top + slope + from);
        side.lineTo(x + w, top + from);
        side.lineTo(x + w, top + to);
        side.lineTo(x, top + slope + to);
        side.close();
        fill.setColor(colour);
        c.drawPath(side, fill);
    }
}
