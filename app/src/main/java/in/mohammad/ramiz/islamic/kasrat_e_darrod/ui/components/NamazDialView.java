package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.Base64;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * The Home namaz card's live picture: a dotted Earth on the left, lit by the real sun
 * (the day/night line moves through the day and with the seasons), centred on where you
 * are, with Makkah and the Qibla path marked; and on the right a 24-hour dial (midnight at
 * the bottom, the next midnight at the top) carrying today's daylight, the moon's time
 * above the horizon, the five prayers and where the sun and moon are now.
 *
 * Pure drawing: the fragment works out the astronomy and hands it over in {@link Data}.
 * Layout is computed from the view's size, so text stays at its sp size on any width,
 * and the whole picture mirrors in RTL.
 */
public class NamazDialView extends View {

    /** Everything the view draws. Times on the dial are u = minutes after midnight / 1440. */
    public static final class Data {
        public boolean hasPlace;
        public double lat, lng;                     // you (globe centre)
        public double sunLat, sunLng;               // point where the sun is overhead
        public double moonLat, moonLng;             // point where the moon is overhead
        public float nowU = -1f;
        public float sunriseU = -1f, sunsetU = -1f;
        @Nullable public float[] moonSpans;         // pairs of u while the moon is up today
        public boolean sunUp, moonUp;
        /** Day shows only the sun, night only the moon (one body at a time). */
        public boolean day;
        public float moonLit;                       // 0–1
        public boolean waxing;
        @Nullable public float[] prayerU;           // five, -1 when unknown
        @Nullable public String[] prayerNames;
        @Nullable public String[] prayerTimes;      // already formatted for the user's clock
        public int next = -1;
    }

    private static final double MAKKAH_LAT = 21.4225, MAKKAH_LNG = 39.8262;
    private static final float ARC_HALF = 55f;      // degrees either side of the dial's tip

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float dp;

    private final int cText, cMuted, cTrack, cGreen, cSun, cPanel;
    private final int cLandDay, cLandNight, cSeaDay, cSeaNight;

    @Nullable private Data data;

    // Globe dots, projected for the current data and size (x,y pairs per shade bucket).
    private float[] landDay = new float[0], landDusk = new float[0], landNight = new float[0];
    private float[] seaDay = new float[0], seaNight = new float[0];
    private int nLandDay, nLandDusk, nLandNight, nSeaDay, nSeaNight;
    private boolean projected;

    // Layout (px), from onSizeChanged.
    private float gx, gy, gr;                       // globe
    private float dcx, dcy, dr, dInner;             // dial circle

    public NamazDialView(Context context) { this(context, null); }

    public NamazDialView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        cText = ContextCompat.getColor(context, R.color.text_primary);
        cMuted = ContextCompat.getColor(context, R.color.text_muted);
        cTrack = ContextCompat.getColor(context, R.color.nz_track);
        cGreen = ContextCompat.getColor(context, R.color.nz_green);
        cSun = ContextCompat.getColor(context, R.color.nz_sun);
        cPanel = ContextCompat.getColor(context, R.color.nz_panel);
        cLandDay = ContextCompat.getColor(context, R.color.nz_land_day);
        cLandNight = ContextCompat.getColor(context, R.color.nz_land_night);
        cSeaDay = ContextCompat.getColor(context, R.color.nz_sea_day);
        cSeaNight = ContextCompat.getColor(context, R.color.nz_sea_night);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        dots.setStrokeCap(Paint.Cap.ROUND);
        text.setTextSize(12f * getResources().getDisplayMetrics().scaledDensity);
        text.setFontFeatureSettings("tnum");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    public void setData(@NonNull Data d) {
        data = d;
        projected = false;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        gr = Math.min(w * 0.17f, h * 0.31f);
        gx = gr + 10 * dp;
        gy = h * 0.45f;

        float top = 12 * dp, bottom = h - 12 * dp;
        float half = (bottom - top) / 2f;
        dr = (float) (half / Math.sin(Math.toRadians(ARC_HALF)));
        dcy = top + half;
        dcx = w - 16 * dp + (float) (dr * Math.cos(Math.toRadians(ARC_HALF)));
        dInner = dr - 15 * dp;
        projected = false;
    }

