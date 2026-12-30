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
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Ramadan;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;

/** The 29 or 30 days, ten in a row: fasted ones filled, today in gold, the last ten tinted. The heading says the day in words. */
public final class RamadanDaysView extends View {
    private static final int COLUMNS = 10;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Context ctx;
    private final float dp, cell, gap;
    private int today, length = 30;

    public RamadanDaysView(@NonNull Context c) { this(c, null); }

    public RamadanDaysView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        ctx = c;
        dp = getResources().getDisplayMetrics().density;
        // Ten numbers share the width, so they can only grow a little with the phone's text size.
        float scale = Math.min(1.25f, getResources().getConfiguration().fontScale);
        cell = 32 * dp * scale;
        gap = 4 * dp;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(15 * dp * scale);
        Typeface face = ResourcesCompat.getFont(c, R.font.poppins);
        text.setTypeface(Typeface.create(face == null ? Typeface.DEFAULT : face, 700, false));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** {@code today}: 0 before Ramadan. */
    public void setDays(int today, int length) {
        this.today = today;
        this.length = length;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(3 * cell + 2 * gap));
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        float w = (getWidth() - gap * (COLUMNS - 1)) / COLUMNS;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float middle = (text.ascent() + text.descent()) / 2f;
        for (int d = 1; d <= length; d++) {
            int col = (d - 1) % COLUMNS, row = (d - 1) / COLUMNS;
            if (rtl) col = COLUMNS - 1 - col;
            float x = col * (w + gap), y = row * (cell + gap);
            boolean ten = d >= Ramadan.LAST_TEN;
            int ground = d < today ? R.color.d_teal : d == today ? R.color.d_gold : ten ? R.color.d_notice : R.color.d_fill;
            int words = d < today ? R.color.d_on_teal : d == today ? R.color.d_on_gold : ten ? R.color.d_on_notice : R.color.d_text;
            box.set(x, y, x + w, y + cell);
            fill.setColor(ContextCompat.getColor(ctx, ground));
            c.drawRoundRect(box, 10 * dp, 10 * dp, fill);
            text.setColor(ContextCompat.getColor(ctx, words));
            c.drawText(Dates.digits(d), box.centerX(), box.centerY() - middle, text);
        }
    }
}
