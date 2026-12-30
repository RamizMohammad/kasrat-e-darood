package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.PathInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * The splash: the app's logo on teal. The 33 beads of the tasbih arrive one by one around the
 * mosque, then the tassel and the gold bead settle and a ring of light spreads out.
 *
 * It starts exactly where the system splash leaves off (the mark, centred, on the same teal)
 * and rises to its place above the words. {@link #play(Runnable)} runs it; with animations
 * turned off it shows the last frame at once.
 */
public class SplashLogoView extends View {

    /** The system splash's background; the activity uses it for the window too. */
    public static final int GROUND = 0xFF007A5A;

    private static final int BEADS = 33;
    private static final long DURATION = 2100;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    @Nullable private final Drawable mosque;

    private float t;                                   // 0–1 through the sequence
    @Nullable private ValueAnimator anim;
    private final PathInterpolator ease = new PathInterpolator(0.2f, 0f, 0f, 1f);

    public SplashLogoView(Context c) { this(c, null); }

    public SplashLogoView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        mosque = ContextCompat.getDrawable(c, R.drawable.splash_k_mosque);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Where the mark ends up (its centre, as a fraction of the height), for laying out the words. */
    public static final float MARK_Y = 0.40f;

    /** The mark's size: px per unit of its 512 design space, at the end. */
    public float finalScale() { return Math.min(getWidth(), getHeight() * 0.5f) * 0.25f / 150f; }

    public void play(@NonNull Runnable done) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            t = 1f;
            invalidate();
            postDelayed(done, 600);
            return;
        }
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(DURATION);
        anim.setInterpolator(null);
        anim.addUpdateListener(v -> {
            t = (float) v.getAnimatedValue();
            invalidate();
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { done.run(); }
        });
        anim.start();
    }

    /** Jumps to the end (a tap skips the splash). */
    public void finishNow() {
        if (anim != null && anim.isRunning()) anim.end();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) {
            anim.removeAllListeners();
            anim.cancel();
        }
        super.onDetachedFromWindow();
    }

    /** Progress of a phase that runs from {@code a} to {@code b} (fractions of the sequence). */
    private float phase(float a, float b) {
        return Math.max(0f, Math.min(1f, (t - a) / (b - a)));
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();

        c.drawColor(GROUND);

        // The mark rises from the centre (the system splash) to its place.
        float rise = ease.getInterpolation(phase(0.0f, 0.32f));
        float k0 = Math.min(w, h) * 0.30f / 2f / 150f * 1.0f;           // close to the system icon
        float k = k0 + (finalScale() - k0) * rise;
        float cx = w / 2f, cy = h * 0.5f + (h * MARK_Y - h * 0.5f) * rise;

        // Tasbih: cord, then the beads lighting one by one, then the imam bead.
        float R = 150 * k, br = 11.5f * k;
        float gap = 44f, a0 = 90 + gap / 2f, a1 = 450 - gap / 2f;
        float ix = cx, iy = cy + R;
        stroke.setStrokeWidth(2.5f * k);
        stroke.setColor(0xFF45A98A);
        path.reset();
        path.addArc(cx - R, cy - R, cx + R, cy + R, a0, a1 - a0);
        c.drawPath(path, stroke);
        path.reset();
        float sx = cx + R * (float) Math.cos(Math.toRadians(a0)), sy = cy + R * (float) Math.sin(Math.toRadians(a0));
        float ex = cx + R * (float) Math.cos(Math.toRadians(a1)), ey = cy + R * (float) Math.sin(Math.toRadians(a1));
        path.moveTo(sx, sy);
        path.quadTo(ix - 6 * k, iy - 4 * k, ix, iy);
        path.quadTo(ix + 6 * k, iy - 4 * k, ex, ey);
        c.drawPath(path, stroke);

        float counted = phase(0.10f, 0.70f) * (BEADS + 3);
        for (int i = 0; i < BEADS; i++) {
            float a = a0 + i * (a1 - a0) / (BEADS - 1);
            float bx = cx + R * (float) Math.cos(Math.toRadians(a));
            float by = cy + R * (float) Math.sin(Math.toRadians(a));
            float in = Math.max(0f, Math.min(1f, (counted - i) / 3f));     // each takes three beads' time to arrive
            // Faint until its turn, so nothing vanishes when the system splash hands over.
            float size = br * (0.75f + 0.25f * ease.getInterpolation(in));
            paint.setShader(new RadialGradient(bx - br * 0.3f, by - br * 0.35f, br * 1.5f,
                    new int[]{0xFFFFFFFF, 0xFFF1FFF8, 0xFF9EE6C8}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            paint.setAlpha((int) (80 + 175 * in));
            c.drawCircle(bx, by, size, paint);
            paint.setAlpha(255);
            paint.setShader(null);
        }

        // Tassel and imam bead.
        path.reset();
        path.moveTo(ix - 9 * k, iy + 14 * k);
        path.lineTo(ix - 16 * k, iy + 70 * k);
        path.lineTo(ix + 16 * k, iy + 70 * k);
        path.lineTo(ix + 9 * k, iy + 14 * k);
        path.close();
        paint.setColor(0xFFF5A300);
        c.drawPath(path, paint);
        paint.setColor(0xFFFFC727);
        c.drawRect(ix - 11 * k, iy + 12 * k, ix + 11 * k, iy + 20 * k, paint);
        float flash = phase(0.74f, 0.84f), after = phase(0.74f, 1f);
        if (flash > 0) {
            // Noor: a ring of light spreading from the imam bead.
            float rr = 17 * k + after * 300 * k;
            stroke.setStrokeWidth(3 * k * (1 - after) + 0.5f);
            stroke.setColor(ColorUtils.setAlphaComponent(0xFFFFE08A, (int) (200 * (1 - after))));
            c.drawCircle(ix, iy, rr, stroke);
            paint.setColor(ColorUtils.setAlphaComponent(0xFFFFD54A, (int) (120 * (1 - Math.abs(flash * 2 - 1)))));
            c.drawCircle(ix, iy, 40 * k, paint);
        }
        paint.setShader(new RadialGradient(ix - 5 * k, iy - 6 * k, 24 * k,
                new int[]{0xFFFFF6D6, 0xFFFFC727, 0xFFC78A00}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(ix, iy, 17 * k, paint);
        paint.setShader(null);

        // The mosque.
        if (mosque != null) {
            int half = Math.round(256 * k);
            mosque.setBounds(Math.round(cx) - half, Math.round(cy) - half, Math.round(cx) + half, Math.round(cy) + half);
            mosque.draw(c);
        }

    }
}