    private boolean rtl() { return getLayoutDirection() == LAYOUT_DIRECTION_RTL; }

    /** Mirrors an x for RTL. */
    private float mx(float x) { return rtl() ? getWidth() - x : x; }

    // ── Drawing ─────────────────────────────────────────────────────────────

    @Override
    protected void onDraw(@NonNull Canvas c) {
        super.onDraw(c);
        drawGlobe(c);
        drawDial(c);
    }

    // ── Globe ───────────────────────────────────────────────────────────────

    private static double[] vec(double lat, double lng) {
        double p = Math.toRadians(lat), l = Math.toRadians(lng);
        return new double[]{Math.cos(p) * Math.cos(l), Math.cos(p) * Math.sin(l), Math.sin(p)};
    }

    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double[] norm(double[] a) {
        double n = Math.sqrt(dot(a, a));
        return n < 1e-9 ? a : new double[]{a[0] / n, a[1] / n, a[2] / n};
    }

    // Orthographic basis around the globe's centre.
    private double[] gC = vec(MAKKAH_LAT, MAKKAH_LNG), gE = {0, 1, 0}, gN = {0, 0, 1};

    private void basis(double lat, double lng) {
        double p = Math.toRadians(lat), l = Math.toRadians(lng);
        gC = vec(lat, lng);
        gE = new double[]{-Math.sin(l), Math.cos(l), 0};
        gN = new double[]{-Math.sin(p) * Math.cos(l), -Math.sin(p) * Math.sin(l), Math.cos(p)};
    }

    /** Projects a unit vector: {x, y, visible(1/0)} in px. */
    private float[] proj(double[] v) {
        float x = (float) (gx + gr * dot(v, gE));
        float y = (float) (gy - gr * dot(v, gN));
        return new float[]{mx(x), y, dot(v, gC) >= 0 ? 1f : 0f};
    }

    private void project() {
        projected = true;
        Data d = data;
        if (d == null) return;
        if (d.hasPlace) basis(d.lat, d.lng); else basis(MAKKAH_LAT, MAKKAH_LNG);
        double[] sun = vec(d.sunLat, d.sunLng);

        float[] ld = new float[LAND_N * 2], lk = new float[LAND_N * 2], ln = new float[LAND_N * 2];
        float[] sd = new float[3600], sn = new float[3600];
        int a = 0, b = 0, cc = 0, e = 0, f = 0;
        for (int row = 0; row < ROWS; row++) {
            double lat = 90 - STEP / 2 - row * STEP;
            for (int col = 0; col < COLS; col++) {
                boolean land = isLand(row, col);
                boolean sea = !land && row % 2 == 0 && col % 2 == 0;
                if (!land && !sea) continue;
                double lng = -180 + STEP / 2 + col * STEP;
                double[] v = vec(lat, lng);
                if (dot(v, gC) < 0.02) continue;           // far side (and the very rim)
                float x = mx((float) (gx + gr * dot(v, gE)));
                float y = (float) (gy - gr * dot(v, gN));
                double k = dot(v, sun);                     // > 0 lit, < 0 night
                if (land) {
                    if (k > 0.10) { ld[a++] = x; ld[a++] = y; }
                    else if (k > -0.10) { lk[b++] = x; lk[b++] = y; }
                    else { ln[cc++] = x; ln[cc++] = y; }
                } else if (k > 0) {
                    if (e < sd.length) { sd[e++] = x; sd[e++] = y; }
                } else if (f < sn.length) { sn[f++] = x; sn[f++] = y; }
            }
        }
        landDay = ld; nLandDay = a; landDusk = lk; nLandDusk = b; landNight = ln; nLandNight = cc;
        seaDay = sd; nSeaDay = e; seaNight = sn; nSeaNight = f;
    }

