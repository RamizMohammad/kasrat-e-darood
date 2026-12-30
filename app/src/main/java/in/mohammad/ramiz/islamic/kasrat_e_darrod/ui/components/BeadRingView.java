package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;

/**
 * The tasbih: 33 beads on a cord, starting at the top. Counted ones turn gold, the last one is a
 * little bigger. With a longer round (100, 1,000) each bead stands for its share of it.
 */
public final class BeadRingView extends View {
    private static final int BEADS = 33;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cord = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int gold, off;
    private int on;                          // beads turned gold
    private float swell = 1f;                // the newest bead settling
    @Nullable private android.animation.ValueAnimator anim;

    public BeadRingView(@NonNull Context c) { this(c, null); }

    public BeadRingView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        gold = ContextCompat.getColor(c, R.color.d_gold);
        off = ContextCompat.getColor(c, R.color.d_tb_bead_off);
        cord.setStyle(Paint.Style.STROKE);
        cord.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
        cord.setColor(ContextCompat.getColor(c, R.color.d_tb_cord));
    }

    /** {@code inRound} of {@code round} counted. */
    public void setCount(int inRound, int round, boolean animate) {
        int next = round <= 0 ? 0 : (int) ((long) Math.min(inRound, round) * BEADS / round);
        boolean grew = next > on;
        on = next;
        if (anim != null) anim.cancel();
        swell = 1f;
        if (animate && grew && Motion.enabled()) {
            anim = android.animation.ValueAnimator.ofFloat(1.7f, 1f);
            anim.setDuration(180);
            anim.addUpdateListener(x -> {
                swell = (float) x.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        swell = 1f;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        float size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        // Beads touch the edge of the free space with room for the big one: r = 0.073 R.
        float ring = size / 2f / 1.13f, bead = ring * 0.073f;
        c.drawCircle(cx, cy, ring, cord);
        for (int i = 0; i < BEADS; i++) {
            double a = 2 * Math.PI * i / BEADS - Math.PI / 2;
            boolean last = i == on - 1;
            paint.setColor(i < on ? gold : off);
            c.drawCircle(cx + ring * (float) Math.cos(a), cy + ring * (float) Math.sin(a),
                    last ? bead * 1.27f * Math.min(swell, 1.4f) : bead, paint);
        }
    }
}
