package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.util.Random;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * Home's sky dial: the sun and the moon on their real 24-hour loops, with the
 * day's prayers marked on the sun's path.
 *
 * Each body moves on a closed loop around the horizon line:
 *   upper half = above the horizon (rise on the start side → set on the far side),
 *   lower half = below it (set → next rise), so both are always on screen.
 * A loop position u is 0–1 while up (0 = rise, 1 = set) and 1–2 while down
 * (1 = set, 2 = next rise). HomeFragment works these out with SunMoon.
 *
 * The sky above the horizon is tinted by the sun's altitude: night (with
 * stars), twilight (a warm glow on the sun's side) or day. RTL mirrors it.
 */
public class SkyArcView extends View {

    private final Paint path = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pathDown = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trail = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint horizon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path p = new Path();
    private final RectF rect = new RectF();
    private final float[] pt = new float[2];
    private final float[][] stars = new float[34][3];                // x, y (0–1), size

    private boolean hasData;
    private float sunU = -1f, moonU = -1f, moonLit = 0.5f, sunAltitude = -30f;
    private boolean waxing = true;
    @Nullable private float[] prayerU;
    @Nullable private String[] prayerNames;
    private int nextPrayer = -1;

    private final int colText, colMuted, colLine, colAccent, colSun, colSurface, colMoon;
    private final float d, sp;
    private final boolean dark;

    public SkyArcView(Context c) { this(c, null); }

    public SkyArcView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        d = getResources().getDisplayMetrics().density;
        sp = getResources().getDisplayMetrics().scaledDensity;
        colText = ContextCompat.getColor(c, R.color.text_primary);
        colMuted = ContextCompat.getColor(c, R.color.text_muted);
        colLine = ContextCompat.getColor(c, R.color.hairline);
        colAccent = ContextCompat.getColor(c, R.color.amber);
        colSun = ContextCompat.getColor(c, R.color.k_gold);
        colSurface = ContextCompat.getColor(c, R.color.surface_lowest);
        colMoon = ContextCompat.getColor(c, R.color.text_primary);
        dark = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;

        path.setStyle(Paint.Style.STROKE);
        path.setStrokeWidth(1.5f * d);
        path.setColor(ColorUtils.setAlphaComponent(colMuted, 110));
        pathDown.set(path);
        pathDown.setColor(ColorUtils.setAlphaComponent(colMuted, 60));
        pathDown.setPathEffect(new DashPathEffect(new float[]{3 * d, 5 * d}, 0));
        trail.setStyle(Paint.Style.STROKE);
        trail.setStrokeWidth(3f * d);
        trail.setStrokeCap(Paint.Cap.ROUND);
        horizon.setStrokeWidth(1.2f * d);
        horizon.setColor(colLine);
        label.setTextSize(10 * sp);
        label.setTextAlign(Paint.Align.CENTER);
        star.setColor(colText);

        Random r = new Random(1448);                                // same sky every time
        for (float[] s : stars) {
            s[0] = r.nextFloat();
            s[1] = r.nextFloat();
            s[2] = 0.6f + r.nextFloat() * 0.9f;
        }
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Positions on the loops (see class doc), the moon's lit fraction and phase, the sun's altitude. */
    public void setSky(float sunU, float moonU, float moonLit, boolean waxing, float sunAltitudeDeg) {
        this.sunU = sunU;
        this.moonU = moonU;
        this.moonLit = moonLit;
        this.waxing = waxing;
        this.sunAltitude = sunAltitudeDeg;
        hasData = true;
        invalidate();
    }

    /** Today's prayers on the sun's loop; {@code next} is highlighted (−1 for none). */
    public void setPrayers(@Nullable float[] u, @Nullable String[] names, int next) {
        prayerU = u;
        prayerNames = names;
        nextPrayer = next;
        invalidate();
    }

    // ── Geometry ────────────────────────────────────────────────────────────

    private float base, cx, rx, ryUp, ryDown;

    private void layout(float w, float h) {
        base = h * 0.60f;                                           // the horizon
        cx = w / 2f;
        rx = w / 2f - 26 * d;
        ryUp = base - 22 * d;
        ryDown = h - base - 16 * d;
    }

    /** Point on a loop scaled by k (1 = sun, smaller = moon) at position u. */
    private void at(float u, float k, @NonNull float[] out) {
        double x, y;
        if (u <= 1f) {
            double t = Math.PI * (1 - u);                            // π (rise) → 0 (set)
            x = Math.cos(t);
            y = base - ryUp * k * Math.sin(t);
        } else {
            double t = Math.PI * (u - 1);                            // 0 (set) → π (next rise)
            x = Math.cos(t);
            y = base + ryDown * k * Math.sin(t);
        }
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) x = -x;
        out[0] = (float) (cx + rx * k * x);
        out[1] = (float) y;
    }

    private void loop(@NonNull Path out, float from, float to, float k) {
        out.reset();
        int steps = Math.max(2, (int) ((to - from) * 60));
        for (int i = 0; i <= steps; i++) {
            at(from + (to - from) * i / steps, k, pt);
            if (i == 0) out.moveTo(pt[0], pt[1]); else out.lineTo(pt[0], pt[1]);
        }
    }

    // ── Drawing ─────────────────────────────────────────────────────────────

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float w = getWidth(), h = getHeight();
        layout(w, h);
        drawSky(canvas, w);

        // Paths: solid above the horizon, dashed below; sun outer, moon inner.
        for (float k : new float[]{1f, 0.66f}) {
            loop(p, 0f, 1f, k);
            canvas.drawPath(p, path);
            loop(p, 1f, 2f, k);
            canvas.drawPath(p, pathDown);
        }
        canvas.drawLine(6 * d, base, w - 6 * d, base, horizon);
        if (!hasData) return;

        // The sun's trail since it rose (day) or set (night).
        if (sunU >= 0f) {
            boolean up = sunU <= 1f;
            float from = up ? 0f : 1f;
            loop(p, from, sunU, 1f);
            int c = up ? colSun : ColorUtils.blendARGB(colMuted, colAccent, 0.5f);
            trail.setShader(null);
            trail.setColor(ColorUtils.setAlphaComponent(c, up ? 200 : 120));
            canvas.drawPath(p, trail);
        }

        drawPrayers(canvas);
        if (moonU >= 0f) {
            at(moonU, 0.66f, pt);
            drawMoon(canvas, pt[0], pt[1], 9.5f * d, moonU <= 1f);
        }
        if (sunU >= 0f) {
            at(sunU, 1f, pt);
            drawSun(canvas, pt[0], pt[1], 11 * d, sunU <= 1f);
        }
    }

    /** Sky colour above the horizon follows the sun: night, twilight or day. */
    private void drawSky(@NonNull Canvas canvas, float w) {
        int night = dark ? 0xFF0E1530 : 0xFF2B3A78;
        int dayTop = dark ? 0xFF0F2A3A : 0xFFBFE3FF;
        int dusk = 0xFFFF8A4C;
        float alt = hasData ? sunAltitude : -30f;
        int top;
        int low;
        float strength;
        if (alt > 6) {                                              // day
            top = dayTop;
            low = ColorUtils.blendARGB(dayTop, colSun, 0.25f);
            strength = dark ? 0.55f : 0.35f;
        } else if (alt > -12) {                                     // twilight: blend
            float t = (alt + 12) / 18f;                             // 0 at −12°, 1 at +6°
            top = ColorUtils.blendARGB(night, dayTop, t);
            low = ColorUtils.blendARGB(dusk, colSun, t);
            strength = dark ? 0.6f : 0.4f;
        } else {                                                    // night
            top = night;
            low = ColorUtils.blendARGB(night, colSurface, 0.4f);
            strength = dark ? 0.75f : 0.32f;
        }
        int a = (int) (255 * strength);
        rect.set(0, 0, w, base);
        fill.setShader(new LinearGradient(0, 0, 0, base,
                ColorUtils.setAlphaComponent(top, a), ColorUtils.setAlphaComponent(low, (int) (a * 0.55f)),
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, 18 * d, 18 * d, fill);
        canvas.drawRect(0, base - 18 * d, w, base, fill);            // square at the horizon
        fill.setShader(null);

        // Stars when it's dark enough.
        if (alt < -6) {
            float vis = Math.min(1f, (-6 - alt) / 8f);
            for (float[] s : stars) {
                float sx = s[0] * w, sy = s[1] * (base - 14 * d) + 6 * d;
                star.setAlpha((int) (vis * (dark ? 170 : 220) * (0.45f + 0.55f * (s[2] - 0.6f) / 0.9f)));
                canvas.drawCircle(sx, sy, s[2] * d * 0.8f, star);
            }
        }
    }

    private void drawPrayers(@NonNull Canvas canvas) {
        if (prayerU == null || prayerNames == null) return;
        for (int i = 0; i < prayerU.length && i < prayerNames.length; i++) {
            float u = prayerU[i];
            if (u < 0f) continue;
            at(u, 1f, pt);
            boolean next = i == nextPrayer;
            boolean up = u <= 1f;
            marker.setStyle(Paint.Style.FILL);
            marker.setColor(next ? colAccent : colSurface);
            canvas.drawCircle(pt[0], pt[1], (next ? 5f : 4f) * d, marker);
            marker.setStyle(Paint.Style.STROKE);
            marker.setStrokeWidth(1.5f * d);
            marker.setColor(next ? colAccent : colMuted);
            canvas.drawCircle(pt[0], pt[1], (next ? 5f : 4f) * d, marker);
            if (next) {                                             // a soft halo on the next prayer
                marker.setColor(ColorUtils.setAlphaComponent(colAccent, 80));
                canvas.drawCircle(pt[0], pt[1], 9 * d, marker);
            }
            // Label outside the loop: above on the upper half, below on the lower.
            label.setColor(next ? colAccent : colMuted);
            label.setTypeface(Typeface.create(Typeface.DEFAULT, next ? Typeface.BOLD : Typeface.NORMAL));
            float ly = up ? pt[1] - 10 * d : pt[1] + 17 * d;
            float lx = Math.max(24 * d, Math.min(getWidth() - 24 * d, pt[0]));
            canvas.drawText(prayerNames[i], lx, ly, label);
        }
    }

    private void drawSun(@NonNull Canvas canvas, float x, float y, float r, boolean up) {
        if (up) {
            glow.setShader(new RadialGradient(x, y, r * 3f, ColorUtils.setAlphaComponent(colSun, 120),
                    ColorUtils.setAlphaComponent(colSun, 0), Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r * 3f, glow);
        }
        fill.setColor(up ? colSun : ColorUtils.blendARGB(colSun, colSurface, 0.45f));
        canvas.drawCircle(x, y, r, fill);
        if (!up) {                                                  // below the horizon: an outline only
            marker.setStyle(Paint.Style.STROKE);
            marker.setStrokeWidth(1.2f * d);
            marker.setColor(ColorUtils.setAlphaComponent(colSun, 150));
            canvas.drawCircle(x, y, r, marker);
        }
    }

    /** The moon in its phase: a lit disc with the shadow sliding across it. */
    private void drawMoon(@NonNull Canvas canvas, float x, float y, float r, boolean up) {
        int lit = ColorUtils.blendARGB(colMoon, colSun, 0.10f);
        int shade = ColorUtils.blendARGB(colSurface, colMoon, dark ? 0.12f : 0.25f);
        if (up) {
            glow.setShader(new RadialGradient(x, y, r * 2.6f, ColorUtils.setAlphaComponent(lit, 70),
                    ColorUtils.setAlphaComponent(lit, 0), Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r * 2.6f, glow);
        }
        int save = canvas.save();
        if (!up) canvas.saveLayerAlpha(x - r, y - r, x + r, y + r, 140);
        fill.setColor(shade);
        canvas.drawCircle(x, y, r, fill);
        p.reset();
        p.addCircle(x, y, r, Path.Direction.CW);
        canvas.clipPath(p);
        float f = Math.max(0f, Math.min(1f, moonLit));
        float off = (1f - f) * 2f * r * (waxing ? -1 : 1);
        fill.setColor(lit);
        canvas.drawCircle(x - off, y, r, fill);
        canvas.restoreToCount(save);
        marker.setStyle(Paint.Style.STROKE);
        marker.setStrokeWidth(1f * d);
        marker.setColor(ColorUtils.setAlphaComponent(colMoon, up ? 90 : 60));
        canvas.drawCircle(x, y, r, marker);
    }
}