    private void drawGlobe(Canvas c) {
        Data d = data;
        float cx = mx(gx);

        // Rim + ocean.
        fill.setShader(null);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(ColorUtils.blendARGB(cPanel, cTrack, 0.35f));
        c.drawCircle(cx, gy, gr, fill);
        stroke.setPathEffect(null);
        stroke.setStrokeWidth(1.2f * dp);
        stroke.setColor(ColorUtils.setAlphaComponent(cGreen, 60));
        c.drawCircle(cx, gy, gr + 3 * dp, stroke);

        if (d == null) { drawGlobeLabel(c); return; }
        if (!projected) project();

        // Daylight glow, centred where the sun is overhead (or on the rim towards it).
        double[] sunV = vec(d.sunLat, d.sunLng);
        float[] sp = proj(sunV);
        float[] sunAt = sp[2] > 0 ? sp : rim(sp, 0f);
        c.save();
        path.reset();
        path.addCircle(cx, gy, gr, Path.Direction.CW);
        c.clipPath(path);
        fill.setShader(new RadialGradient(sunAt[0], sunAt[1], gr * 1.35f,
                ColorUtils.setAlphaComponent(cSun, 70), ColorUtils.setAlphaComponent(cSun, 0),
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, gy, gr, fill);
        fill.setShader(null);

        float land = 1.9f * dp, sea = 1.1f * dp;
        dots.setStrokeWidth(sea);
        dots.setColor(cSeaNight);
        c.drawPoints(seaNight, 0, nSeaNight, dots);
        dots.setColor(cSeaDay);
        c.drawPoints(seaDay, 0, nSeaDay, dots);
        dots.setStrokeWidth(land);
        dots.setColor(cLandNight);
        c.drawPoints(landNight, 0, nLandNight, dots);
        dots.setColor(ColorUtils.blendARGB(cLandNight, cLandDay, 0.5f));
        c.drawPoints(landDusk, 0, nLandDusk, dots);
        dots.setColor(cLandDay);
        c.drawPoints(landDay, 0, nLandDay, dots);

        // The day/night line: the great circle 90° from the sun.
        double[] u = norm(cross(sunV, Math.abs(sunV[2]) > 0.99 ? new double[]{1, 0, 0} : new double[]{0, 0, 1}));
        double[] w = cross(sunV, u);
        greatCircle(c, u, w, 0, Math.PI * 2, ColorUtils.setAlphaComponent(cSun, 150), 1.1f * dp, null);
        c.restore();

        // Qibla: your place to Makkah along the great circle.
        double[] m = vec(MAKKAH_LAT, MAKKAH_LNG);
        if (d.hasPlace) {
            double[] me = vec(d.lat, d.lng);
            double ang = Math.acos(Math.max(-1, Math.min(1, dot(me, m))));
            if (ang > 0.002) {
                double[] axis = norm(cross(me, m));
                double[] perp = cross(axis, me);               // me→m direction
                greatCircle(c, me, perp, 0, ang, cSun, 1.3f * dp,
                        new DashPathEffect(new float[]{3 * dp, 3 * dp}, 0));
            }
        }
        float[] mk = proj(m);
        if (mk[2] > 0) {
            float s = 3.2f * dp;
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(cText);
            rect.set(mk[0] - s, mk[1] - s, mk[0] + s, mk[1] + s);
            c.drawRoundRect(rect, dp, dp, fill);
            fill.setColor(cSun);
            c.drawRect(mk[0] - s, mk[1] - s * 0.45f, mk[0] + s, mk[1] - s * 0.15f, fill);
        }

        // You.
        if (d.hasPlace) {
            float[] me = proj(vec(d.lat, d.lng));
            fill.setColor(ColorUtils.setAlphaComponent(cGreen, 70));
            c.drawCircle(me[0], me[1], 6.5f * dp, fill);
            fill.setColor(cPanel);
            c.drawCircle(me[0], me[1], 3.6f * dp, fill);
            fill.setColor(cGreen);
            c.drawCircle(me[0], me[1], 2.6f * dp, fill);
        }

        // By day the sun over the Earth, by night the moon (on the rim, dimmed, over the far side).
        if (d.day) {
            float[] sAt = sp[2] > 0 ? sp : rim(sp, 8 * dp);
            drawSun(c, sAt[0], sAt[1], 4.2f * dp, sp[2] > 0 ? 255 : 120);
        } else {
            float[] mp = proj(vec(d.moonLat, d.moonLng));
            float[] mAt = mp[2] > 0 ? mp : rim(mp, 8 * dp);
            drawMoon(c, mAt[0], mAt[1], 3.8f * dp, d.moonLit, d.waxing, mp[2] > 0 ? 255 : 120);
        }

        drawGlobeLabel(c);
    }

    private void drawGlobeLabel(Canvas c) {
        text.setTypeface(Typeface.DEFAULT);
        text.setColor(cMuted);
        text.setTextAlign(Paint.Align.CENTER);
        float ts = text.getTextSize();
        text.setTextSize(ts * 0.9f);
        c.drawText(getContext().getString(R.string.nz_live_daylight), mx(gx), gy + gr + 18 * dp, text);
        text.setTextSize(ts);
    }

    /** A point pushed out to just past the globe's rim, in the direction of a projected point. */
    private float[] rim(float[] p, float out) {
        float dx = p[0] - mx(gx), dy = p[1] - gy;
        float n = (float) Math.hypot(dx, dy);
        if (n < 1e-3f) { dx = 0; dy = -1; n = 1; }
        return new float[]{mx(gx) + dx / n * (gr + out), gy + dy / n * (gr + out), 1f};
    }

    /** Draws the visible part of the circle a·cos t + b·sin t for t in [from, to]. */
    private void greatCircle(Canvas c, double[] a, double[] b, double from, double to, int color,
                             float width, @Nullable DashPathEffect dash) {
        path.reset();
        boolean pen = false;
        int steps = Math.max(8, (int) ((to - from) / (Math.PI * 2) * 120));
        for (int i = 0; i <= steps; i++) {
            double t = from + (to - from) * i / steps;
            double[] v = {a[0] * Math.cos(t) + b[0] * Math.sin(t),
                    a[1] * Math.cos(t) + b[1] * Math.sin(t),
                    a[2] * Math.cos(t) + b[2] * Math.sin(t)};
            float[] p = proj(v);
            if (p[2] == 0) { pen = false; continue; }
            if (pen) path.lineTo(p[0], p[1]); else path.moveTo(p[0], p[1]);
            pen = true;
        }
        stroke.setColor(color);
        stroke.setStrokeWidth(width);
        stroke.setPathEffect(dash);
        c.drawPath(path, stroke);
        stroke.setPathEffect(null);
    }

    // ── Dial ────────────────────────────────────────────────────────────────

    /** Angle (degrees, screen) for u: midnight at the bottom of the arc, noon at its tip. */
    private float angle(float u) { return 180f - ARC_HALF + u * 2f * ARC_HALF; }

    private float[] at(float r, float u) {
        double a = Math.toRadians(angle(u));
        return new float[]{mx((float) (dcx + r * Math.cos(a))), (float) (dcy + r * Math.sin(a))};
    }

    private void arc(Canvas c, float r, float u0, float u1) {
        rect.set(mx(dcx) - r, dcy - r, mx(dcx) + r, dcy + r);
        float a0 = angle(u0), sweep = (u1 - u0) * 2f * ARC_HALF;
        if (rtl()) { a0 = 180f - a0; sweep = -sweep; }
        c.drawArc(rect, a0, sweep, false, stroke);
    }

    private void drawDial(Canvas c) {
        Data d = data;

        // Hour ticks outside the arc; the quarter-days a little longer.
        stroke.setPathEffect(null);
        for (int h = 0; h <= 24; h++) {
            float u = h / 24f, len = h % 6 == 0 ? 6 * dp : 3 * dp;
            float[] p0 = at(dr + 4 * dp, u), p1 = at(dr + 4 * dp + len, u);
            stroke.setColor(h % 6 == 0 ? cMuted : cTrack);
            stroke.setStrokeWidth(h % 6 == 0 ? 1.2f * dp : dp);
            c.drawLine(p0[0], p0[1], p1[0], p1[1], stroke);
        }

        // Tracks.
        stroke.setColor(cTrack);
        stroke.setStrokeWidth(2f * dp);
        arc(c, dr, 0f, 1f);

        if (d == null) return;

        // Daylight on the outer track.
        if (d.sunriseU >= 0 && d.sunsetU > d.sunriseU) {
            stroke.setColor(cSun);
            stroke.setStrokeWidth(3.2f * dp);
            arc(c, dr, d.sunriseU, d.sunsetU);
        }

        drawPrayers(c, d);

        // Now: the sun by day, the moon by night, on the ring.
        if (d.nowU >= 0) {
            float[] p = at(dr, d.nowU);
            if (d.day) drawSun(c, p[0], p[1], 5.2f * dp, 255);
            else drawMoon(c, p[0], p[1], 5f * dp, d.moonLit, d.waxing, 255);
        }
    }

    private void drawPrayers(Canvas c, Data d) {
        if (d.prayerU == null || d.prayerNames == null) return;
        int n = d.prayerU.length;
        float[] px = new float[n], py = new float[n], ly = new float[n];
        for (int i = 0; i < n; i++) {
            if (d.prayerU[i] < 0) { px[i] = Float.NaN; continue; }
            float[] p = at(dr, d.prayerU[i]);
            px[i] = p[0]; py[i] = p[1]; ly[i] = p[1];
        }
        // Keep labels apart: walk bottom→top (prayers run upward), then clamp.
        float gap = text.getTextSize() * 1.15f;
        for (int i = 1; i < n; i++) {
            if (Float.isNaN(px[i])) continue;
            for (int j = i - 1; j >= 0; j--) {
                if (Float.isNaN(px[j])) continue;
                if (ly[j] - ly[i] < gap) ly[i] = ly[j] - gap;
                break;
            }
        }
        float minY = text.getTextSize();
        for (int i = n - 1; i >= 0; i--) {              // push back down if Isha ran off the top
            if (Float.isNaN(px[i])) continue;
            if (ly[i] < minY) ly[i] = minY;
            for (int j = i - 1; j >= 0; j--) {
                if (Float.isNaN(px[j])) continue;
                if (ly[j] - ly[i] < gap) ly[j] = ly[i] + gap;
                break;
            }
        }

        float globeEdge = mx(gx) + (rtl() ? -1 : 1) * (gr + 8 * dp);
        for (int i = 0; i < n; i++) {
            if (Float.isNaN(px[i])) continue;
            boolean next = i == d.next;
            boolean past = !next && d.nowU >= 0 && d.prayerU[i] < d.nowU;
            fill.setStyle(Paint.Style.FILL);
            if (next) {
                fill.setColor(ColorUtils.setAlphaComponent(cGreen, 60));
                c.drawCircle(px[i], py[i], 7.5f * dp, fill);
                fill.setColor(cGreen);
                c.drawCircle(px[i], py[i], 3.8f * dp, fill);
            } else {
                fill.setColor(cPanel);
                c.drawCircle(px[i], py[i], 3.4f * dp, fill);
                stroke.setColor(past ? cTrack : cMuted);
                stroke.setStrokeWidth(1.5f * dp);
                c.drawCircle(px[i], py[i], 3.4f * dp, stroke);
            }

            String label = d.prayerNames[i];
            if (next && d.prayerTimes != null && d.prayerTimes[i] != null) label += "  " + d.prayerTimes[i];
            text.setTypeface(next ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            text.setColor(next ? cGreen : past ? cMuted : cText);
            text.setTextAlign(rtl() ? Paint.Align.LEFT : Paint.Align.RIGHT);
            float tx = px[i] + (rtl() ? 1 : -1) * 11 * dp;
            // Too wide for the room left of the dial? Drop the time rather than run into the globe.
            float room = rtl() ? globeEdge - tx : tx - globeEdge;
            if (text.measureText(label) > room) label = d.prayerNames[i];
            c.drawText(label, tx, ly[i] + text.getTextSize() * 0.35f, text);
        }
    }

    // ── Bodies ──────────────────────────────────────────────────────────────

    private void drawSun(Canvas c, float x, float y, float r, int alpha) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(ColorUtils.setAlphaComponent(cSun, alpha * 55 / 255));
        c.drawCircle(x, y, r * 2f, fill);
        fill.setColor(ColorUtils.setAlphaComponent(cSun, alpha));
        c.drawCircle(x, y, r, fill);
        stroke.setColor(ColorUtils.setAlphaComponent(cSun, alpha));
        stroke.setStrokeWidth(1.3f * dp);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            c.drawLine(x + ca * r * 1.4f, y + sa * r * 1.4f, x + ca * r * 1.85f, y + sa * r * 1.85f, stroke);
        }
    }

