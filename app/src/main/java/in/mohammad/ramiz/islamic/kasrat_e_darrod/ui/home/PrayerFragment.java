package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.snackbar.Snackbar;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.NextUp;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrefsSync;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Ramadan;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.TimeDuas;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.UserPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.HostActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.DayArcView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * The Prayer tab: the city, the next prayer, today's five with a reminder button each, Ramadan
 * when it is near, the Qibla and the Islamic calendar, and duas for this time of day.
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
        bindDuas();                                     // the time of day moved on; "recited" starts again daily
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

    /** A compound start icon at {@code sizeDp}, tinted (Stitch: 14–16dp Phosphor next to a label). */
    private void startIcon(@NonNull TextView v, int icon, int sizeDp, int color) {
        android.graphics.drawable.Drawable d = ContextCompat.getDrawable(requireContext(), icon);
        if (d == null) return;
        d = d.mutate();
        int px = (int) (sizeDp * getResources().getDisplayMetrics().density);
        d.setBounds(0, 0, px, px);
        d.setTint(color);
        v.setCompoundDrawablesRelative(d, null, null, null);
    }

    // ── Duas for now ────────────────────────────────────────────────────

    private void bindDuas() {
        TimeDuas.Slot slot = TimeDuas.Slot.now();
        if (root == null) return;
        LinearLayout row = root.findViewById(R.id.home_duas_row);
        row.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(requireContext());
        int accent = ContextCompat.getColor(requireContext(), R.color.nz_green);
        int slotIcon = slot == TimeDuas.Slot.NIGHT ? R.drawable.ic_ph_moon
                : slot == TimeDuas.Slot.EVENING ? R.drawable.ic_k_sunset : R.drawable.ic_ph_sun;
        for (TimeDuas.Dua d : TimeDuas.forSlot(slot)) {
            View card = inf.inflate(R.layout.item_home_dua, row, false);
            String key = getResources().getResourceEntryName(d.title);
            TextView chip = card.findViewById(R.id.dua_slot);
            chip.setText(slot.label);
            startIcon(chip, slotIcon, 14, ContextCompat.getColor(requireContext(), R.color.nz_sun));
            ((TextView) card.findViewById(R.id.dua_title)).setText(d.title);
            ((TextView) card.findViewById(R.id.dua_arabic)).setText(d.arabic);
            ((TextView) card.findViewById(R.id.dua_translit)).setText(d.transliteration);
            ((TextView) card.findViewById(R.id.dua_meaning)).setText(d.meaning);
            ((TextView) card.findViewById(R.id.dua_ref)).setText(d.reference);

            ImageView mark = card.findViewById(R.id.dua_bookmark);
            bindBookmark(mark, key);
            mark.setOnClickListener(v -> {
                SharedPreferences p = duaPrefs();
                Set<String> set = new HashSet<>(p.getStringSet("bookmarks", new HashSet<>()));
                if (!set.remove(key)) set.add(key);
                p.edit().putStringSet("bookmarks", set).apply();
                Haptics.tick(requireContext());
                Fx.pop(v);
                bindBookmark(mark, key);
            });

            TextView recited = card.findViewById(R.id.dua_recited);
            bindRecited(recited, key);
            recited.setOnClickListener(v -> {
                SharedPreferences p = duaPrefs();
                String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                Set<String> set = day.equals(p.getString("recited_day", null))
                        ? new HashSet<>(p.getStringSet("recited", new HashSet<>()))
                        : new HashSet<>();
                if (!set.remove(key)) set.add(key);
                p.edit().putString("recited_day", day).putStringSet("recited", set).apply();
                Haptics.click(requireContext());
                Fx.pop(v);
                bindRecited(recited, key);
            });

            card.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager)
                        requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(getString(d.title),
                        d.arabic + "\n" + d.transliteration + "\n" + getString(d.meaning) + "\n— " + d.reference));
                Fx.pop(v);
                Snackbar.make(requireView(), R.string.home_dua_copied,
                        Snackbar.LENGTH_SHORT).show();
            });
            Fx.glow(card, R.drawable.bg_k_card, accent);
            Fx.haptics(card);
            row.addView(card);
        }
    }

    private SharedPreferences duaPrefs() {
        return UserPrefs.open(requireContext(), UserPrefs.DUAS);
    }

    private void bindBookmark(@NonNull ImageView mark, @NonNull String key) {
        boolean on = duaPrefs().getStringSet("bookmarks", Collections.emptySet()).contains(key);
        mark.setImageResource(on ? R.drawable.ic_k_bookmark_fill : R.drawable.ic_k_bookmark);
        mark.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(
                requireContext(), on ? R.color.nz_sun : R.color.text_secondary)));
        mark.setContentDescription(getString(on ? R.string.dua_unbookmark_cd : R.string.dua_bookmark_cd));
    }

    /** "Mark recited" for today; tomorrow it's unmarked again. */
    private void bindRecited(@NonNull TextView b, @NonNull String key) {
        SharedPreferences p = duaPrefs();
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        boolean on = day.equals(p.getString("recited_day", null))
                && p.getStringSet("recited", Collections.emptySet()).contains(key);
        b.setText(on ? R.string.dua_recited : R.string.dua_mark_recited);
        b.setBackgroundResource(on ? R.drawable.bg_k_nz_btn_primary : R.drawable.bg_k_nz_btn);
        int fg = ContextCompat.getColor(requireContext(), on ? R.color.nz_on_green : R.color.text_primary);
        b.setTextColor(fg);
        startIcon(b, R.drawable.ic_ph_check_circle, 16, fg);
        b.setSelected(on);
    }
}
