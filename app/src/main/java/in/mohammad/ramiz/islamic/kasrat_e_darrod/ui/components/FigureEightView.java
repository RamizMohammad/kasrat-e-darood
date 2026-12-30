package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;

/**
 * Shows how to set the compass right: a phone going round in an 8. The 8 turns gold as the real
 * phone is moved, so it is clear that it is working.
 */
public final class FigureEightView extends View {
    private static final long ROUND_MS = 3600;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path eight = new Path(), part = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final float[] at = new float[2], way = new float[2];
    private final int panel, track, gold, white;
    private float where = 0.06f, done;
    @Nullable private ValueAnimator anim;

    public FigureEightView(@NonNull Context c) { this(c, null); }

    public FigureEightView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        panel = ContextCompat.getColor(c, R.color.d_tb_panel);
        track = ContextCompat.getColor(c, R.color.d_qibla_dot);
        gold = ContextCompat.getColor(c, R.color.d_gold);
        white = ContextCompat.getColor(c, R.color.d_on_teal);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);        // the words above say it
    }

    /** How much of the movement is done, 0 to 1. */
    public void setDone(float part) {
        done = Math.max(0f, Math.min(1f, part));
        invalidate();
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (anim != null) anim.cancel();
        anim = null;
        if (!visible || !Motion.enabled()) return;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(ROUND_MS);
        anim.setInterpolator(new LinearInterpolator());
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.addUpdateListener(x -> {
            where = (float) x.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        float r = Math.min(w, h) / 2f, cx = w / 2f, cy = h / 2f;
        eight.rewind();
        for (int i = 0; i <= 120; i++) {
            double t = 2 * Math.PI * i / 120;
            float x = cx + (float) Math.sin(2 * t) * r * 0.36f, y = cy - (float) Math.cos(t) * r * 0.62f;
            if (i == 0) eight.moveTo(x, y);
            else eight.lineTo(x, y);
        }
        measure.setPath(eight, false);
        line.setStrokeWidth(r * 0.075f);
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        float r = Math.min(getWidth(), getHeight()) / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f;
        fill.setColor(panel);
        c.drawCircle(cx, cy, r, fill);
        line.setColor(track);
        line.setAlpha(110);
        c.drawPath(eight, line);
        if (done > 0f) {
            part.rewind();
            measure.getSegment(0f, measure.getLength() * done, part, true);
            line.setColor(gold);
            c.drawPath(part, line);
        }
        if (!measure.getPosTan(measure.getLength() * where, at, way)) return;
        float w = r * 0.15f, h = r * 0.27f, round = r * 0.045f;
        c.save();
        c.translate(at[0], at[1]);
        c.rotate(way[0] * 38f);                                             // leans into the curve
        fill.setColor(white);
        c.drawRoundRect(-w, -h, w, h, round, round, fill);
        fill.setColor(panel);
        c.drawRoundRect(-w * 0.8f, -h * 0.82f, w * 0.8f, h * 0.74f, round * 0.5f, round * 0.5f, fill);
        c.restore();
    }
}
