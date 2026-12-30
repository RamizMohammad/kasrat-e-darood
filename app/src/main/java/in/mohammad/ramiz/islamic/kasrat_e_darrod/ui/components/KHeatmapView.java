package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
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
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;

/**
 * The last 12 weeks as dots: a column is a week (this week last), Monday on top. Three strengths,
 * against the best day in those weeks; days still to come are blank. Tap a dot to hear about
 * that day. Mirrors in Urdu.
 */
public class KHeatmapView extends View {

    public interface Listener { void onDay(@NonNull LocalDate day, long total); }

    public static final int WEEKS = 12;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<LocalDate, Long> totals = new HashMap<>();
    private final int[] levels = new int[4];
    private final float dp;
    private LocalDate today = LocalDate.now();
    @Nullable private LocalDate selected;
    private long max;
    private float wave = 1f;                    // the first fill sweeps across the weeks
    private boolean played;
    @Nullable private Listener listener;

    public KHeatmapView(@NonNull Context c) { this(c, null); }

    public KHeatmapView(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        dp = getResources().getDisplayMetrics().density;
        int[] colours = {R.color.d_heat_0, R.color.d_heat_1, R.color.d_heat_2, R.color.d_heat_3};
        for (int i = 0; i < levels.length; i++) levels[i] = ContextCompat.getColor(c, colours[i]);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2 * dp);
        ring.setColor(ContextCompat.getColor(c, R.color.d_text));
    }

    public void setListener(@Nullable Listener l) { listener = l; }

    public void setDays(@Nullable List<dto.DayTotal> days) {
        totals.clear();
        today = LocalDate.now();
        LocalDate start = firstDay();
        max = 0;
        if (days != null) {
            for (dto.DayTotal d : days) {
                try {
                    LocalDate day = LocalDate.parse(d.date);
                    if (day.isBefore(start) || day.isAfter(today) || d.total <= 0) continue;
                    totals.put(day, d.total);
                    max = Math.max(max, d.total);
                } catch (DateTimeParseException | NullPointerException ignored) { }
            }
        }
        setContentDescription(getResources().getQuantityString(R.plurals.me_k_active_days, totals.size(), totals.size()));
        invalidate();
        if (!played && !totals.isEmpty()) {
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

    private int level(@Nullable Long t) {
        if (t == null || t <= 0 || max <= 0) return 0;
        double f = t / (double) max;
        return f <= 1 / 3d ? 1 : f <= 2 / 3d ? 2 : 3;
    }

    /** From one dot to the next. */
    private float pitch() { return getWidth() / (float) WEEKS; }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, Math.round(width / (float) WEEKS * 7));
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float p = pitch(), r = p * 0.4f;
        LocalDate start = firstDay();
        for (int col = 0; col < WEEKS; col++) {
            float in = Math.max(0f, Math.min(1f, wave * 1.8f - 0.8f * col / (WEEKS - 1)));
            float x = (rtl ? WEEKS - 1 - col : col) * p + p / 2;
            for (int row = 0; row < 7; row++) {
                LocalDate day = start.plusDays(col * 7L + row);
                if (day.isAfter(today)) return;
                float y = row * p + p / 2;
                paint.setColor(ColorUtils.blendARGB(levels[0], levels[level(totals.get(day))], in));
                c.drawCircle(x, y, r, paint);
                if (day.equals(selected)) c.drawCircle(x, y, r + dp, ring);
            }
        }
    }

    @Override
    public boolean onTouchEvent(@NonNull MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return super.onTouchEvent(e);
        int col = (int) (e.getX() / pitch()), row = (int) (e.getY() / pitch());
        if (col < 0 || col >= WEEKS || row < 0 || row > 6) return true;
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) col = WEEKS - 1 - col;
        LocalDate day = firstDay().plusDays(col * 7L + row);
        if (day.isAfter(today)) return true;
        selected = day;
        invalidate();
        performClick();
        Long t = totals.get(day);
        if (listener != null) listener.onDay(day, t == null ? 0 : t);
        return true;
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
