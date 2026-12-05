package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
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

import java.util.Random;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * The splash scene: a night sky over deep emerald with twinkling stars and a crescent, a
 * slowly turning gold eight-point rosette, and the app mark: the mosque in a soft light
 * while the 33 beads of the tasbih light up one by one; when the last is counted the
 * imam bead flashes gold and a ring of light spreads out.
 *
 * It starts exactly where the system splash leaves off (the mark, centred, on the same
 * night colour) and rises to its place above the words. {@link #play(Runnable)} runs it;
 * with animations turned off it shows the last frame at once.
 */
public class SplashSkyView extends View {

    /** The system splash's background; the activity uses it for the window too. */
    public static final int NIGHT = 0xFF021A13;

    private static final int BEADS = 33;
    private static final long DURATION = 2100;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float dp;
    @Nullable private final Drawable mosque;

    private final float[] starX = new float[90], starY = new float[90], starR = new float[90], starP = new float[90];
    private float t;                                   // 0–1 through the sequence
    private long start;
    @Nullable private ValueAnimator anim;
    private final PathInterpolator ease = new PathInterpolator(0.2f, 0f, 0f, 1f);

    public SplashSkyView(Context c) { this(c, null); }

    public SplashSkyView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        dp = getResources().getDisplayMetrics().density;
        mosque = ContextCompat.getDrawable(c, R.drawable.splash_k_mosque);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        Random r = new Random(33);
        for (int i = 0; i < starX.length; i++) {
            starX[i] = r.nextFloat();
            starY[i] = (float) Math.pow(r.nextFloat(), 1.6);   // more stars high in the sky
            starR[i] = 0.6f + r.nextFloat() * 1.3f;
            starP[i] = r.nextFloat() * 6.28f;
        }
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Where the mark ends up (its centre, as a fraction of the height), for laying out the words. */
    public static final float MARK_Y = 0.40f;

    /** The mark's size: px per unit of its 512 design space, at the end. */
    public float finalScale() { return Math.min(getWidth(), getHeight() * 0.5f) * 0.25f / 150f; }

    public void play(@NonNull Runnable done) {
        start = System.currentTimeMillis();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            t = 1f;
            invalidate();
            postDelayed(done, 600);
            return;
        }
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(DURATION);
        anim.setInterpolator(null);
        anim.addUpdateListener(v -> t = (float) v.getAnimatedValue());
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { done.run(); }
        });
        anim.start();
        postInvalidateOnAnimation();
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
        float now = (System.currentTimeMillis() - start) / 1000f;

        // Sky: night green, deepening upward.
        paint.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF010E0A, NIGHT, 0xFF06301F},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // The mark rises from the centre (the system splash) to its place.
        float rise = ease.getInterpolation(phase(0.0f, 0.32f));
        float k0 = Math.min(w, h) * 0.30f / 2f / 150f * 1.0f;           // close to the system icon
        float k = k0 + (finalScale() - k0) * rise;
        float cx = w / 2f, cy = h * 0.5f + (h * MARK_Y - h * 0.5f) * rise;
        float sky = phase(0.05f, 0.45f);

        // Light behind the mosque.
        float glowR = 260 * k * (1.1f + 0.25f * sky);
        paint.setShader(new RadialGradient(cx, cy, glowR,
                new int[]{ColorUtils.setAlphaComponent(0xFF1FB584, (int) (110 * sky)), 0x001FB584},
                null, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, glowR, paint);
        paint.setShader(null);

        // Stars, twinkling.
        for (int i = 0; i < starX.length; i++) {
            float tw = 0.55f + 0.45f * (float) Math.sin(now * 2.2f + starP[i]);
            paint.setColor(ColorUtils.setAlphaComponent(0xFFEFFFF8, (int) (210 * sky * tw)));
            c.drawCircle(starX[i] * w, starY[i] * h * 0.62f, starR[i] * dp, paint);
        }

        // Crescent, high on the right.
        drawCrescent(c, w * 0.80f, h * 0.10f, 15 * dp, sky);

        // Gold rosette: an eight-point star in a ring of sixteen, turning slowly.
        drawRosette(c, cx, cy, 236 * k, now * 4f, 0.16f * sky);

        // Tasbih: cord, then the beads lighting one by one, then the imam bead.
        float R = 150 * k, br = 11.5f * k;
        float gap = 44f, a0 = 90 + gap / 2f, a1 = 450 - gap / 2f;
        float ix = cx, iy = cy + R;
        stroke.setStrokeWidth(2.5f * k);
        stroke.setColor(0x99D4FFEE);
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

        float counted = phase(0.30f, 0.74f) * BEADS;
        for (int i = 0; i < BEADS; i++) {
            float a = a0 + i * (a1 - a0) / (BEADS - 1);
            float bx = cx + R * (float) Math.cos(Math.toRadians(a));
            float by = cy + R * (float) Math.sin(Math.toRadians(a));
            float lit = Math.max(0f, Math.min(1f, counted - i));      // 0 dim pearl → 1 lit
            if (lit > 0) {
                paint.setColor(ColorUtils.setAlphaComponent(0xFFFFE9A8, (int) (90 * lit)));
                c.drawCircle(bx, by, br * (1.9f + 0.6f * (1 - lit)), paint);
            }
            paint.setShader(new RadialGradient(bx - br * 0.3f, by - br * 0.35f, br * 1.5f,
                    new int[]{0xFFFFFFFF, ColorUtils.blendARGB(0xFFBDEFD9, 0xFFFFF3CC, lit),
                            ColorUtils.blendARGB(0xFF5CC79E, 0xFFE8B23A, lit)},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(bx, by, br, paint);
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

        // Keep twinkling while on screen.
        postInvalidateOnAnimation();
    }

    private void drawCrescent(Canvas c, float x, float y, float r, float alpha) {
        if (alpha <= 0) return;
        paint.setShader(new RadialGradient(x, y, r * 3.2f,
                new int[]{ColorUtils.setAlphaComponent(0xFFFFE08A, (int) (70 * alpha)), 0x00FFE08A},
                null, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r * 3.2f, paint);
        paint.setShader(null);
        path.reset();
        path.addCircle(x, y, r, Path.Direction.CW);
        Path cut = new Path();
        cut.addCircle(x + r * 0.42f, y - r * 0.28f, r * 0.86f, Path.Direction.CW);
        path.op(cut, Path.Op.DIFFERENCE);
        paint.setColor(ColorUtils.setAlphaComponent(0xFFFFD54A, (int) (235 * alpha)));
        c.drawPath(path, paint);
    }

    private void drawRosette(Canvas c, float cx, float cy, float r, float deg, float alpha) {
        if (alpha <= 0) return;
        c.save();
        c.rotate(deg, cx, cy);
        stroke.setStrokeWidth(1.4f * dp);
        stroke.setColor(ColorUtils.setAlphaComponent(0xFFFFC727, (int) (255 * alpha)));
        // Two squares make the eight-point star; a sixteen-point star rings it.
        for (int sq = 0; sq < 2; sq++) {
            path.reset();
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(45 + sq * 45 + i * 90);
                float px = cx + r * 0.62f * (float) Math.cos(a), py = cy + r * 0.62f * (float) Math.sin(a);
                if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            path.close();
            c.drawPath(path, stroke);
        }
        path.reset();
        for (int i = 0; i <= 32; i++) {
            double a = Math.toRadians(i * 11.25);
            float rr = i % 2 == 0 ? r : r * 0.86f;
            float px = cx + rr * (float) Math.cos(a), py = cy + rr * (float) Math.sin(a);
            if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
        }
        c.drawPath(path, stroke);
        c.drawCircle(cx, cy, r * 1.08f, stroke);
        c.restore();
    }
}