    /** The moon in its real phase: lit on the right while waxing (as seen from the north). */
    private void drawMoon(Canvas c, float x, float y, float r, float lit, boolean waxing, int alpha) {
        int moon = ColorUtils.blendARGB(cText, cSun, 0.12f);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(ColorUtils.setAlphaComponent(moon, alpha * 40 / 255));
        c.drawCircle(x, y, r * 2f, fill);
        fill.setColor(ColorUtils.setAlphaComponent(cTrack, alpha));
        c.drawCircle(x, y, r, fill);

        lit = Math.max(0f, Math.min(1f, lit));
        if (lit < 0.02f) return;
        float sign = waxing ^ rtl() ? 1f : -1f;
        float e = r * (1f - 2f * lit);
        path.reset();
        rect.set(x - r, y - r, x + r, y + r);
        path.arcTo(rect, -90f, 180f * sign, true);
        float ew = Math.max(Math.abs(e), 0.01f);
        rect.set(x - ew, y - r, x + ew, y + r);
        path.arcTo(rect, 90f, (e > 0 ? -180f : 180f) * sign, false);
        path.close();
        fill.setColor(ColorUtils.setAlphaComponent(moon, alpha));
        c.drawPath(path, fill);
    }

    // ── Land mask: 3° cells, 120 × 60, row 0 at 90°N, one bit per cell ──────

