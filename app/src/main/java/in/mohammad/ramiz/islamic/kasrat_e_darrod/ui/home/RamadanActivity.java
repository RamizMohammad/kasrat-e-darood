package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Date;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.NextUp;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrefsSync;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Ramadan;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.ChoiceSheet;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.MoonChoice;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.RamadanDaysView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;

/**
 * Ramadan: how long until iftar or the end of sehri, a reminder for each, which day it is, a
 * darood target of its own, and the local moon sighting. Before Ramadan it counts the days.
 */
public final class RamadanActivity extends BaseActivity {
    private static final int[] TARGETS = {1000, 1500, 3000, 5000, 10_000};
    private static final int[] BEFORE = {15, 30, 45, 60, 90};

    private AppPrefs prefs;
    private boolean loading = true;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            render();
            clock.removeCallbacks(this);
            clock.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ramadan);
        prefs = new AppPrefs(this);
        EdgeInsets.padTop(findViewById(R.id.bar));
        EdgeInsets.padBottom(findViewById(R.id.ramadan_scroll), false);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.ramadan_city).setOnClickListener(v -> startActivity(CityActivity.intent(this, false)));
        findViewById(R.id.ramadan_change).setOnClickListener(v -> pickTarget());
        ((BeadRowView) findViewById(R.id.ramadan_beads)).setColors(ContextCompat.getColor(this, R.color.d_gold),
                ContextCompat.getColor(this, R.color.d_saved_bead_off));
        MoonChoice.bind(findViewById(R.id.ramadan_moon), this::render);
        View sehri = findViewById(R.id.ramadan_sehri).findViewById(R.id.prayer_text);
        sehri.setBackgroundResource(R.drawable.bg_d_row);
        sehri.setOnClickListener(v -> pickBefore());
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.ramadan_column));
    }

    @Override
    protected void onResume() {
        super.onResume();
        Reminders.sync(this);                       // back from allowing alarms on time
        tick.run();
        PrayerTimes.refresh(this, ok -> {
            loading = false;
            if (!isFinishing() && !isDestroyed()) render();
        });
    }

    @Override
    protected void onPause() {
        clock.removeCallbacks(tick);
        super.onPause();
    }

    private TextView text(int id) { return findViewById(id); }

    @NonNull
    private static Date noon(@NonNull LocalDate d) {
        return Date.from(d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant());
    }

    // ── What shows ──────────────────────────────────────────────────────────

    private void render() {
        ZonedDateTime now = PrayerTimes.now(this);
        LocalDate today = now.toLocalDate(), start = Ramadan.start(today);
        boolean in = Ramadan.is(today);
        PrayerTimes.Day d = PrayerTimes.day(this, today);
        LocalDate shown = in ? today : start;                    // the fast whose times the rows show
        findViewById(R.id.ramadan_fast).setVisibility(View.GONE);

        if (!in) {
            int days = Ramadan.daysUntil(today);
            top(getString(R.string.r_starts), getResources().getQuantityString(R.plurals.r_days, days, Numbers.format(days)),
                    getString(R.string.r_starts_on, Dates.gregorianShort(noon(start))));
        } else if (d == null) {
            top(getString(R.string.p_ramadan), getString(R.string.r_day_of, Ramadan.day(today), Ramadan.length(start)), "");
        } else if (now.isBefore(d.at(PrayerTimes.FAJR))) {
            waitFor(R.string.p_sehri_ends, now, d.at(PrayerTimes.FAJR));
        } else if (now.isBefore(d.at(PrayerTimes.MAGHRIB))) {
            waitFor(R.string.p_iftar, now, d.at(PrayerTimes.MAGHRIB));
            fast(now, d.at(PrayerTimes.FAJR), d.at(PrayerTimes.MAGHRIB));
        } else if (Ramadan.is(today.plusDays(1))) {
            shown = today.plusDays(1);
            PrayerTimes.Day t = PrayerTimes.day(this, shown);
            waitFor(R.string.p_sehri_ends, now, (t == null ? d : t).at(PrayerTimes.FAJR).with(shown));
        } else {
            top("", getString(R.string.r_over), getString(R.string.r_over_sub));
        }
        text(R.id.ramadan_which).setText(shown.equals(today) ? getString(R.string.p_today)
                : in ? getString(R.string.p_tomorrow) : Dates.gregorianShort(noon(shown)));
        rows(PrayerTimes.day(this, shown), in);
        days(today, start, in, d != null && now.isBefore(d.at(PrayerTimes.FAJR)));

        int target = prefs.ramadanTarget();
        text(R.id.ramadan_target).setText(target == 0 ? getString(R.string.r_target_same)
                : getString(R.string.r_target_day, Numbers.format(target)));
        text(R.id.ramadan_moon_title).setText(in ? R.string.r_moon : R.string.r_moon_before);
    }

    private void top(@NonNull String label, @NonNull String big, @NonNull String below) {
        text(R.id.ramadan_label).setText(label);
        text(R.id.ramadan_label).setVisibility(label.isEmpty() ? View.GONE : View.VISIBLE);
        text(R.id.ramadan_big).setText(big);
        text(R.id.ramadan_at).setText(below);
        text(R.id.ramadan_at).setVisibility(below.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void waitFor(int what, @NonNull ZonedDateTime now, @NonNull ZonedDateTime at) {
        top(getString(what), getString(R.string.p_in, NextUp.left(this, PrayerTimes.minutes(now, at))),
                getString(R.string.r_at, PrayerTimes.clock(this, at)));
    }

    /** The fast so far, as beads. */
    private void fast(@NonNull ZonedDateTime now, @NonNull ZonedDateTime from, @NonNull ZonedDateTime to) {
        findViewById(R.id.ramadan_fast).setVisibility(View.VISIBLE);
        ((BeadRowView) findViewById(R.id.ramadan_beads)).setProgress(PrayerTimes.minutes(from, now),
                PrayerTimes.minutes(from, to));
        text(R.id.ramadan_from).setText(getString(R.string.r_sehri_was, PrayerTimes.clock(this, from)));
        text(R.id.ramadan_to).setText(getString(R.string.r_iftar_is, PrayerTimes.clock(this, to)));
    }

    private void rows(@Nullable PrayerTimes.Day d, boolean in) {
        row(R.id.ramadan_sehri, R.string.p_sehri_ends, getString(R.string.r_sehri_sub, prefs.sehriBefore()),
                d == null ? null : d.at(PrayerTimes.FAJR), prefs.sehriAlert(), () -> {
                    prefs.setSehriAlert(!prefs.sehriAlert());
                    reminder(prefs.sehriAlert());
                });
        row(R.id.ramadan_iftar, R.string.p_iftar, getString(R.string.r_iftar_sub),
                d == null ? null : d.at(PrayerTimes.MAGHRIB), prefs.iftarAlert(), () -> {
                    prefs.setIftarAlert(!prefs.iftarAlert());
                    reminder(prefs.iftarAlert());
                });
        boolean city = PrayerTimes.place(this) != null;
        boolean ask = d == null && !city;
        findViewById(R.id.ramadan_city).setVisibility(ask ? View.VISIBLE : View.GONE);
        text(R.id.ramadan_note).setText(d != null ? R.string.r_note : ask ? R.string.r_need_city
                : loading ? R.string.p_loading
                : PrayerTimes.day(this, PrayerTimes.now(this).toLocalDate()) != null && !in ? R.string.r_first_later
                : R.string.r_need_net);
    }

    private void row(int id, int name, @NonNull String sub, @Nullable ZonedDateTime at, boolean on, @NonNull Runnable toggle) {
        View row = findViewById(id);
        ((TextView) row.findViewById(R.id.prayer_name)).setText(name);
        TextView s = row.findViewById(R.id.prayer_sub);
        s.setText(sub);
        s.setVisibility(View.VISIBLE);
        TextView time = row.findViewById(R.id.prayer_time);
        time.setText(at == null ? "" : PrayerTimes.clock(this, at));
        BellButton.bind(row.findViewById(R.id.prayer_bell), getString(name), on, toggle);
    }

    /** {@code early}: after midnight and before Fajr, so the night going on belongs to today. */
    private void days(@NonNull LocalDate today, @NonNull LocalDate start, boolean in, boolean early) {
        int length = Ramadan.length(start), day = in ? Ramadan.day(today) : 0;
        ((RamadanDaysView) findViewById(R.id.ramadan_days)).setDays(day, length);
        text(R.id.ramadan_day).setText(in ? getString(R.string.r_day_of, day, length) : Dates.gregorianMonthYear(noon(start)));
        int night = early ? day : day + 1;
        TextView ten = text(R.id.ramadan_ten);
        ten.setVisibility(night > length ? View.GONE : View.VISIBLE);
        ten.setText(night >= Ramadan.LAST_TEN ? getString(R.string.r_tonight, night)
                : getString(R.string.r_last_ten, Dates.gregorianShort(noon(start.plusDays(Ramadan.LAST_TEN - 2)))));
    }

    // ── Choices ─────────────────────────────────────────────────────────────

    private void changed() {
        PrefsSync.changed(this);
        Reminders.sync(this);
        TodayWidget.refresh(this);
        render();
    }

    private void reminder(boolean on) {
        changed();
        if (!on) return;
        BellButton.warnIfBlocked(findViewById(R.id.root));
        if (Reminders.onTime(this)) return;
        KasratDialog.with(this).title(R.string.r_exact_title).body(getString(R.string.r_exact_body))
                .primary(R.string.r_exact_yes, d -> {
                    d.dismiss();
                    try {
                        startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.fromParts("package", getPackageName(), null)));
                    } catch (ActivityNotFoundException e) {
                        // This phone has no such screen: the reminders come the ordinary way.
                    }
                })
                .secondary(R.string.r_exact_no, () -> { })
                .show();
    }

    private void pickBefore() {
        Haptics.tick(this);
        ChoiceSheet s = ChoiceSheet.with(this).title(R.string.r_before_title).subtitle(R.string.r_before_sub);
        for (int m : BEFORE) {
            s.option(0, getString(R.string.r_minutes, m), null, m == prefs.sehriBefore(), () -> {
                prefs.setSehriBefore(m);
                changed();
            });
        }
        s.show();
    }

    private void pickTarget() {
        Haptics.tick(this);
        int now = prefs.ramadanTarget();
        ChoiceSheet s = ChoiceSheet.with(this).title(R.string.r_target).subtitle(R.string.d_target_sub)
                .option(0, getString(R.string.r_target_same), Numbers.format(prefs.dailyIntention()), now == 0, () -> target(0));
        for (int n : TARGETS) s.option(0, Numbers.format(n), null, n == now, () -> target(n));
        s.show();
    }

    private void target(int n) {
        prefs.setRamadanTarget(n);
        changed();
    }
}
