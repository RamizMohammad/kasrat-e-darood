package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.LruCache;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.AvatarSpec.Part;

/**
 * Draws an {@link AvatarSpec}: a flat, friendly person in Islamic dress, in front of an arch,
 * stars, a crescent or a mosque.
 * All geometry lives in a 100 × 100 box and is scaled, so it's crisp at 28 dp and at 180 dp.
 * Bitmaps are cached by (spec, size).
 */
public final class AvatarRenderer {

    // ── Palettes (index = option number; keep counts in sync with AvatarSpec.Part) ──

    public static final int[] SKIN = {
            0xFFFFE0C7, 0xFFF6CBA5, 0xFFE8B184, 0xFFD39A68, 0xFFB57A4E, 0xFF94603B, 0xFF6F452A, 0xFF4E301E};
    /** Beard and brows; the last one is henna. */
    public static final int[] HAIR = {
            0xFF1E1B1A, 0xFF3B2A20, 0xFF6B4423, 0xFFA5652D, 0xFFD9B26F, 0xFFEDE6D8, 0xFF9C9AA0, 0xFFB4532A};
    /** Caps, turbans, scarves. On the ghutra it is the colour of the checks. */
    public static final int[] HEAD = {
            0xFFFAFAF7, 0xFFEBDDC0, 0xFF24232B, 0xFF0B6B50, 0xFF24406B,
            0xFF8C2438, 0xFF6B7440, 0xFFC98A9B, 0xFF8D93A0, 0xFFB98A2E};
    public static final int[] OUTFIT = {
            0xFFF4F2EC, 0xFF8FB39A, 0xFF7A3B34, 0xFF6C4F8C, 0xFF2F4A6D,
            0xFF2A2832, 0xFFE3D3B4, 0xFF1F7A74, 0xFFC98A9B, 0xFFB98A2E};

    private static final int INK = 0xFF1B1A20;
    private static final int LIP = 0xFF9E3B3B;
    private static final int GOLD = 0xFFD9A928;

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(6 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    private AvatarRenderer() { }

    /** Square bitmap of the avatar (backdrop included; callers clip it to a circle). */
    @NonNull
    public static Bitmap bitmap(@NonNull AvatarSpec spec, int px) {
        px = Math.max(16, px);
        String key = spec.encode() + "@" + px;
        Bitmap cached = CACHE.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.scale(px / 100f, px / 100f);
        new Painter(spec).draw(c);
        CACHE.put(key, bmp);
        return bmp;
    }

    /** An eight-pointed star (two squares) around (x, y), as an outline to stroke or fill. */
    @NonNull
    static Path star8(float x, float y, float r) {
        Path p = new Path();
        float in = r * 0.765f;                                             // where the two squares cross
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * i / 8 - Math.PI / 2;
            float d = i % 2 == 0 ? r : in;
            float px = x + (float) Math.cos(a) * d, py = y + (float) Math.sin(a) * d;
            if (i == 0) p.moveTo(px, py);
            else p.lineTo(px, py);
        }
        p.close();
        return p;
    }

    // ── The drawing ──────────────────────────────────────────────────────────

    private static final class Painter {
        final AvatarSpec s;
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int skin, skinShade, hair, cloth, fold, outfit, head;
        final boolean sister, face;

        Painter(AvatarSpec s) {
            this.s = s;
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            skin = SKIN[s.get(Part.SKIN)];
            skinShade = ColorUtils.blendARGB(skin, Color.BLACK, 0.14f);
            sister = s.sister();
            face = !s.faceless();
            hair = HAIR[sister ? 1 : s.get(Part.HAIR_COLOR)];
            cloth = HEAD[s.get(Part.HEAD_COLOR)];
            fold = shade(cloth);
            outfit = OUTFIT[s.get(Part.OUTFIT)];
            head = s.get(Part.HEAD);
        }

        /** Folds and seams: darker, or lighter on dark cloth. */
        static int shade(int colour) {
            return ColorUtils.calculateLuminance(colour) < 0.05
                    ? ColorUtils.blendARGB(colour, Color.WHITE, 0.2f) : ColorUtils.blendARGB(colour, Color.BLACK, 0.16f);
        }

