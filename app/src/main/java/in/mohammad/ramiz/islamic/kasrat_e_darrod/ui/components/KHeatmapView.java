package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;

/**
 * "Last 12 weeks": 12 columns (a week each, this week last) × 7 rows (Monday on top), with
 * month names over the columns where a month starts and M / W / F down the side. Shades go
 * from empty to full green against your best day in those weeks; days after today are
 * blank. Tap a day to select it ({@link Listener}). Mirrors in RTL.
 */
public class KHeatmapView extends View {

    public interface Listener { void onDay(@NonNull LocalDate day, long total); }

    public static final int WEEKS = 12;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Map<LocalDate, Long> totals = new HashMap<>();
    private final int[] levels = new int[4];
    private final int cMuted, cText;
    private final float dp;
    private LocalDate today = LocalDate.now();
    @Nullable private LocalDate selected;
    private long max, sum;
    private int active;
    private float wave = 1f;                    // the first fill sweeps across the weeks
    private boolean played;
    @Nullable private Listener listener;

    public KHeatmapView(@NonNull Context c) { this(c, null); }

    public KHeatmapView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        dp = getResources().getDisplayMetrics().density;
        int green = ContextCompat.getColor(c, R.color.nz_green);
        levels[0] = ContextCompat.getColor(c, R.color.nz_cell);
        levels[1] = ColorUtils.setAlphaComponent(green, 90);
        levels[2] = ColorUtils.setAlphaComponent(green, 178);
        levels[3] = green;
        cMuted = ContextCompat.getColor(c, R.color.text_muted);
        cText = ContextCompat.getColor(c, R.color.text_primary);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.6f * dp);
        ring.setColor(cText);
        label.setTextSize(10.5f * getResources().getDisplayMetrics().scaledDensity);
        label.setColor(cMuted);
    }

    public void setListener(@Nullable Listener l) { listener = l; }

    public long total() { return sum; }

    public int activeDays() { return active; }

    public void setDays(@Nullable List<dto.DayTotal> days) {
        totals.clear();
        today = LocalDate.now();
        LocalDate start = firstDay();
        max = 0;
        sum = 0;
        if (days != null) {
            for (dto.DayTotal d : days) {
                try {
                    LocalDate day = LocalDate.parse(d.date);
                    if (day.isBefore(start) || day.isAfter(today)) continue;
                    totals.put(day, d.total);
                    max = Math.max(max, d.total);
                    sum += Math.max(0, d.total);
                } catch (DateTimeParseException | NullPointerException ignored) { }
            }
        }
        active = 0;
        for (long t : totals.values()) if (t > 0) active++;
        setContentDescription(getResources().getQuantityString(R.plurals.me_k_active_days, active, active));
        invalidate();
        if (!played && active > 0) {
            played = true;
            Motion.grow(this, 800, t -> {
                wave = t;
                invalidate();
            });
        }
    }

    @NonNull
    private LocalDate firstDay() {
        return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(WEEKS - 1);
    }

    private int level(long t) {
        if (t <= 0 || max <= 0) return 0;
        double f = t / (double) max;
        return f <= 1 / 3d ? 1 : f <= 2 / 3d ? 2 : 3;
    }

    // Layout: rail on the start side, month axis on top.
    private float rail() { return 18 * dp; }

    private float axis() { return 18 * dp; }

    private float pitch() { return (getWidth() - rail()) / (WEEKS - 0.2f); }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        float pitch = (width - rail()) / (WEEKS - 0.2f);
        setMeasuredDimension(width, Math.round(axis() + pitch * 7 - pitch * 0.2f));
    }

    private float colX(int col) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float p = pitch();
        return rtl ? getWidth() - rail() - (col + 1) * p + p * 0.2f : rail() + col * p;
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float p = pitch(), cell = p * 0.8f, rad = p * 0.18f;
        LocalDate start = firstDay();
        Locale loc = getResources().getConfiguration().getLocales().get(0);

        // Month names over the first column of each month (and the first column).
        label.setTextAlign(rtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        int lastMonth = -1;
        float lastEnd = -1e9f;
        for (int col = 0; col < WEEKS; col++) {
            LocalDate monday = start.plusWeeks(col);
            LocalDate sunday = monday.plusDays(6);
            int m = col == 0 ? monday.getMonthValue() : sunday.getMonthValue();
            if (m == lastMonth) continue;
            lastMonth = m;
            String name = (col == 0 ? monday : sunday).getMonth().getDisplayName(TextStyle.SHORT, loc);
            float x = rtl ? colX(col) + cell : colX(col);
            float w = label.measureText(name);
            float startEdge = rtl ? -x : x;
            if (startEdge < lastEnd + 4 * dp) continue;     // don't overlap the previous name
            c.drawText(name, x, axis() - 6 * dp, label);
            lastEnd = startEdge + w;
        }

        // M · W · F down the side.
        label.setTextAlign(Paint.Align.CENTER);
        LocalDate mon = start;
        for (int row = 0; row < 7; row += 2) {
            if (row == 6) break;
            String d = mon.plusDays(row).getDayOfWeek().getDisplayName(TextStyle.NARROW, loc);
            float x = rtl ? getWidth() - rail() / 2f : rail() / 2f - 3 * dp;
            c.drawText(d, x, axis() + row * p + cell * 0.72f, label);
        }

        for (int col = 0; col < WEEKS; col++) {
            float in = Math.max(0f, Math.min(1f, wave * 1.8f - 0.8f * col / (WEEKS - 1)));
            for (int row = 0; row < 7; row++) {
                LocalDate day = start.plusDays(col * 7L + row);
                if (day.isAfter(today)) continue;
                float x = colX(col), y = axis() + row * p;
                Long t = totals.get(day);
                fill.setColor(ColorUtils.blendARGB(levels[0], levels[level(t == null ? 0 : t)], in));
                r.set(x, y, x + cell, y + cell);
                c.drawRoundRect(r, rad, rad, fill);
                if (day.equals(selected) || (selected == null && day.equals(today))) {
                    r.inset(-1.5f * dp, -1.5f * dp);
                    ring.setColor(day.equals(selected) ? cText : ColorUtils.setAlphaComponent(cText, 90));
                    c.drawRoundRect(r, rad * 1.3f, rad * 1.3f, ring);
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(@NonNull MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return super.onTouchEvent(e);
        float p = pitch();
        int row = (int) ((e.getY() - axis()) / p);
        if (row < 0 || row > 6) return true;
        for (int col = 0; col < WEEKS; col++) {
            float x = colX(col);
            if (e.getX() >= x - p * 0.1f && e.getX() < x + p * 0.9f) {
                LocalDate day = firstDay().plusDays(col * 7L + row);
                if (day.isAfter(today)) return true;
                selected = day;
                invalidate();
                performClick();
                Long t = totals.get(day);
                if (listener != null) listener.onDay(day, t == null ? 0 : t);
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
