package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.google.gson.JsonObject;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.function.IntConsumer;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.BuildConfig;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.HiddenPeople;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrefsSync;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.NoorMessagingService;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.LoginActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.Restart;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.AskNumber;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.ChoiceSheet;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.MoonChoice;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SegmentRow;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SettingRows;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.DetailsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.RulesActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.ReportsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.CityActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.RamadanActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.DeveloperInfoActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.EditMe;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.SignOut;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Links;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Settings: text size, reminders, counting, the app. What few people need is behind "More
 * settings" (this same screen with {@link #MORE}).
 *
 * Choices kept on the server (reminder, prayer method, name on boards, news) are sent one at a
 * time, show at once, and go back if saving fails. The rest stays on this phone (AppPrefs) or
 * goes to the account through PrefsSync.
 */
public class SettingsActivity extends BaseActivity {

    /** AlAdhan methods offered; the common ones for South Asia and the Gulf. */
    private static final int[] METHOD_IDS = {1, 2, 3, 4, 5, 8, 15, 16};
    private static final int[] ROUNDS = {33, 100, 1000};
    private static final int[] TARGETS = {100, 300, 500, 1000, 1500, 3000, 5000};
    private static final int[] MOON = {R.string.r_earlier, R.string.r_same, R.string.r_later};
    private static final int[] MOON_DAYS = {1, 0, -1};              // as in MoonChoice
    private static final String REMINDERS = "reminders", MORE = "more";

    /** Opens at the reminders (Home's and Me's Reminders). */
    @NonNull
    public static Intent reminders(@NonNull Context ctx) {
        return new Intent(ctx, SettingsActivity.class).putExtra(REMINDERS, true);
    }

