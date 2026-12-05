package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.util.Calendar;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.IslamicEvents;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;

/**
 * One Hijri month as a week grid: the Hijri day large, the Gregorian day small under it.
 * Today is ringed, the selected day filled green, Fridays tinted, event days carry a dot
 * (gold for Eid and other major days, green for nights and fasts). Tap a day to select it;
 * swipe sideways for the next or previous month. Weeks start on the user's locale's first
 * day; the grid mirrors in RTL.
 */
public class HijriMonthView extends View {

    public interface Listener {
        void onDay(long dayMillis, int hijriDay);
        void onSwipe(int direction);          // +1 next month, −1 previous
    }

    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float dp;
    private final int cText, cMuted, cGreen, cOnGreen, cSun, cCell, cFriday;
    private final GestureDetector gestures;

    private int month, len, firstColumn, firstDow;
    private long start;                     // local midnight of Hijri day 1
    private long today;                     // local midnight today
    private long selected = -1;
    @Nullable private Listener listener;
    private final String[] dayLabels = new String[7];

    public HijriMonthView(Context c) { this(c, null); }

    public HijriMonthView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        dp = getResources().getDisplayMetrics().density;
        float sp = getResources().getDisplayMetrics().scaledDensity;
        cText = ContextCompat.getColor(c, R.color.text_primary);
        cMuted = ContextCompat.getColor(c, R.color.text_muted);
        cGreen = ContextCompat.getColor(c, R.color.nz_green);
        cOnGreen = ContextCompat.getColor(c, R.color.nz_on_green);
        cSun = ContextCompat.getColor(c, R.color.nz_sun);
        cCell = ContextCompat.getColor(c, R.color.nz_cell);
        cFriday = ColorUtils.setAlphaComponent(cGreen, 22);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(17 * sp);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setFontFeatureSettings("tnum");
        small.setTextAlign(Paint.Align.CENTER);
        small.setTextSize(10.5f * sp);
        small.setFontFeatureSettings("tnum");
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.6f * dp);
        firstDow = Calendar.getInstance().getFirstDayOfWeek();
        java.text.DateFormatSymbols sym = java.text.DateFormatSymbols.getInstance();
        String[] shortDays = sym.getShortWeekdays();        // index 1 = Sunday
        for (int i = 0; i < 7; i++) {
            int dow = (firstDow - 1 + i) % 7 + 1;
            String s = shortDays[dow];
            dayLabels[i] = s.length() > 3 ? s.substring(0, 3) : s;
        }
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(@NonNull MotionEvent e) { return true; }

            @Override public boolean onSingleTapUp(@NonNull MotionEvent e) {
                long day = dayAt(e.getX(), e.getY());
                if (day >= 0) {
                    selected = day;
                    invalidate();
                    performClick();
                    if (listener != null) listener.onDay(day, hijriDayOf(day));
                }
                return true;
            }

            @Override public boolean onFling(@Nullable MotionEvent a, @NonNull MotionEvent b, float vx, float vy) {
                if (Math.abs(vx) < Math.abs(vy) * 1.3f || Math.abs(vx) < 600) return false;
                boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
                int dir = vx < 0 ? 1 : -1;
                if (rtl) dir = -dir;
                if (listener != null) listener.onSwipe(dir);
                return true;
            }
        });
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    public void setListener(@Nullable Listener l) { listener = l; }

    /** Shows Hijri {@code month} of {@code year}; keeps the selection if it falls inside. */
    public void setMonth(int year, int month, long todayMillis) {
        long[] span = Dates.hijriMonthSpan(year, month);
        this.month = month;
        start = span[0];
        len = (int) span[1];
        today = todayMillis;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(start);
        firstColumn = (c.get(Calendar.DAY_OF_WEEK) - firstDow + 7) % 7;
        if (selected < start || selected >= dayMillis(len + 1)) selected = -1;
        setContentDescription(Dates.hijriMonthName(new java.util.Date(dayMillis(15))) + " "
                + Dates.hijriYear(new java.util.Date(dayMillis(15))));
        requestLayout();
        invalidate();
    }

    public void select(long dayMillis) {
        selected = dayMillis;
        invalidate();
    }

    public long startMillis() { return start; }

    public int length() { return len; }

    /** Local midnight of Hijri day {@code d} (1-based), DST-safe. */
    public long dayMillis(int d) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(start);
        c.add(Calendar.DAY_OF_MONTH, d - 1);
        return c.getTimeInMillis();
    }

    private int hijriDayOf(long millis) {
        for (int d = 1; d <= len; d++) if (dayMillis(d) == millis) return d;
        return -1;
    }

    private int rows() { return (firstColumn + len + 6) / 7; }

    private float header() { return 26 * dp; }

    private float cellH() { return 54 * dp; }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, Math.round(header() + rows() * cellH()));
    }

    private long dayAt(float x, float y) {
        if (y < header()) return -1;
        float cw = getWidth() / 7f;
        int col = (int) (x / cw);
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) col = 6 - col;
        int row = (int) ((y - header()) / cellH());
        int d = row * 7 + col - firstColumn + 1;
        return d >= 1 && d <= len ? dayMillis(d) : -1;
    }

    private float downX, downY;

    /**
     * Inside the tab pager: a sideways drag on the grid changes month, so the grid keeps it;
     * an up / down drag goes back to the page's scroll.
     */
    @Override
    public boolean onTouchEvent(@NonNull MotionEvent e) {
        android.view.ViewParent parent = getParent();
        if (parent != null) {
            int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
                parent.requestDisallowInterceptTouchEvent(true);
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
                if (dy > slop && dy > dx) parent.requestDisallowInterceptTouchEvent(false);
            }
        }
        return gestures.onTouchEvent(e) || super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() { return super.performClick(); }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        super.onDraw(c);
        if (len == 0) return;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float cw = getWidth() / 7f, ch = cellH();

        small.setColor(cMuted);
        for (int i = 0; i < 7; i++) {
            int col = rtl ? 6 - i : i;
            int dow = (firstDow - 1 + i) % 7 + 1;
            small.setColor(dow == Calendar.FRIDAY ? cGreen : cMuted);
            c.drawText(dayLabels[i], col * cw + cw / 2f, header() - 9 * dp, small);
        }

        Calendar g = Calendar.getInstance();
        for (int d = 1; d <= len; d++) {
            int pos = firstColumn + d - 1;
            int col = pos % 7, row = pos / 7;
            if (rtl) col = 6 - col;
            float x = col * cw, y = header() + row * ch;
            long day = dayMillis(d);
            g.setTimeInMillis(day);
            boolean isToday = day == today, isSel = day == selected;
            boolean friday = g.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY;
            rect.set(x + 2 * dp, y + 2 * dp, x + cw - 2 * dp, y + ch - 2 * dp);
            float r = 12 * dp;

            if (isSel) {
                fill.setColor(cGreen);
                c.drawRoundRect(rect, r, r, fill);
            } else if (friday) {
                fill.setColor(cFriday);
                c.drawRoundRect(rect, r, r, fill);
            }
            if (isToday && !isSel) {
                ring.setColor(cGreen);
                c.drawRoundRect(rect, r, r, ring);
            }

            float cx = x + cw / 2f;
            text.setColor(isSel ? cOnGreen : cText);
            c.drawText(Dates.digits(d), cx, y + ch * 0.46f, text);
            small.setColor(isSel ? ColorUtils.setAlphaComponent(cOnGreen, 200) : cMuted);
            String greg = Dates.digits(g.get(Calendar.DAY_OF_MONTH));
            if (g.get(Calendar.DAY_OF_MONTH) == 1 || d == 1) {
                greg = new java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(g.getTime());
            }
            c.drawText(greg, cx, y + ch * 0.72f, small);

            List<IslamicEvents.Event> ev = IslamicEvents.on(month, d);
            if (!ev.isEmpty()) {
                boolean major = false;
                for (IslamicEvents.Event e : ev) if (e.kind == IslamicEvents.Kind.MAJOR) major = true;
                fill.setColor(isSel ? cOnGreen : major ? cSun : ColorUtils.setAlphaComponent(cGreen, 200));
                c.drawCircle(cx, y + ch - 8 * dp, 2.6f * dp, fill);
            }
        }
    }
}
