package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;

/** Progress as a string of 33 beads: the ones reached are filled. The numbers beside it say the same in words. */
public final class BeadRowView extends View {
    private static final int BEADS = 33;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int on, off;
    private float shown;                     // 0–1
    private float target = -1f;
    @Nullable private android.animation.ValueAnimator anim;

    public BeadRowView(@NonNull Context c) { this(c, null); }

    public BeadRowView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        on = ContextCompat.getColor(c, R.color.d_accent);
        off = ContextCompat.getColor(c, R.color.d_bead_off);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setColors(@ColorInt int on, @ColorInt int off) {
        this.on = on;
        this.off = off;
        invalidate();
    }

    public void setProgress(long done, long goal) {
        float to = goal <= 0 ? 0f : Math.max(0f, Math.min(1f, done / (float) goal));
        if (to == target) return;
        boolean first = target < 0;
        target = to;
        if (anim != null) anim.cancel();
        if (!Motion.enabled() || (first && !isLaidOut())) {
            shown = to;
            invalidate();
            return;
        }
        anim = android.animation.ValueAnimator.ofFloat(shown, to);
        anim.setDuration(420);
        anim.addUpdateListener(x -> {
            shown = (float) x.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.end();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        float w = getWidth() - getPaddingLeft() - getPaddingRight(), h = getHeight();
        float step = w / BEADS;
        float r = Math.min(step * 0.42f, h / 2f);
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        // The first darood fills a bead, and all 33 are full only when the goal is reached.
        int filled = shown <= 0f ? 0 : Math.max(1, (int) Math.floor(shown * BEADS + 1e-4));
        for (int i = 0; i < BEADS; i++) {
            float x = getPaddingLeft() + (BEADS == 1 ? w / 2f : r + i * (w - 2 * r) / (BEADS - 1));
            if (rtl) x = getWidth() - x;
            paint.setColor(i < filled ? on : off);
            c.drawCircle(x, h / 2f, r, paint);
        }
    }
}
