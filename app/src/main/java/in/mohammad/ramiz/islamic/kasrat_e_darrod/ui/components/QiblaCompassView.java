package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * Live Qibla compass for Home's date card.
 *
 *  - The dial (ticks + N/E/S/W) turns with the phone, so N always points north.
 *  - A small Kaaba marker sits on the dial at the Qibla bearing.
 *  - The fixed pointer at the top is where the phone faces; line the Kaaba
 *    up with it to face the Qibla — the ring turns the accent colour then.
 *
 * Feed it {@link #setHeading} (from QiblaSensor) and {@link #setQibla}.
 * Without a heading (no compass sensor) it shows a north-up dial.
 */
public class QiblaCompassView extends View {

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint kaaba = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint kaabaBand = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** The same two-tone Kaaba as the Home tab icon. */
    @Nullable private final android.graphics.drawable.Drawable kaabaIcon;
    private final Path pointer = new Path();
    private final RectF box = new RectF();

    private float heading = 0f;           // where the phone faces, degrees from true north
    private float qibla = Float.NaN;      // bearing to the Kaaba
    private boolean live;                 // heading comes from a sensor

    private final int colText, colMuted, colLine, colAccent;
    private final float density;

    public QiblaCompassView(Context c) { this(c, null); }

    public QiblaCompassView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        density = getResources().getDisplayMetrics().density;
        colText = ContextCompat.getColor(c, R.color.text_primary);
        colMuted = ContextCompat.getColor(c, R.color.text_muted);
        colLine = ContextCompat.getColor(c, R.color.hairline);
        colAccent = ContextCompat.getColor(c, R.color.amber);

        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2 * density);
        tick.setStrokeCap(Paint.Cap.ROUND);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        accent.setColor(colAccent);
        accent.setStyle(Paint.Style.FILL);
        kaaba.setColor(colText);
        kaabaBand.setColor(ContextCompat.getColor(c, R.color.k_gold));
        android.graphics.drawable.Drawable icon = ContextCompat.getDrawable(c, R.drawable.ic_nav_kaaba);
        kaabaIcon = icon != null ? icon.mutate() : null;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    public void setHeading(float degrees) {
        heading = degrees;
        live = true;
        invalidate();
    }

    public void setQibla(float bearing) {
        qibla = bearing;
        invalidate();
    }

    /** True when the phone points within {@code tolerance}° of the Qibla. */
    public boolean isFacingQibla(float tolerance) {
        return live && !Float.isNaN(qibla) && Math.abs(delta(qibla, heading)) <= tolerance;
    }

    /** Shortest signed angle a − b, in (−180, 180]. */
    public static float delta(float a, float b) {
        float d = (a - b) % 360f;
        if (d > 180f) d -= 360f;
        if (d <= -180f) d += 360f;
        return d;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) / 2f - 10 * density;
        boolean facing = isFacingQibla(4f);

        // Outer ring: accent when you're facing the Qibla.
        ring.setColor(facing ? colAccent : colLine);
        ring.setStrokeWidth((facing ? 3f : 2f) * density);
        canvas.drawCircle(cx, cy, r, ring);

        // The dial turns opposite to the phone, so north stays north.
        canvas.save();
        canvas.rotate(-heading, cx, cy);
        for (int deg = 0; deg < 360; deg += 15) {
            boolean major = deg % 90 == 0;
            tick.setColor(major ? colText : colMuted);
            tick.setStrokeWidth((major ? 2f : 1f) * density);
            float inner = r - (major ? 9 : 5) * density;
            double a = Math.toRadians(deg);
            canvas.drawLine(cx + (float) (Math.sin(a) * inner), cy - (float) (Math.cos(a) * inner),
                    cx + (float) (Math.sin(a) * (r - 1.5f * density)), cy - (float) (Math.cos(a) * (r - 1.5f * density)), tick);
        }
        label.setTextSize(9.5f * density);
        String[] card = {"N", "E", "S", "W"};
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90);
            float lr = r - 18 * density;
            label.setColor(i == 0 ? colAccent : colMuted);
            canvas.drawText(card[i], cx + (float) (Math.sin(a) * lr),
                    cy - (float) (Math.cos(a) * lr) + 3.5f * density, label);
        }

        // Kaaba marker at the Qibla bearing, with a line from the centre.
        if (!Float.isNaN(qibla)) {
            double a = Math.toRadians(qibla);
            float mx = cx + (float) (Math.sin(a) * (r - 1 * density));
            float my = cy - (float) (Math.cos(a) * (r - 1 * density));
            accent.setStrokeWidth(2f * density);
            accent.setAlpha(facing ? 255 : 150);
            canvas.drawLine(cx, cy, cx + (float) (Math.sin(a) * (r - 14 * density)),
                    cy - (float) (Math.cos(a) * (r - 14 * density)), accent);
            accent.setAlpha(255);
            canvas.save();
            canvas.rotate(heading, mx, my);           // keep the cube upright on screen
            if (kaabaIcon != null) {
                int s = Math.round(11f * density);           // 22dp, like the tab icon
                kaabaIcon.setBounds(Math.round(mx) - s, Math.round(my) - s, Math.round(mx) + s, Math.round(my) + s);
                kaabaIcon.draw(canvas);
            } else {
                float s = 7.5f * density;
                box.set(mx - s, my - s, mx + s, my + s);
                canvas.drawRoundRect(box, 2 * density, 2 * density, kaaba);
                canvas.drawRect(mx - s, my - s * 0.45f, mx + s, my - s * 0.15f, kaabaBand);
            }
            canvas.restore();
        }
        canvas.restore();

        // Fixed pointer at the top: where the phone is facing.
        pointer.reset();
        float tip = cy - r - 7 * density;
        pointer.moveTo(cx, tip + 12 * density);
        pointer.lineTo(cx - 6 * density, tip);
        pointer.lineTo(cx + 6 * density, tip);
        pointer.close();
        accent.setAlpha(255);
        canvas.drawPath(pointer, facing ? accent : kaaba);
        canvas.drawCircle(cx, cy, 3 * density, facing ? accent : kaaba);
    }
}
