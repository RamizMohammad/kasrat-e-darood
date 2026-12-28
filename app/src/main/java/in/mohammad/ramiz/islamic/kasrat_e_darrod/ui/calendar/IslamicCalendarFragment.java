package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.calendar;

import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import java.util.Calendar;
import java.util.Date;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.IslamicEvents;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.HijriMonthView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;

/**
 * Calendar tab: the Hijri month grid with Gregorian days under each Hijri day, the month's
 * special days and nights, a day's details, and a −2…+2 moon-sighting adjustment that every
 * Hijri date in the app follows. Swipe the grid for months; swipe elsewhere for tabs.
 */
public class IslamicCalendarFragment extends Fragment implements MainActivity.NavSpaceAware {

    private View root;
    private HijriMonthView grid;
    private int year, month;
    private long selected;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_calendar, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        root = view;
        EdgeInsets.padTop(view.findViewById(R.id.cal_header));
        grid = view.findViewById(R.id.cal_grid);
        grid.setListener(new HijriMonthView.Listener() {
            @Override public void onDay(long day, int hijriDay) {
                Haptics.tick(requireContext());
                selected = day;
                bindDay();
                Motion.swap(root.findViewById(R.id.cal_day_card));
            }

            @Override public void onSwipe(int dir) { move(dir); }
        });
        if (getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            ((ImageView) view.findViewById(R.id.cal_prev)).setImageResource(R.drawable.ic_ph_caret_right);
            ((ImageView) view.findViewById(R.id.cal_next)).setImageResource(R.drawable.ic_ph_caret_left);
        }
        view.findViewById(R.id.cal_prev).setOnClickListener(v -> move(-1));
        view.findViewById(R.id.cal_next).setOnClickListener(v -> move(1));
        view.findViewById(R.id.cal_today).setOnClickListener(v -> goToday());
        bindOffset();
        if (savedInstanceState != null && savedInstanceState.containsKey("y")) {
            year = savedInstanceState.getInt("y");
            month = savedInstanceState.getInt("m");
            selected = savedInstanceState.getLong("s");
            showMonth();
        } else {
            goToday();
        }
        if (savedInstanceState == null) Motion.enterStack((ViewGroup)
                ((ViewGroup) view.findViewById(R.id.cal_scroll)).getChildAt(0));
        if (getActivity() instanceof MainActivity) onNavSpace(((MainActivity) getActivity()).navSpace());
    }

    @Override
    public void onResume() {
        super.onResume();
        // A new day, or the adjustment changed elsewhere: keep "today" right.
        if (root != null) {
            grid.setMonth(year, month, todayMillis());
            grid.select(selected);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("y", year);
        out.putInt("m", month);
        out.putLong("s", selected);
    }

    /** Room for the floating bottom bar under the last card. */
    @Override
    public void onNavSpace(int px) {
        if (root == null) return;
        View sv = root.findViewById(R.id.cal_scroll);
        float dp = getResources().getDisplayMetrics().density;
        sv.setPadding(sv.getPaddingLeft(), sv.getPaddingTop(), sv.getPaddingRight(), px + (int) (16 * dp));
    }

    private static long todayMillis() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private void goToday() {
        int[] h = Dates.hijriFields(new Date());
        year = h[0];
        month = h[1];
        selected = todayMillis();
        showMonth();
    }

    private void move(int dir) {
        Haptics.tick(requireContext());
        month += dir;
        if (month > 12) { month = 1; year++; }
        if (month < 1) { month = 12; year--; }
        grid.setMonth(year, month, todayMillis());
        long t = todayMillis();
        selected = t >= grid.startMillis() && t < grid.dayMillis(grid.length() + 1) ? t : grid.startMillis();
        showMonth();
        Motion.slideIn(grid, dir);
        Motion.swap(root.findViewById(R.id.cal_month));
    }

    private void showMonth() {
        grid.setMonth(year, month, todayMillis());
        grid.select(selected);
        long first = grid.startMillis(), last = grid.dayMillis(grid.length());
        Date mid = new Date(grid.dayMillis(15));
        ((TextView) root.findViewById(R.id.cal_month)).setText(Dates.hijriMonthName(mid));
        ((TextView) root.findViewById(R.id.cal_year)).setText(getString(R.string.home_hijri_year, Dates.hijriYear(mid)));
        String a = Dates.gregorianMonthYear(new Date(first)), b = Dates.gregorianMonthYear(new Date(last));
        ((TextView) root.findViewById(R.id.cal_greg)).setText(a.equals(b) ? a : a + " – " + b);
        root.findViewById(R.id.cal_sacred).setVisibility(IslamicEvents.sacred(month) ? View.VISIBLE : View.GONE);
        int[] now = Dates.hijriFields(new Date());
        boolean thisMonth = now[0] == year && now[1] == month;
        root.findViewById(R.id.cal_today).setVisibility(thisMonth ? View.INVISIBLE : View.VISIBLE);
        bindMonthEvents();
        bindDay();
    }

    private void bindDay() {
        if (selected <= 0) selected = grid.startMillis();
        Date d = new Date(selected);
        int[] h = Dates.hijriFields(d);
        ((TextView) root.findViewById(R.id.cal_day_hijri)).setText(Dates.hijri(d));
        ((TextView) root.findViewById(R.id.cal_day_greg)).setText(Dates.gregorianFull(d));
        LinearLayout list = root.findViewById(R.id.cal_day_events);
        list.removeAllViews();
        List<IslamicEvents.Event> ev = IslamicEvents.on(h[1], h[2]);
        Calendar g = Calendar.getInstance();
        g.setTimeInMillis(selected);
        boolean friday = g.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY;
        if (friday) addEvent(list, R.string.ev_jumuah, R.string.ev_jumuah_note, false);
        for (IslamicEvents.Event e : ev) addEvent(list, e.name, e.note, e.kind == IslamicEvents.Kind.MAJOR);
        root.findViewById(R.id.cal_day_none).setVisibility(ev.isEmpty() && !friday ? View.VISIBLE : View.GONE);
    }

    private void addEvent(@NonNull LinearLayout list, int name, int note, boolean major) {
        View row = LayoutInflater.from(requireContext()).inflate(R.layout.item_cal_event, list, false);
        ((TextView) row.findViewById(R.id.ev_name)).setText(name);
        ((TextView) row.findViewById(R.id.ev_note)).setText(note);
        row.findViewById(R.id.ev_dot).setBackgroundResource(major ? R.drawable.bg_k_dot_sun : R.drawable.bg_k_dot_green);
        list.addView(row);
    }

    private void bindMonthEvents() {
        LinearLayout list = root.findViewById(R.id.cal_month_events);
        list.removeAllViews();
        int shown = 0;
        for (int d = 1; d <= grid.length(); d++) {
            for (IslamicEvents.Event e : IslamicEvents.on(month, d)) {
                if (e.name == R.string.ev_white_days && d != 13) continue;   // one row for the three
                final long day = grid.dayMillis(d);
                View row = LayoutInflater.from(requireContext()).inflate(R.layout.item_cal_month_event, list, false);
                ((TextView) row.findViewById(R.id.mev_day)).setText(e.name == R.string.ev_white_days
                        ? Dates.digits(13) + "–" + Dates.digits(15) : Dates.digits(d));
                ((TextView) row.findViewById(R.id.mev_name)).setText(e.name);
                ((TextView) row.findViewById(R.id.mev_greg)).setText(Dates.gregorianShort(new Date(day)));
                row.findViewById(R.id.mev_dot).setBackgroundResource(
                        e.kind == IslamicEvents.Kind.MAJOR ? R.drawable.bg_k_dot_sun : R.drawable.bg_k_dot_green);
                row.setOnClickListener(v -> {
                    Haptics.tick(requireContext());
                    selected = day;
                    grid.select(day);
                    bindDay();
                    Fx.pop(root.findViewById(R.id.cal_day_card));
                });
                list.addView(row);
                shown++;
            }
        }
        root.findViewById(R.id.cal_month_events_card).setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
    }

    private void bindOffset() {
        LinearLayout row = root.findViewById(R.id.cal_offset);
        row.removeAllViews();
        int cur = Dates.hijriOffset();
        float dp = getResources().getDisplayMetrics().density;
        for (int o = -2; o <= 2; o++) {
            final int value = o;
            TextView chip = new TextView(requireContext());
            chip.setGravity(Gravity.CENTER);
            chip.setTextAppearance(R.style.TextAppearance_K_LabelLg);
            chip.setText(o == 0 ? "0" : (o > 0 ? "+" : "−") + Math.abs(o));
            boolean on = o == cur;
            chip.setBackgroundResource(on ? R.drawable.bg_k_nz_btn_primary : R.drawable.bg_k_nz_btn);
            chip.setTextColor(ContextCompat.getColor(requireContext(), on ? R.color.nz_on_green : R.color.text_primary));
            chip.setContentDescription(getString(R.string.cal_offset_cd, o));
            chip.setOnClickListener(v -> {
                Dates.setHijriOffset(requireContext(), value);
                Haptics.click(requireContext());
                bindOffset();
                goToday();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (40 * dp), 1f);
            if (o > -2) lp.setMarginStart((int) (6 * dp));
            row.addView(chip, lp);
        }
    }
}
