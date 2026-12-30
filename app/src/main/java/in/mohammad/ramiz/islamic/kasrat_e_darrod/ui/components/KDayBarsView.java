package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * Stitch weekly report "Daily rhythm": seven 10dp rounded bars in a 128dp area (heights as a
 * share of the best day, which is gold with its value above it, e.g. "1.8k"), a day initial
 * under each. Days with nothing get a 6dp hairline stub. Mirrors in RTL.
 */
public class KDayBarsView extends View {

    private final int TEAL, GOLD, HAIRLINE, GREY, INK;

    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private long[] values = new long[7];
    private String[] initials = {"", "", "", "", "", "", ""};
    @Nullable private String bestLabel;
    private float grown = 1f;                   // 0 = bars flat, 1 = full height

    public KDayBarsView(@NonNull Context c) { this(c, null); }

    public KDayBarsView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        TEAL = androidx.core.content.ContextCompat.getColor(c, R.color.d_accent);
        GOLD = androidx.core.content.ContextCompat.getColor(c, R.color.k_milestone);
        HAIRLINE = androidx.core.content.ContextCompat.getColor(c, R.color.hairline);
        GREY = androidx.core.content.ContextCompat.getColor(c, R.color.text_muted);
        INK = androidx.core.content.ContextCompat.getColor(c, R.color.text_primary);
        dp = getResources().getDisplayMetrics().density;
        label.setTextAlign(Paint.Align.CENTER);
        label.setTextSize(14 * Math.min(getResources().getDisplayMetrics().scaledDensity, 1.3f * getResources().getDisplayMetrics().density));
        try {
            Typeface t = ResourcesCompat.getFont(c, R.font.poppins);
            if (t != null) label.setTypeface(t);
        } catch (RuntimeException ignored) { }
    }

    /** @param bestLabel the best day's value as shown above its bar ("1.8k"). */
    public void setData(@NonNull long[] values, @NonNull String[] initials, @Nullable String bestLabel) {
        boolean same = java.util.Arrays.equals(this.values, values);
        this.values = values.clone();
        this.initials = initials;
        this.bestLabel = bestLabel;
        invalidate();
        if (!same) Motion.grow(this, 700, t -> {
            grown = t;
            invalidate();
        });
    }

    private int best() {
        int b = -1;
        for (int i = 0; i < values.length; i++) if (values[i] > 0 && (b < 0 || values[i] > values[b])) b = i;
        return b;
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(128 * dp + 16 * dp + 8 * dp));
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        int n = values.length;
        if (n == 0) return;
        float colW = getWidth() / (float) n;
        float labelH = 16 * dp, gap = 8 * dp, top = 16 * dp;     // pt-4
        float area = getHeight() - labelH - gap - top;
        float baseline = top + area;
        long max = 1;
        for (long v : values) max = Math.max(max, v);
        int best = best();
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        Paint.FontMetrics fm = label.getFontMetrics();
        for (int i = 0; i < n; i++) {
            float cx = ((rtl ? n - 1 - i : i) + 0.5f) * colW;
            boolean isBest = i == best;
            // The tallest bar reaches 84% so the best day's value fits above it (Stitch).
            float frac = values[i] <= 0 ? 0 : (float) values[i] / max * 0.84f;
            // Each bar starts a little after the one before it.
            float up = Math.max(0f, Math.min(1f, grown * 1.6f - 0.6f * i / Math.max(1, n - 1)));
            float h = values[i] <= 0 ? 6 * dp : Math.max(10 * dp, area * frac * up);
            bar.setColor(values[i] <= 0 ? HAIRLINE : isBest ? GOLD : TEAL);
            r.set(cx - 5 * dp, baseline - h, cx + 5 * dp, baseline);
            c.drawRoundRect(r, 5 * dp, 5 * dp, bar);
            if (isBest && bestLabel != null) {
                label.setColor(INK);
                label.setAlpha(Math.round(label.getAlpha() * Math.max(0f, (grown - 0.7f) / 0.3f)));
                c.drawText(bestLabel, cx, baseline - h - 6 * dp - fm.descent, label);
            }
            label.setColor(isBest ? INK : GREY);
            c.drawText(initials[i], cx, baseline + gap - fm.ascent, label);
        }
    }
}