    private AppPrefs app;
    private dto.Preferences prefs = new dto.Preferences();
    private boolean loaded, more, admin, guest;                     // admin: looks after reports
    private int saving;
    private LinearLayout rows;
    @Nullable private View remindersAt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        app = new AppPrefs(this);
        more = getIntent().getBooleanExtra(MORE, false);
        // The phone's copies, so the screen is useful before (or without) the server.
        prefs.prayerMethod = app.prayerMethod();
        prefs.prayerSchool = app.prayerSchool();
        prefs.reminders.enabled = app.reminderOn();
        prefs.reminders.time = app.reminderTime();
        rows = findViewById(R.id.settings_rows);
        ((TextView) findViewById(R.id.settings_title)).setText(more ? R.string.st_more : R.string.me_k_settings);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.settings_retry).setOnClickListener(v -> load());
        findViewById(R.id.settings_end).setVisibility(more ? View.GONE : View.VISIBLE);
        findViewById(R.id.settings_more).setOnClickListener(v -> startActivity(
                new Intent(this, SettingsActivity.class).putExtra(MORE, true)));
        guest = Guest.on(this);
        MaterialButton out = findViewById(R.id.settings_signout);
        if (guest) out.setText(R.string.login_sign_in);
        out.setOnClickListener(v -> {
            if (guest) startActivity(LoginActivity.fromGuest(this));
            else SignOut.confirm(this);
        });
        findViewById(R.id.settings_delete).setVisibility(guest ? View.GONE : View.VISIBLE);
        findViewById(R.id.settings_delete).setOnClickListener(v ->
                startActivity(new Intent(this, DeleteAccountActivity.class)));
        render();
        load();
        if (savedInstanceState != null) return;
        Motion.enterStack(findViewById(R.id.settings_column));
        Restart.scrollBack(findViewById(R.id.settings_scroll));
        if (!Restart.now() && getIntent().getBooleanExtra(REMINDERS, false)) showReminders();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        render();                                                   // the city may have changed
    }

    private void showReminders() {
        NestedScrollView scroll = findViewById(R.id.settings_scroll);
        scroll.post(() -> {
            if (remindersAt == null) return;
            Rect r = new Rect(0, 0, remindersAt.getWidth(), remindersAt.getHeight());
            scroll.offsetDescendantRectToMyCoords(remindersAt, r);
            scroll.scrollTo(0, Math.max(0, r.top - Math.round(64 * getResources().getDisplayMetrics().density)));
        });
    }

    private void load() {
        findViewById(R.id.settings_error).setVisibility(View.GONE);
        if (guest) {                                                // everything offered is this phone's
            loaded = true;
            render();
            return;
        }
        busy(+1);
        ApiClient.get(this).me().enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> call, @NonNull Response<dto.UserDto> r) {
                busy(-1);
                if (isFinishing()) return;
                if (!r.isSuccessful() || r.body() == null || r.body().preferences == null) {
                    Motion.show(findViewById(R.id.settings_error));
                    return;
                }
                prefs = r.body().preferences;
                if (prefs.reminders == null) prefs.reminders = new dto.Reminders();
                if (prefs.notify == null) prefs.notify = new dto.Notify();
                app.setPrayer(prefs.prayerMethod, prefs.prayerSchool);
                loaded = true;
                admin = "super_admin".equals(r.body().role);
                PrefsSync.take(SettingsActivity.this, prefs);
                keepOnPhone();
                render();
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> call, @NonNull Throwable t) {
                busy(-1);
                if (!isFinishing()) Motion.show(findViewById(R.id.settings_error));
            }
        });
    }

    // ── What is on the screen ───────────────────────────────────────────────

    /** From a tap: after it is done, because this takes the tapped line away. */
    private void renderSoon() { rows.post(() -> { if (!isFinishing()) render(); }); }

    private void render() {
        rows.removeAllViews();
        if (more) renderMore();
        else renderMain();
    }

    private void renderMain() {
        textSize();

        LinearLayout g = SettingRows.group(rows, R.string.d_tile_reminders);
        remindersAt = g;
        dto.Reminders r = prefs.reminders;
        online(SettingRows.toggle(g, getString(R.string.st_every_day, clock(r.time)), null, r.enabled, on -> {
            save(nested("reminders", "enabled", on), () -> r.enabled = on, () -> r.enabled = !on);
            renderSoon();                                           // the line for the time comes or goes
            if (on) warnIfBlocked();
        }));
        if (r.enabled) online(line(g, R.string.st_change_time, clock(r.time), v -> pickTime(r)));
        SettingRows.toggle(g, getString(R.string.st_friday), null, app.fridayReminder(), on -> {
            app.setFridayReminder(on);
            remindersChanged(on);
        });
        int prayers = Integer.bitCount(app.nudges());
        SettingRows.toggle(g, getString(R.string.st_prayers),
                prayers > 0 && prayers < 5 ? getString(R.string.st_prayers_some) : null, prayers > 0, on -> {
                    app.setPrayerNudges(on);
                    PrefsSync.changed(this);
                    remindersChanged(on);
                    if (prayers > 0 && prayers < 5) renderSoon();
                });

        g = SettingRows.group(rows, R.string.st_counting);
        line(g, R.string.d_target_title, Numbers.format(app.dailyIntention()), v -> pickTarget());
        SettingRows.toggle(g, getString(R.string.st_vibrate), null, app.haptics(), app::setHaptics);
        SettingRows.toggle(g, getString(R.string.st_screen_on), null, app.keepScreenOn(), app::setKeepScreenOn);

        g = SettingRows.group(rows, R.string.st_app);
        String name = new TokenStore(this).userName();
        if (!guest) line(g, R.string.hint_name, name, v -> EditMe.name(this, this::render));
        if (!guest) line(g, R.string.dt_mine, null, v -> startActivity(DetailsActivity.edit(this)));
        line(g, R.string.set_k_language, getString(Languages.name(this)), v -> Languages.pick(this));
        SettingRows.toggle(g, getString(R.string.st_dark), null, AppPrefs.isDark(this),
                on -> theme(on ? AppPrefs.THEME_DARK : AppPrefs.THEME_LIGHT));
        PrayerTimes.Place place = PrayerTimes.place(this);
        line(g, R.string.st_city, place == null ? getString(R.string.st_city_none)
                        : place.name == null ? getString(R.string.st_city_here) : place.name,
                v -> startActivity(CityActivity.intent(this, false)));
        line(g, R.string.st_islamic_date, moonNow(), v -> pickMoon());
        if (!guest) online(SettingRows.toggle(g, getString(R.string.st_show_name), getString(R.string.st_show_name_sub),
                !prefs.hideOnBoards, on -> save(field("hide_on_boards", !on),
                        () -> prefs.hideOnBoards = !on, () -> prefs.hideOnBoards = on)));
    }

    private void theme(int mode) {
        int phone = Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean dark = mode == AppPrefs.THEME_SYSTEM ? phone == Configuration.UI_MODE_NIGHT_YES : mode == AppPrefs.THEME_DARK;
        if (dark == AppPrefs.isDark(this)) app.setTheme(mode);      // looks the same: nothing to draw again
        else Restart.after(this, () -> app.setTheme(mode));
    }

    /** The "More settings" page. */
    public boolean isMore() { return more; }

    private void textSize() {
        SettingRows.group(rows, R.string.st_text_size);
        float dp = getResources().getDisplayMetrics().density;
        SegmentRow sizes = new SegmentRow(this);
        sizes.set(new CharSequence[]{getString(R.string.st_normal), getString(R.string.st_large), getString(R.string.st_largest)},
                i -> {
                    if (i == app.textSize()) return;
                    Restart.after(this, () -> app.setTextSize(i));
                });
        sizes.pick(app.textSize());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Math.round(12 * dp), Math.round(10 * dp), Math.round(12 * dp), 0);
        rows.addView(sizes, lp);
        TextView sample = new TextView(this);
        sample.setTextAppearance(R.style.TextAppearance_D_BodyStrong);
        sample.setText(R.string.st_text_sample);
        sample.setPadding(Math.round(16 * dp), Math.round(12 * dp), Math.round(16 * dp), 0);
        rows.addView(sample);
    }

    private void renderMore() {
        LinearLayout g = SettingRows.group(rows, R.string.tab_tasbih);
        line(g, R.string.st_beads, Numbers.format(app.tasbihTarget()), v -> pickRound());
        SettingRows.toggle(g, getString(R.string.st_sound), null, app.sound(), app::setSound);
        line(g, R.string.p_widget_add, null, v -> addWidget());

        g = SettingRows.group(rows, R.string.st_prayer_ramadan);
        line(g, R.string.st_asr, getString(prefs.prayerSchool == 1 ? R.string.settings_asr_hanafi
                : R.string.settings_asr_shafi), v -> pickSchool());
        SettingRows.line(g, 0, getString(R.string.st_method), methodName(prefs.prayerMethod), null, v -> pickMethod());
        line(g, R.string.r_settings, null, v -> startActivity(new Intent(this, RamadanActivity.class)));

        if (!guest) {
            g = SettingRows.group(rows, R.string.st_news);
            dto.Notify n = prefs.notify;
            news(g, R.string.st_news_groups, "groups", n.groups, on -> n.groups = on);
            news(g, R.string.st_news_streak, "streak", n.streak, on -> n.streak = on);
            news(g, R.string.st_news_others, "activity", n.activity, on -> n.activity = on);
            news(g, R.string.st_news_app, "system", n.system, on -> n.system = on);
        }

        g = SettingRows.group(rows, R.string.st_app);
        SettingRows.toggle(g, getString(R.string.st_dark_phone), null, app.theme() == AppPrefs.THEME_SYSTEM,
                on -> theme(on ? AppPrefs.THEME_SYSTEM
                        : AppPrefs.isDark(this) ? AppPrefs.THEME_DARK : AppPrefs.THEME_LIGHT));
        if (!guest) line(g, R.string.st_hidden, null, v -> showHiddenAgain());

        g = SettingRows.group(rows, R.string.st_about);
        if (admin) line(g, R.string.ad_title, null, v -> startActivity(new Intent(this, ReportsActivity.class)));
        line(g, R.string.ru_title, null, v -> startActivity(RulesActivity.read(this)));
        line(g, R.string.st_privacy, null, v -> Links.page(this, "privacy"));
        SettingRows.toggle(g, getString(R.string.mo_share), getString(R.string.mo_share_sub), app.shareUsage(),
                on -> Monitor.share(this, on));
        line(g, R.string.st_about_app, BuildConfig.VERSION_NAME,
                v -> startActivity(new Intent(this, DeveloperInfoActivity.class)));
        line(g, R.string.set_k_rate, null, v -> rate());
    }

    private void news(@NonNull LinearLayout g, @StringRes int label, @NonNull String key, boolean now,
                      @NonNull SettingRows.Toggled set) {
        online(SettingRows.toggle(g, getString(label), null, now,
                on -> save(nested("notify", key, on), () -> set.on(on), () -> set.on(!on))));
    }

    @NonNull
    private View line(@NonNull LinearLayout g, @StringRes int label, @Nullable String value, @NonNull View.OnClickListener click) {
        return SettingRows.line(g, 0, getString(label), null, value, click);
    }

    /** Kept on the server: grey until its answer is here. */
    private void online(@NonNull View line) { SettingRows.enable(line, loaded); }

    // ── On this phone ───────────────────────────────────────────────────────

    private void pickTarget() {
        choose(R.string.d_target_title, R.string.d_target_sub, TARGETS, app.dailyIntention(), 1_000_000, n -> {
            app.setDailyIntention(n);
            TodayWidget.refresh(this);
            render();
        });
    }

    private void pickRound() {
        choose(R.string.st_beads, R.string.set_k_tasbih_sub, ROUNDS, app.tasbihTarget(), 99_999, n -> {
            app.setTasbihTarget(n);
            render();
        });
    }

    private void choose(@StringRes int title, @StringRes int sub, @NonNull int[] options, int now, int most,
                        @NonNull IntConsumer done) {
        ChoiceSheet s = ChoiceSheet.with(this).title(title).subtitle(sub);
        boolean listed = false;
        for (int n : options) {
            listed |= n == now;
            s.option(0, Numbers.format(n), null, n == now, () -> done.accept(n));
        }
        s.option(R.drawable.ic_d_pencil, getString(R.string.g_other), listed ? null : Numbers.format(now), !listed,
                () -> AskNumber.ask(this, title, now, 1, most, n -> done.accept((int) n)));
        s.show();
    }

    private void addWidget() {
        if (!TodayWidget.offer(this)) {
            KasratDialog.with(this).title(R.string.p_widget_add).body(R.string.p_widget_how)
                    .primary(R.string.d_ok, KasratDialog::dismiss).show();
        }
    }

    @Nullable
    private String moonNow() {
        for (int i = 0; i < MOON.length; i++) if (Dates.hijriOffset() == MOON_DAYS[i]) return getString(MOON[i]);
        return null;
    }

    private void pickMoon() {
        ChoiceSheet s = ChoiceSheet.with(this).title(R.string.st_islamic_date).subtitle(R.string.st_islamic_date_sub);
        for (int i = 0; i < MOON.length; i++) {
            int days = MOON_DAYS[i];
            s.option(R.drawable.ic_d_moon, getString(MOON[i]), null, Dates.hijriOffset() == days, () -> {
                MoonChoice.set(this, days);
                render();
            });
        }
        s.show();
    }

    private void remindersChanged(boolean on) {
        Reminders.sync(this);
        if (on) warnIfBlocked();
    }

    /** A reminder that's switched on but can't be shown: say so, with the way to fix it. */
    private void warnIfBlocked() {
        if (NotificationManagerCompat.from(this).areNotificationsEnabled()) return;
        Snackbar.make(findViewById(R.id.settings_scroll), R.string.reminder_blocked, Snackbar.LENGTH_LONG)
                .setAction(R.string.reminder_allow, v -> startActivity(
                        new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())))
                .show();
    }

    // ── On the server ───────────────────────────────────────────────────────

    @NonNull
    private String clock(@Nullable String hhmm) {
        return time(hhmm).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
    }

    @NonNull
    private static LocalTime time(@Nullable String hhmm) {
        try {
            return LocalTime.parse(hhmm == null ? "21:00" : hhmm);
        } catch (RuntimeException e) {
            return LocalTime.of(21, 0);
        }
    }

    private void pickTime(@NonNull dto.Reminders r) {
        LocalTime t = time(r.time);
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(DateFormat.is24HourFormat(this) ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                .setHour(t.getHour()).setMinute(t.getMinute()).setTitleText(R.string.st_change_time).build();
        picker.addOnPositiveButtonClickListener(x -> {
            String now = String.format(Locale.US, "%02d:%02d", picker.getHour(), picker.getMinute()), before = r.time;
            JsonObject inner = new JsonObject();
            inner.addProperty("enabled", true);
            inner.addProperty("time", now);
            JsonObject p = new JsonObject();
            p.add("reminders", inner);
            save(wrap(p), () -> r.time = now, () -> r.time = before);
            render();
        });
        picker.show(getSupportFragmentManager(), "reminder_time");
    }

    private void pickMethod() {
        ChoiceSheet s = ChoiceSheet.with(this).title(R.string.st_method).subtitle(R.string.settings_prayer_method_sub);
        for (int id : METHOD_IDS) {
            s.option(0, methodName(id), null, id == prefs.prayerMethod, () -> setPrayer(id, prefs.prayerSchool));
        }
        s.show();
    }

    private void pickSchool() {
        ChoiceSheet.with(this).title(R.string.st_asr)
                .option(0, R.string.settings_asr_hanafi, R.string.settings_asr_hanafi_sub,
                        prefs.prayerSchool == 1, () -> setPrayer(prefs.prayerMethod, 1))
                .option(0, R.string.settings_asr_shafi, R.string.settings_asr_shafi_sub,
                        prefs.prayerSchool == 0, () -> setPrayer(prefs.prayerMethod, 0))
                .show();
    }

    private void setPrayer(int method, int school) {
        int oldMethod = prefs.prayerMethod, oldSchool = prefs.prayerSchool;
        if (method == oldMethod && school == oldSchool) return;
        // The phone's copy changes at once (the times are fetched again with it); the server follows.
        app.setPrayer(method, school);
        PrayerTimes.refresh(this, ok -> { });
        JsonObject p = new JsonObject();
        p.addProperty("prayer_method", method);
        p.addProperty("prayer_school", school);
        save(wrap(p), () -> {
            prefs.prayerMethod = method;
            prefs.prayerSchool = school;
        }, () -> {
            prefs.prayerMethod = oldMethod;
            prefs.prayerSchool = oldSchool;
            app.setPrayer(oldMethod, oldSchool);
        });
        render();
    }

    /** Applies {@code apply} now, sends {@code body}, and runs {@code undo} if that fails. */
    private void save(@NonNull JsonObject body, @NonNull Runnable apply, @NonNull Runnable undo) {
        apply.run();
        keepOnPhone();
        if (guest) return;
        busy(+1);
        ApiClient.get(this).updatePreferences(body).enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> call, @NonNull Response<dto.UserDto> r) {
                busy(-1);
                if (!r.isSuccessful()) failed(undo);
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> call, @NonNull Throwable t) {
                busy(-1);
                failed(undo);
            }
        });
    }

    private void failed(@NonNull Runnable undo) {
        undo.run();
        keepOnPhone();                                              // also when the screen is gone
        if (isFinishing() || isDestroyed()) return;
        render();
        Haptics.reject(this);
        Snackbar.make(findViewById(R.id.settings_scroll), R.string.settings_save_failed, Snackbar.LENGTH_LONG).show();
    }

    /** The phone acts on its own copy: the daily reminder and the community topics. */
    private void keepOnPhone() {
        if (!loaded) return;
        boolean activity = app.notifyActivity(), system = app.notifySystem();
        app.saveServerPrefs(prefs);
        if (activity != app.notifyActivity() || system != app.notifySystem()) NoorMessagingService.syncTopics(this);
        Reminders.sync(this);
    }

    private void showHiddenAgain() {
        KasratDialog.with(this).title(R.string.st_hidden_title).body(R.string.st_hidden_body)
                .primary(R.string.st_hidden_show, d -> {
                    d.busy(true);
                    int[] left = {3};
                    boolean[] ok = {true};
                    for (String kind : new String[]{"user", "group", "khatm"}) {
                        ApiClient.get(this).showAgain(kind).enqueue(new Callback<dto.OkResponse>() {
                            @Override
                            public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) {
                                one(r.isSuccessful());
                            }

                            @Override
                            public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) { one(false); }

                            private void one(boolean worked) {
                                ok[0] &= worked;
                                if (worked && "user".equals(kind)) HiddenPeople.clear(getApplicationContext());
                                if (--left[0] > 0 || isFinishing() || isDestroyed()) return;
                                d.dismiss();
                                Snackbar.make(rows, ok[0] ? R.string.st_hidden_done : R.string.pe_failed,
                                        Snackbar.LENGTH_LONG).show();
                            }
                        });
                    }
                }).secondary(R.string.cancel, null).show();
    }

    @NonNull
    private static JsonObject field(@NonNull String key, boolean value) {
        JsonObject p = new JsonObject();
        p.addProperty(key, value);
        return wrap(p);
    }

    @NonNull
    private static JsonObject nested(@NonNull String group, @NonNull String key, boolean value) {
        JsonObject inner = new JsonObject();
        inner.addProperty(key, value);
        JsonObject p = new JsonObject();
        p.add(group, inner);
        return wrap(p);
    }

    @NonNull
    private static JsonObject wrap(@NonNull JsonObject preferences) {
        JsonObject body = new JsonObject();
        body.add("preferences", preferences);
        return body;
    }

    private void busy(int delta) {
        saving = Math.max(0, saving + delta);
        findViewById(R.id.settings_progress).setVisibility(saving > 0 ? View.VISIBLE : View.INVISIBLE);
    }

    private void rate() {
        String pkg = getPackageName();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)));
        } catch (ActivityNotFoundException e) {
            Links.open(this, new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + pkg)));
        }
    }

    @NonNull
    private String methodName(int id) {
        switch (id) {
            case 1: return getString(R.string.method_karachi);
            case 2: return getString(R.string.method_isna);
            case 3: return getString(R.string.method_mwl);
            case 4: return getString(R.string.method_umm_al_qura);
            case 5: return getString(R.string.method_egypt);
            case 8: return getString(R.string.method_gulf);
            case 15: return getString(R.string.method_moonsighting);
            case 16: return getString(R.string.method_dubai);
            default: return getString(R.string.method_other, id);
        }
    }
}
