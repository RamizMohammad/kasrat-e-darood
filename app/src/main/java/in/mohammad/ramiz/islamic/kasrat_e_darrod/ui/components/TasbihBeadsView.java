package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * A real 33-bead tasbih on a cord. The string is a closed loop of 33 beads and the gold
 * imam bead; the visible part hangs as an arch, the rest runs off the bottom of the view.
 * Beads still to count wait on the left of the gap at the top; counted ones slide off to
 * the right (mirrored in RTL).
 *
 * Each count pulls the whole string one bead along: the bead at the gap's edge crosses the
 * top, the two bunches slide. After the 33rd bead the imam bead crosses too, so a new lap
 * always starts with the imam just past the gap, like on a real tasbih. Large jumps (+33,
 * +100) spin the string quickly instead of teleporting.
 */
public class TasbihBeadsView extends View {

    public static final int BEADS = 33;
    private static final int LOOP = BEADS + 1;          // + the imam bead

    private final Paint cord = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bead = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arc = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final float[] pos = new float[2];
    private final float dp;

    private final int cWaitHi, cWaitMid, cWaitLo, cDoneHi, cDoneMid, cDoneLo, cImamHi, cImamMid, cImamLo;

    private float arcLen, r, step, gap;
    /** String rotation in beads: number of beads (imam included) that have crossed the gap. */
    private float rotation, target;
    /** Beads counted in the lap in progress (green); the rest are still to count. */
    private int inLap;
    @Nullable private ValueAnimator anim;

    public TasbihBeadsView(Context context) { this(context, null); }

    public TasbihBeadsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        cord.setStyle(Paint.Style.STROKE);
        cord.setStrokeCap(Paint.Cap.ROUND);
        cord.setStrokeWidth(2f * dp);
        cord.setColor(ContextCompat.getColor(context, R.color.nz_track));
        shadow.setColor(0x33000000);

        int green = ContextCompat.getColor(context, R.color.nz_green);
        int sun = ContextCompat.getColor(context, R.color.nz_sun);
        int track = ContextCompat.getColor(context, R.color.nz_track);
        int muted = ContextCompat.getColor(context, R.color.text_muted);
        cWaitHi = ColorUtils.blendARGB(track, 0xFFFFFFFF, 0.35f);
        cWaitMid = ColorUtils.blendARGB(track, muted, 0.35f);
        cWaitLo = ColorUtils.blendARGB(track, 0xFF000000, 0.45f);
        cDoneHi = ColorUtils.blendARGB(green, 0xFFFFFFFF, 0.7f);
        cDoneMid = green;
        cDoneLo = ColorUtils.blendARGB(green, 0xFF000000, 0.6f);
        cImamHi = ColorUtils.blendARGB(sun, 0xFFFFFFFF, 0.75f);
        cImamMid = sun;
        cImamLo = ColorUtils.blendARGB(sun, 0xFF000000, 0.55f);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Rotation for a number of counts: every finished lap also passes the imam bead. */
    public static float rotationFor(long counts) {
        return counts + counts / BEADS;
    }

    /** Shows the string for {@code counts} beads counted (on this pad), animating from where it is. */
    public void setCount(long counts, boolean animate) {
        float to = rotationFor(counts);
        if (anim != null) anim.cancel();
        int lap = (int) (counts % BEADS);
        // A lap that just finished stays green while the imam bead crosses, then clears.
        boolean lapDone = animate && counts > 0 && lap == 0;
        inLap = lapDone ? BEADS : lap;
        if (!animate || getWidth() == 0) {
            rotation = target = to;
            invalidate();
            return;
        }
        float from = rotation;
        // Long jumps spin the last lap and a half only, so +100 doesn't take forever.
        if (Math.abs(to - from) > LOOP * 1.5f) from = to - Math.signum(to - from) * LOOP * 1.5f;
        target = to;
        float dist = Math.abs(to - from);
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration((long) Math.min(1100, 260 + dist * 22));
        a.setInterpolator(new DecelerateInterpolator(dist > 2 ? 1.6f : 1.2f));
        a.addUpdateListener(v -> {
            rotation = (float) v.getAnimatedValue();
            invalidate();
        });
        if (lapDone) {
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator x) {
                    inLap = 0;
                    invalidate();
                }
            });
        }
        anim = a;
        a.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        r = Math.min(8.5f * dp, h * 0.075f);
        float pad = r * 1.6f;
        // An arch from bottom-left over the top to bottom-right, running past the bottom edge.
        float left = pad, right = w - pad, top = pad, bottom = h + r * 4f;
        arc.reset();
        arc.moveTo(left, bottom);
        arc.cubicTo(left, top - (bottom - top) * 0.12f, right, top - (bottom - top) * 0.12f, right, bottom);
        measure.setPath(arc, false);
        arcLen = measure.getLength();
        gap = r * 2.6f;
        // The loop closes 16½ beads out on each side; keep that join past the ends of the arch.
        step = Math.max(r * 2.05f, (arcLen / 2f + r * 2f - gap) / 16.5f);
    }

    /**
     * Distance along the arch (from its middle) of a bead, given its phase: how many beads
     * have crossed since it last crossed. Phase 0 = it just crossed; LOOP-1..LOOP = crossing now.
     */
    private float along(float phase) {
        if (phase >= LOOP - 1) return -gap + (phase - (LOOP - 1)) * 2f * gap;     // in the gap
        float counted = phase, waiting = (LOOP - 1) - phase;
        // Counted beads trail to the right, the rest wait on the left; the loop closes off-view.
        return counted <= waiting ? gap + counted * step : -gap - waiting * step;
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        super.onDraw(c);
        if (arcLen <= 0) return;
        c.drawPath(arc, cord);

        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float half = arcLen / 2f;
        // Imam (index LOOP-1) first so the moving bead draws over it; then the rest.
        for (int k = LOOP - 1; k >= 0; k--) {
            float phase = mod(rotation - k - 1, LOOP);
            float s = along(phase);
            if (rtl) s = -s;
            float d = half + s;
            if (d < -r || d > arcLen + r) continue;
            measure.getPosTan(Math.max(0, Math.min(arcLen, d)), pos, null);
            boolean imam = k == LOOP - 1;
            boolean crossing = phase >= LOOP - 1;
            float rad = r * (imam ? 1.28f : 1f) * (crossing ? 1.12f : 1f);
            boolean counted = k < inLap || crossing;
            int hi, mid, lo;
            if (imam) { hi = cImamHi; mid = cImamMid; lo = cImamLo; }
            else if (counted) { hi = cDoneHi; mid = cDoneMid; lo = cDoneLo; }
            else { hi = cWaitHi; mid = cWaitMid; lo = cWaitLo; }
            float x = pos[0], y = pos[1];
            c.drawCircle(x + rad * 0.15f, y + rad * 0.28f, rad, shadow);
            bead.setShader(new RadialGradient(x - rad * 0.35f, y - rad * 0.4f, rad * 1.5f,
                    new int[]{hi, mid, lo}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, rad, bead);
        }
        bead.setShader(null);
    }

    private static float mod(float a, int m) {
        float r = a % m;
        return r < 0 ? r + m : r;
    }
}