    private static final int COLS = 120, ROWS = 60;
    private static final double STEP = 3;
    private static final byte[] LAND = Base64.decode(
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAP4f+AAAAAAAAAAAAAAAD////ABwAAAYAAAAAAADD8P/+AAAAAAHwAAAAAAeu+B/+AAAAgH/9BAAAeAXz/g/8AAcAD/////Ax////54/gAB/z///////I////wweBgDv////////B///+DAMAAPf///////8AYP/+D4AACLP/////+BAAAD//z8AACFf/////8DAAAB///+AAFf//////+CAAAA///9AAB////////AAAAAf//4AAB///////8AAAAAf//gAAH/8f////5AAAAAf//AAAHh//////gAAAAAf/+AAAHAX////8iAAAAAP/8AAAD8A////8sAAAAAH/4AAAH/Z////8AAAAAAD8IAAAP//9///+AAAAAAC8AAAAf//+f//8AAAAAAAYEAAA///fx//4AAAAAAAcggAAf///g+fgAAAAAAAHgAAA///vA4PCAAAAAAAAwAAA///8AYHCAAAAAAAAR4AAf//+AYBAAAAAAAAAD8AAP//+AAEBAAAAAAAAD/gAEP/8AAMMAAAAAAAAH/gAAH/4AAG4AAAAAAAAH/4AAH/wAAG6IAAAAAAAH//AAD/gAACAHAAAAAAAH//AAD/gAAAgDgAAAAAAD//AAD/wAAAAAAAAAAAAD/+AAD/yAAAAdAAAAAAAB/+AAD/mAAAB9gAAAAAAAf+AAD/EAAAD/gAAAAAAAf8AAB/MAAAP/wAAAAAAA/wAAB+AAAAP/4AAAAAAA/wAAB+AAAAP/4AAAAAAA/gAAA8AAAAP/4AAAAAAA/AAAAgAAAAEHwAAAAAAB+AAAAAAAAAABwCAAAAAB4AAAAAAAAAAAACAAAAAB4AAAAAAAAAAAAMAAAAABwAAAAAAAAAAAAIAAAAABgAAAAAAAAAAAAAAAAAABgAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAYAAAAAH4H///AAAAAAAA8AAAPn/+/////gAAAAH38AA//////////wAB////gAP//////////gAH///+AYf//////////AAP////5////////////w////////////////////////////////////////", Base64.DEFAULT);
    private static final int LAND_N;

    static {
        int n = 0;
        for (int i = 0; i < COLS * ROWS; i++) if ((LAND[i >> 3] & (0x80 >> (i & 7))) != 0) n++;
        LAND_N = n;
    }

    private static boolean isLand(int row, int col) {
        int i = row * COLS + col;
        return (LAND[i >> 3] & (0x80 >> (i & 7))) != 0;
    }
}