        void draw(Canvas c) {
            backdrop(c);
            pattern(c);
            int save = c.save();
            c.scale(1.12f, 1.12f, 50f, 58f);                               // fill the circle like a portrait
            body(c);
            if (head == AvatarSpec.GHUTRA) ghutraBack(c);
            if (!sister && head != AvatarSpec.GHUTRA) {
                fill(skinShade);
                c.drawCircle(29.5f, 50f, 4.6f, fill);
                c.drawCircle(70.5f, 50f, 4.6f, fill);
            }
            fill(skin);
            c.drawOval(new RectF(29f, 23f, 71f, 72f), fill);
            if (face) blush(c);
            if (!sister) beard(c);
            if (face) {
                nose(c);
                mouth(c);
                eyes(c);
                brows(c);
            }
            if (sister) scarf(c);
            else if (head == AvatarSpec.GHUTRA) ghutraFront(c);
            else if (head == AvatarSpec.TURBAN || head == AvatarSpec.TURBAN_TAIL) turban(c);
            else cap(c);
            if (face) glasses(c);
            c.restoreToCount(save);
        }

        void fill(@ColorInt int color) {
            fill.setShader(null);
            fill.setColor(color);
        }

        void stroke(@ColorInt int color, float width) {
            stroke.setColor(color);
            stroke.setStrokeWidth(width);
        }

        void line(Canvas c, float x0, float y0, float x1, float y1, float x2, float y2) {
            Path p = new Path();
            p.moveTo(x0, y0);
            p.quadTo(x1, y1, x2, y2);
            c.drawPath(p, stroke);
        }

        // ── Behind the person ────────────────────────────────────────────────

