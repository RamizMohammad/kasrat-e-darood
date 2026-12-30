package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.snackbar.Snackbar;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Date;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.NextUp;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrefsSync;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Ramadan;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.HostActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.DayArcView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * The Prayer tab: the city, the next prayer, today's five with a reminder button each, Ramadan
 * when it is near, the Qibla and the Islamic calendar. The duas for now are on Home.
 *
 * Times come from the phone (data/PrayerTimes keeps this month and the next), so the tab works
 * without internet. Until there is a city it asks for one.
 */
public class PrayerFragment extends Fragment implements MainActivity.NavSpaceAware {

    @Nullable private View root;
    private SwipeRefreshLayout refresh;
    private boolean loading;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (root == null || !isAdded()) return;
            bind();
            clock.removeCallbacks(this);
            clock.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50);
        }
    };

    public PrayerFragment() { super(R.layout.fragment_prayer); }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        root = view;
        EdgeInsets.padTop(view.findViewById(R.id.prayer_header));
        refresh = view.findViewById(R.id.prayer_refresh);
        refresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.d_teal));
        refresh.setProgressBackgroundColorSchemeColor(ContextCompat.getColor(requireContext(), R.color.d_ground));
        refresh.setOnRefreshListener(this::load);

        LinearLayout rows = view.findViewById(R.id.prayer_rows);
        for (int i = 0; i < 5; i++) {
            rows.addView(LayoutInflater.from(requireContext()).inflate(R.layout.item_d_prayer, rows, false));
        }
        click(R.id.prayer_city, () -> CityActivity.intent(requireContext(), false));
        click(R.id.prayer_choose_city, () -> CityActivity.intent(requireContext(), false));
        click(R.id.prayer_use_location, () -> CityActivity.intent(requireContext(), true));
        click(R.id.prayer_ramadan, () -> new Intent(requireContext(), RamadanActivity.class));
        click(R.id.prayer_qibla, () -> new Intent(requireContext(), QiblaActivity.class));
        click(R.id.prayer_calendar, () -> HostActivity.intent(requireContext(), HostActivity.CALENDAR));
        view.findViewById(R.id.prayer_retry).setOnClickListener(v -> {
            Haptics.tick(requireContext());
            load();
        });
        if (getActivity() instanceof MainActivity) onNavSpace(((MainActivity) getActivity()).navSpace());
        if (savedInstanceState == null) Motion.enterStack(view.findViewById(R.id.prayer_column));
    }

    private interface Screen { @NonNull Intent open(); }

    private void click(int id, @NonNull Screen s) {
        if (root == null) return;
        root.findViewById(id).setOnClickListener(v -> {
            Haptics.tick(requireContext());
            startActivity(s.open());
        });
    }

    @Override
    public void onNavSpace(int px) {
        if (root != null) root.findViewById(R.id.prayer_scroll).setPadding(0, 0, 0, px);
    }

    @Override
    public void onDestroyView() {
        root = null;
        super.onDestroyView();
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
        tick.run();
    }

    @Override
    public void onPause() {
        clock.removeCallbacks(tick);
        super.onPause();
    }

    private void load() {
        loading = true;
        PrayerTimes.refresh(requireContext(), ok -> {
            loading = false;
            if (root == null || !isAdded()) return;
            refresh.setRefreshing(false);
            bind();
        });
    }

    // ── What shows ──────────────────────────────────────────────────────────

    private void bind() {
        if (root == null) return;
        Context c = requireContext();
        PrayerTimes.Place place = PrayerTimes.place(c);
        ZonedDateTime now = PrayerTimes.now(c);
        PrayerTimes.Day today = PrayerTimes.day(c, now.toLocalDate());
        PrayerTimes.Next next = PrayerTimes.next(c);
        boolean times = today != null && next != null;

        root.findViewById(R.id.prayer_ask).setVisibility(place == null && !times ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.prayer_state).setVisibility(place != null && !times ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.prayer_content).setVisibility(times ? View.VISIBLE : View.GONE);
        View city = root.findViewById(R.id.prayer_city);
        city.setVisibility(place == null && !times ? View.GONE : View.VISIBLE);
        String name = place == null || place.name == null ? getString(R.string.p_your_place) : place.name;
        ((TextView) root.findViewById(R.id.prayer_city_name)).setText(name);
        city.setContentDescription(getString(R.string.p_city_cd, name));
        Date date = new Date();
        ((TextView) root.findViewById(R.id.prayer_hijri)).setText(Dates.hijri(date));

        if (!times) {
            ((TextView) root.findViewById(R.id.prayer_state_title)).setText(
                    loading ? R.string.p_loading : R.string.p_failed_title);
            root.findViewById(R.id.prayer_state_text).setVisibility(loading ? View.GONE : View.VISIBLE);
            root.findViewById(R.id.prayer_retry).setVisibility(loading ? View.GONE : View.VISIBLE);
            return;
        }
        ((TextView) root.findViewById(R.id.prayer_next)).setText(getString(R.string.nz_next_title,
                getString(PrayerTimes.NAMES[next.prayer]), PrayerTimes.clock(c, next.at)));
        ((TextView) root.findViewById(R.id.prayer_left)).setText(getString(R.string.p_in,
                NextUp.left(c, PrayerTimes.minutes(now, next.at))));
        bindArc(today, now);
        bindRamadan(now);
        bindRows(today, next);
    }

    private void bindArc(@NonNull PrayerTimes.Day d, @NonNull ZonedDateTime now) {
        if (root == null) return;
        int passed = 0;
        while (passed < 5 && !d.at(passed).isAfter(now)) passed++;
        ZonedDateTime from = passed == 0 ? d.date.atStartOfDay(now.getZone()) : d.at(passed - 1);
        ZonedDateTime to = passed == 5 ? d.date.plusDays(1).atStartOfDay(now.getZone()) : d.at(passed);
        float whole = PrayerTimes.minutes(from, to);
        ((DayArcView) root.findViewById(R.id.prayer_arc)).setDay(passed,
                whole <= 0 ? 1f : PrayerTimes.minutes(from, now) / whole);
    }

    private void bindRamadan(@NonNull ZonedDateTime now) {
        if (root == null) return;
        LocalDate today = now.toLocalDate();
        boolean near = Ramadan.near(today);
        root.findViewById(R.id.prayer_ramadan).setVisibility(near ? View.VISIBLE : View.GONE);
        if (!near) return;
        NextUp up = NextUp.get(requireContext());
        int days = Ramadan.daysUntil(today);
        ((TextView) root.findViewById(R.id.prayer_ramadan_sub)).setText(days > 0
                ? getResources().getQuantityString(R.plurals.p_ramadan_soon, days, Numbers.format(days))
                : up != null && up.kind != NextUp.Kind.PRAYER ? up.label(requireContext())
                : getString(R.string.r_day_of, Ramadan.day(today), Ramadan.length(Ramadan.start(today))));
    }

    private void bindRows(@NonNull PrayerTimes.Day d, @NonNull PrayerTimes.Next next) {
        if (root == null) return;
        Context c = requireContext();
        AppPrefs prefs = new AppPrefs(c);
        LinearLayout rows = root.findViewById(R.id.prayer_rows);
        for (int i = 0; i < 5; i++) {
            int prayer = i;
            View row = rows.getChildAt(i);
            String name = getString(PrayerTimes.NAMES[i]);
            ((TextView) row.findViewById(R.id.prayer_name)).setText(name);
            ((TextView) row.findViewById(R.id.prayer_time)).setText(PrayerTimes.clock(c, d.at(i)));
            row.setBackgroundResource(next.prayer == i && next.at.equals(d.at(i)) ? R.drawable.bg_d_soft_row : 0);
            BellButton.bind(row.findViewById(R.id.prayer_bell), name, prefs.prayerNudge(i), () -> {
                boolean on = !prefs.prayerNudge(prayer);
                prefs.setPrayerNudge(prayer, on);
                PrefsSync.changed(c);
                Reminders.sync(c);
                bind();
                if (!on || root == null) return;
                if (NotificationManagerCompat.from(c).areNotificationsEnabled()) {
                    Snackbar.make(root, getString(R.string.p_bell_done, name), Snackbar.LENGTH_SHORT).show();
                } else {
                    BellButton.warnIfBlocked(root);
                }
            });
        }
        TextView sunrise = root.findViewById(R.id.prayer_sunrise);
        ZonedDateTime rise = d.sunrise();
        sunrise.setVisibility(rise == null ? View.GONE : View.VISIBLE);
        if (rise != null) sunrise.setText(getString(R.string.p_sunrise, PrayerTimes.clock(c, rise)));
    }
}