        void backdrop(Canvas c) {
            Aura a = Aura.values()[s.get(Part.BACKDROP) % Aura.values().length];
            fill.setShader(new RadialGradient(50 + a.focusX * 50, 50 + a.focusY * 50, 62,
                    new int[]{a.glow, a.mid, a.base}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 100, 100, fill);
            fill.setShader(null);
        }

        void pattern(Canvas c) {
            int light = ColorUtils.setAlphaComponent(Color.WHITE, 60), clear = ColorUtils.setAlphaComponent(Color.WHITE, 120);
            switch (s.get(Part.PATTERN)) {
                case 1:                                                     // mihrab
                    fill(light);
                    c.drawPath(arch(0), fill);
                    stroke(clear, 1.1f);
                    c.drawPath(arch(4), stroke);
                    break;
                case 2:                                                     // eight-pointed stars
                    stroke(clear, 1f);
                    float[][] at = {{17, 27, 8}, {83, 27, 8}, {10, 52, 6.5f}, {90, 52, 6.5f}, {33, 9, 5.5f}, {67, 9, 5.5f}, {50, 4, 4}};
                    for (float[] p : at) {
                        c.drawPath(star8(p[0], p[1], p[2]), stroke);
                        c.drawPath(star8(p[0], p[1], p[2] * 0.45f), stroke);
                    }
                    break;
                case 3: {                                                   // crescent and star
                    fill(0xFFFFE7A8);
                    Path moon = new Path();
                    moon.moveTo(86.5f, 21.5f);
                    moon.cubicTo(78f, 17.5f, 70.5f, 24f, 73f, 32f);
                    moon.cubicTo(75f, 38.5f, 83f, 40.5f, 88f, 36f);
                    moon.cubicTo(82.5f, 36.5f, 78.5f, 33f, 78.5f, 28.5f);
                    moon.cubicTo(78.5f, 24.5f, 82f, 21.5f, 86.5f, 21.5f);
                    moon.close();
                    c.drawPath(moon, fill);
                    c.drawPath(star8(87f, 28.5f, 2.8f), fill);
                    c.drawPath(star8(15f, 35f, 2.6f), fill);
                    c.drawPath(star8(25f, 20f, 1.8f), fill);
                    c.drawPath(star8(9f, 52f, 1.6f), fill);
                    break;
                }
                case 4: {                                                   // mosque
                    fill(ColorUtils.setAlphaComponent(Color.WHITE, 90));
                    Path m = new Path();
                    dome(m, 21, 62, 11);
                    dome(m, 79, 62, 11);
                    dome(m, 50, 34, 27);
                    c.drawPath(m, fill);
                    c.drawRect(8f, 62f, 92f, 100f, fill);
                    for (float x : new float[]{6.5f, 93.5f}) {
                        c.drawRect(x - 2.2f, 40f, x + 2.2f, 100f, fill);
                        Path tip = new Path();
                        tip.moveTo(x - 3f, 40f);
                        tip.lineTo(x, 31f);
                        tip.lineTo(x + 3f, 40f);
                        tip.close();
                        c.drawPath(tip, fill);
                    }
                    break;
                }
                default: break;
            }
        }

        /** {@code in}: that much inside the outer arch. */
        Path arch(float in) {
            Path p = new Path();
            p.moveTo(12 + in, 101);
            p.lineTo(12 + in, 47);
            p.cubicTo(12 + in, 28 + in * 0.5f, 36, 18 + in, 50, 4 + in * 1.6f);
            p.cubicTo(64, 18 + in, 88 - in, 28 + in * 0.5f, 88 - in, 47);
            p.lineTo(88 - in, 101);
            p.close();
            return p;
        }

        void dome(Path p, float x, float base, float r) {
            p.moveTo(x - r, base);
            p.cubicTo(x - r * 1.15f, base - r * 0.75f, x - r * 0.35f, base - r * 0.95f, x, base - r * 1.5f);
            p.cubicTo(x + r * 0.35f, base - r * 0.95f, x + r * 1.15f, base - r * 0.75f, x + r, base);
            p.close();
        }

        // ── Clothes ──────────────────────────────────────────────────────────

        void body(Canvas c) {
            int seam = shade(outfit);
            fill(skinShade);
            c.drawRect(43.5f, 62f, 56.5f, 82f, fill);                        // neck
            fill(outfit);
            Path p = new Path();
            p.moveTo(12, 101);
            p.cubicTo(12, 85, 28, 77, 50, 77);
            p.cubicTo(72, 77, 88, 85, 88, 101);
            p.close();
            c.drawPath(p, fill);
            stroke(seam, 1.1f);                                             // sleeves
            line(c, 24f, 101f, 23f, 92f, 25.5f, 87f);
            line(c, 76f, 101f, 77f, 92f, 74.5f, 87f);
            if (sister) return;                                             // under the scarf
            // Kurta or thobe: a standing collar, and buttons down the front.
            fill(outfit);
            c.drawRoundRect(new RectF(41.5f, 73.5f, 58.5f, 80.5f), 3f, 3f, fill);
            stroke(seam, 1.1f);
            c.drawRoundRect(new RectF(41.5f, 73.5f, 58.5f, 80.5f), 3f, 3f, stroke);
            c.drawLine(47.2f, 80.5f, 47.2f, 101f, stroke);
            c.drawLine(52.8f, 80.5f, 52.8f, 101f, stroke);
            fill(seam);
            c.drawCircle(50f, 77f, 0.9f, fill);
            c.drawCircle(50f, 85f, 0.9f, fill);
            c.drawCircle(50f, 91.5f, 0.9f, fill);
        }

        void blush(Canvas c) {
            fill(ColorUtils.setAlphaComponent(0xFFFF7A8A, s.get(Part.SKIN) >= 4 ? 30 : 44));
            c.drawCircle(37.5f, 59f, 3.6f, fill);
            c.drawCircle(62.5f, 59f, 3.6f, fill);
        }

        void nose(Canvas c) {
            stroke(skinShade, 1.4f);
            line(c, 48.4f, 57.2f, 50f, 59.2f, 51.6f, 57.2f);
        }

        // ── Eyes / brows / mouth ─────────────────────────────────────────────

        void eyes(Canvas c) {
            switch (s.get(Part.EYES)) {
                case 1: roundEye(c, 41); roundEye(c, 59); break;
                case 2: happyEye(c, 41); happyEye(c, 59); break;
                case 3: loweredEye(c, 41); loweredEye(c, 59); break;
                case 4: lashEye(c, 41, -1); lashEye(c, 59, 1); break;
                default: dotEye(c, 41, 2.7f); dotEye(c, 59, 2.7f); break;
            }
        }

        void dotEye(Canvas c, float x, float r) {
            fill(INK);
            c.drawCircle(x, 50.5f, r, fill);
            fill(Color.WHITE);
            c.drawCircle(x + r * 0.35f, 50.5f - r * 0.4f, r * 0.33f, fill);
        }

        void roundEye(Canvas c, float x) {
            fill(Color.WHITE);
            c.drawOval(new RectF(x - 4.4f, 46f, x + 4.4f, 55f), fill);
            dotEye(c, x, 2.5f);
        }

        void happyEye(Canvas c, float x) {
            stroke(INK, 1.9f);
            line(c, x - 3.6f, 51.5f, x, 47f, x + 3.6f, 51.5f);
        }

        void loweredEye(Canvas c, float x) {
            stroke(INK, 1.8f);
            line(c, x - 3.6f, 50.5f, x, 53.5f, x + 3.6f, 50.5f);
        }

        void lashEye(Canvas c, float x, int side) {
            dotEye(c, x, 2.9f);
            stroke(INK, 1.3f);
            float ox = x + side * 2.6f;
            c.drawLine(ox, 48.6f, ox + side * 2.2f, 46.6f, stroke);
            c.drawLine(ox - side * 0.6f, 47.6f, ox + side * 0.6f, 45.4f, stroke);
        }

        void brows(Canvas c) {
            int style = s.get(Part.BROWS);
            stroke(ColorUtils.blendARGB(hair, INK, 0.35f), style == 1 ? 2.7f : 1.7f);
            float y = style == 2 ? 41.8f : 43.5f;
            float lift = style == 2 ? 3.2f : 2.2f;
            line(c, 37f, y, 41f, y - lift, 45f, y);
            line(c, 55f, y, 59f, y - lift, 63f, y);
        }

        void mouth(Canvas c) {
            if (head == AvatarSpec.NIQAB) return;
            boolean bearded = !sister && s.get(Part.BEARD) >= 2;
            // On a beard a dark line would not show.
            stroke(bearded ? ColorUtils.blendARGB(LIP, 0xFFFFC9B8, 0.62f) : INK, bearded ? 2.1f : 1.8f);
            switch (s.get(Part.MOUTH)) {
                case 1: {                                                   // broad smile
                    Path p = new Path();
                    p.moveTo(43.5f, 62f);
                    p.quadTo(50f, 71f, 56.5f, 62f);
                    p.close();
                    fill(LIP);
                    c.drawPath(p, fill);
                    fill(Color.WHITE);
                    c.drawRect(45.4f, 62f, 54.6f, 63.9f, fill);
                    break;
                }
                case 2: c.drawLine(45.8f, 64.4f, 54.2f, 64.4f, stroke); break;    // calm
                case 3: line(c, 46.2f, 63.6f, 50f, 66.4f, 53.8f, 63.6f); break;   // small smile
                default: line(c, 44.2f, 62.6f, 50f, 68.2f, 55.8f, 62.6f); break;  // smile
            }
        }

        // ── Beard ────────────────────────────────────────────────────────────

        void beard(Canvas c) {
            int style = s.get(Part.BEARD);
            if (style == 0) return;
            fill(style == 1 ? ColorUtils.blendARGB(skin, hair, 0.78f) : hair);
            Path p = new Path();
            if (style == 1) {                                               // short, along the jaw
                p.moveTo(29.2f, 49);
                p.cubicTo(29.5f, 70, 40, 73.6f, 50, 73.6f);
                p.cubicTo(60, 73.6f, 70.5f, 70, 70.8f, 49);
                p.cubicTo(68.5f, 60, 62, 66, 57, 67.6f);
                p.quadTo(50, 70, 43, 67.6f);
                p.cubicTo(38, 66, 31.5f, 60, 29.2f, 49);
            } else {
                float down = style == 3 ? 91f : 79f, wide = style == 3 ? 12f : 10f;
                p.moveTo(29, 49);
                p.cubicTo(28.3f, 72, 50 - wide - 3, down, 50, down);
                p.cubicTo(50 + wide + 3, down, 71.7f, 72, 71, 49);
                p.cubicTo(69, 58, 65, 62, 61, 63);
                p.cubicTo(57, 60.5f, 43, 60.5f, 39, 63);
                p.cubicTo(35, 62, 31, 58, 29, 49);
            }
            p.close();
            c.drawPath(p, fill);
            if (style == 3) {                                               // a few strands
                stroke(shade(hair), 0.9f);
                line(c, 44f, 73f, 44.5f, 80f, 46.5f, 85.5f);
                line(c, 50f, 73f, 50f, 80f, 50f, 87.5f);
                line(c, 56f, 73f, 55.5f, 80f, 53.5f, 85.5f);
            }
        }

        // ── Caps ─────────────────────────────────────────────────────────────

        /** 0 plain taqiyah, 1 embroidered, 2 tall topi. */
        void cap(Canvas c) {
            fill(hair);                                                     // short hair at the sides
            for (int side = -1; side <= 1; side += 2) {
                Path h = new Path();
                h.moveTo(50 + side * 21.8f, 33);
                h.lineTo(50 + side * 17.5f, 34);
                h.quadTo(50 + side * 19.2f, 41, 50 + side * 19.6f, 48.5f);
                h.lineTo(50 + side * 21.4f, 48.5f);
                h.quadTo(50 + side * 23f, 41, 50 + side * 21.8f, 33);
                h.close();
                c.drawPath(h, fill);
            }
            Path p = new Path();
            if (head == 2) {
                p.moveTo(27.6f, 38);
                p.lineTo(31, 14.5f);
                p.quadTo(50, 8.5f, 69, 14.5f);
                p.lineTo(72.4f, 38);
            } else {
                p.moveTo(27.4f, 38);
                p.cubicTo(27, 19, 36, 12.5f, 50, 12.5f);
                p.cubicTo(64, 12.5f, 73, 19, 72.6f, 38);
            }
            p.quadTo(50, 30.5f, 27.4f, 38);
            p.close();
            fill(cloth);
            c.drawPath(p, fill);
            stroke(fold, 1.1f);
            if (head == 2) {
                line(c, 31.4f, 17f, 50f, 22.5f, 68.6f, 17f);                // the crease on top
                line(c, 28.6f, 32.5f, 50f, 25f, 71.4f, 32.5f);
                return;
            }
            line(c, 28f, 31.5f, 50f, 24f, 72f, 31.5f);
            if (head == 0) {
                line(c, 50f, 12.8f, 50f, 20f, 50f, 27.4f);
                line(c, 43f, 13.4f, 38f, 20f, 37.4f, 28.4f);
                line(c, 57f, 13.4f, 62f, 20f, 62.6f, 28.4f);
                return;
            }
            // Embroidery: stars on the band, small arches above it.
            int thread = s.get(Part.HEAD_COLOR) == 9 ? 0xFFFFF4D6 : GOLD;
            stroke(thread, 1.1f);
            line(c, 28f, 31.5f, 50f, 24f, 72f, 31.5f);
            line(c, 27.6f, 36.6f, 50f, 29.2f, 72.4f, 36.6f);
            fill(thread);
            for (int i = -3; i <= 3; i++) {
                float x = 50 + i * 6.4f, t = (x - 28) / 44f;
                float y = 34f - 2 * t * (1 - t) * 7.4f;
                c.drawPath(star8(x, y, 1.7f), fill);
            }
            for (int i = -3; i <= 3; i++) {
                float x = 50 + i * 5.8f, y = 25.2f + i * i * 0.42f;
                line(c, x - 2.9f, y, x, y - 5f, x + 2.9f, y);
            }
        }

        // ── Turban ───────────────────────────────────────────────────────────

        void turban(Canvas c) {
            boolean tail = head == AvatarSpec.TURBAN_TAIL;
            if (tail) {                                                     // hangs over the shoulder
                Path t = new Path();
                t.moveTo(68, 32);
                t.cubicTo(80, 42, 78, 60, 79, 84);
                t.quadTo(75, 87.5f, 70.5f, 85.5f);
                t.cubicTo(71.5f, 62, 73, 50, 66, 38);
                t.close();
                fill(fold);
                c.drawPath(t, fill);
                fill(ColorUtils.blendARGB(cloth, 0xFF24232B, s.get(Part.HEAD_COLOR) == 2 ? 0f : 0.2f));   // the cap it is wound on
                c.drawOval(new RectF(36, 9f, 64, 28), fill);
            }
            Path p = new Path();
            p.moveTo(25.5f, 38.5f);
            p.cubicTo(20, 23, 27, tail ? 14 : 9, tail ? 38 : 50, tail ? 15.5f : 7.5f);
            if (tail) p.quadTo(50, 20.5f, 62, 15.5f);
            p.cubicTo(73, tail ? 14 : 9, 80, 23, 74.5f, 38.5f);
            p.quadTo(50, 28.5f, 25.5f, 38.5f);
            p.close();
            fill(cloth);
            c.drawPath(p, fill);
            stroke(fold, 1.2f);
            line(c, 24.4f, 31.5f, 40f, 22f, 60f, 32f);
            line(c, 75.6f, 31.5f, 62f, 23f, 47f, 28.5f);
            line(c, 25.6f, 24f, 42f, 15f, 68f, 26.4f);
            line(c, 74.6f, 24f, 64f, 16.5f, 50f, 20f);
            if (!tail) {
                line(c, 32f, 15.6f, 44f, 9.5f, 60f, 17.6f);
                line(c, 68f, 15.6f, 60f, 11f, 52f, 13.4f);
            }
        }

        // ── Ghutra (keffiyeh) with its black cord ────────────────────────────

        void ghutraBack(Canvas c) {
            Path p = new Path();
            p.moveTo(50, 11.5f);
            p.cubicTo(28, 11.5f, 22, 26, 22.5f, 44);
            p.cubicTo(22, 62, 19, 74, 13, 90);
            p.quadTo(25, 97, 37, 91);
            p.cubicTo(38, 82, 41, 76, 43, 70);
            p.lineTo(57, 70);
            p.cubicTo(59, 76, 62, 82, 63, 91);
            p.quadTo(75, 97, 87, 90);
            p.cubicTo(81, 74, 78, 62, 77.5f, 44);
            p.cubicTo(78, 26, 72, 11.5f, 50, 11.5f);
            p.close();
            checked(c, p);
        }

        void ghutraFront(Canvas c) {
            Path p = new Path();
            p.moveTo(22.8f, 50);
            p.cubicTo(20.5f, 24, 30, 11.5f, 50, 11.5f);
            p.cubicTo(70, 11.5f, 79.5f, 24, 77.2f, 50);
            p.cubicTo(77, 60, 74, 66, 69, 72);
            p.cubicTo(71.5f, 58, 72, 47, 68, 38.5f);
            p.quadTo(50, 28.5f, 32, 38.5f);
            p.cubicTo(28, 47, 28.5f, 58, 31, 72);
            p.cubicTo(26, 66, 23, 60, 22.8f, 50);
            p.close();
            checked(c, p);
            stroke(0xFF17161C, 2.7f);
            line(c, 25.6f, 30f, 50f, 17.5f, 74.4f, 30f);
            line(c, 24.6f, 34f, 50f, 22f, 75.4f, 34f);
        }

        void checked(Canvas c, Path p) {
            int colour = s.get(Part.HEAD_COLOR);
            fill(colour == 0 || colour == 1 ? cloth : 0xFFFAFAF7);
            c.drawPath(p, fill);
            if (colour > 1) {
                int save = c.save();
                c.clipPath(p);
                stroke(ColorUtils.setAlphaComponent(cloth, 205), 1.15f);
                for (float k = -100; k <= 200; k += 4.6f) {
                    c.drawLine(k, 0, k + 100, 100, stroke);
                    c.drawLine(k, 100, k + 100, 0, stroke);
                }
                c.restoreToCount(save);
            }
            stroke(colour > 1 ? ColorUtils.setAlphaComponent(cloth, 230) : fold, 1f);
            c.drawPath(p, stroke);
        }

        // ── Hijab, khimar, niqab ─────────────────────────────────────────────

        void scarf(Canvas c) {
            boolean long_ = head == AvatarSpec.KHIMAR || head == AvatarSpec.NIQAB;
            Path p = new Path();
            p.setFillType(Path.FillType.EVEN_ODD);
            p.moveTo(50, 11);
            p.cubicTo(29, 11, 22, 27, 23, 46);
            if (long_) {
                p.cubicTo(23.5f, 62, 20, 72, 9, 101);
                p.lineTo(91, 101);
                p.cubicTo(80, 72, 76.5f, 62, 77, 46);
            } else {
                p.cubicTo(23.5f, 60, 26, 70, 19, 83);
                p.quadTo(32, 94, 50, 94);
                p.quadTo(68, 94, 81, 83);
                p.cubicTo(74, 70, 76.5f, 60, 77, 46);
            }
            p.cubicTo(78, 27, 71, 11, 50, 11);
            p.close();
            boolean niqab = head == AvatarSpec.NIQAB;
            if (niqab) p.addRoundRect(new RectF(32f, 39.5f, 68f, 56.5f), 8f, 8f, Path.Direction.CW);
            else p.addOval(new RectF(32.4f, 30.5f, 67.6f, 71.2f), Path.Direction.CW);
            fill(cloth);
            c.drawPath(p, fill);
            stroke(fold, 1.2f);
            if (niqab) {
                line(c, 25.2f, 38f, 50f, 32.5f, 74.8f, 38f);                // where the veil is tied
                line(c, 38f, 60f, 36f, 76f, 30f, 95f);
                line(c, 50f, 60f, 50f, 78f, 50f, 97f);
                line(c, 62f, 60f, 64f, 76f, 70f, 95f);
                return;
            }
            if (head == AvatarSpec.HIJAB_BAND) {                            // the cap under it shows
                Path band = new Path();
                band.moveTo(33.6f, 42.5f);
                band.cubicTo(36, 32.5f, 43, 30.4f, 50, 30.4f);
                band.cubicTo(57, 30.4f, 64, 32.5f, 66.4f, 42.5f);
                band.cubicTo(62, 36.6f, 56, 35, 50, 35);
                band.cubicTo(44, 35, 38, 36.6f, 33.6f, 42.5f);
                band.close();
                fill(ColorUtils.calculateLuminance(cloth) < 0.05 ? 0xFFEBDDC0 : ColorUtils.blendARGB(cloth, Color.BLACK, 0.42f));
                c.drawPath(band, fill);
            }
            if (long_) {
                line(c, 33f, 62f, 40f, 78f, 50f, 80f);
                line(c, 67f, 62f, 60f, 78f, 50f, 80f);
                line(c, 27f, 60f, 27f, 80f, 19f, 98f);
                line(c, 73f, 60f, 73f, 80f, 81f, 98f);
                line(c, 50f, 80f, 50.5f, 90f, 49f, 100f);
                return;
            }
            // One end drawn across under the chin and over the shoulder.
            line(c, 31.5f, 58f, 38f, 77f, 74.5f, 80f);
            line(c, 29f, 65f, 40f, 84f, 71f, 87f);
            line(c, 68.6f, 58f, 67f, 70f, 58f, 75.4f);
            line(c, 30f, 25f, 36f, 16f, 47f, 15f);
            if (head == AvatarSpec.HIJAB_BAND) {                            // a pin
                fill(GOLD);
                c.drawPath(star8(67.5f, 78.6f, 2.5f), fill);
            }
        }

        // ── Glasses ──────────────────────────────────────────────────────────

        void glasses(Canvas c) {
            int style = s.get(Part.GLASSES);
            if (style == 0) return;
            stroke(INK, 1.5f);
            if (style == 1) {                                               // round
                c.drawCircle(41, 50.5f, 6f, stroke);
                c.drawCircle(59, 50.5f, 6f, stroke);
            } else {                                                        // square
                c.drawRoundRect(new RectF(34.2f, 45.5f, 47.6f, 55.5f), 2.5f, 2.5f, stroke);
                c.drawRoundRect(new RectF(52.4f, 45.5f, 65.8f, 55.5f), 2.5f, 2.5f, stroke);
            }
            float l = style == 1 ? 47f : 47.6f, r = style == 1 ? 53f : 52.4f;
            line(c, l, 50f, 50f, 48f, r, 50f);
        }
    }
}
