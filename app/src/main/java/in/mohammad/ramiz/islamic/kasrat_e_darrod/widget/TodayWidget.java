package in.mohammad.ramiz.islamic.kasrat_e_darrod.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;

import androidx.annotation.LayoutRes;
import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.LocalStats;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.NextUp;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Totals;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.ReminderReceiver;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.PendingOpen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * The Home screen widget: today's darood and days in a row (tap: the tasbih), and when there is
 * room the next prayer (tap: the Prayer tab), or iftar and sehri in Ramadan.
 *
 * It mostly draws with the app closed, so it keeps its own small copy of the last numbers
 * ("kasrat_widget"). It redraws when they change, at each prayer time and at midnight.
 */
public final class TodayWidget extends AppWidgetProvider {
    private static final String TICK = "widget.tick", PREFS = "kasrat_widget";

    // ── The numbers ─────────────────────────────────────────────────────────

    /** App start: listens for new totals and for counts saved without internet. */
    @MainThread
    public static void watch(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        Totals.addListener(s -> keep(app));
        OfflineStore.get(app).addListener(w -> keep(app));
    }

    @MainThread
    private static void keep(@NonNull Context app) {
        String user = Guest.owner(app);
        if (user == null) return;
        OfflineStore store = OfflineStore.get(app);
        if (Guest.ID.equals(user)) {                                 // every number is on this phone
            store.logs(logs -> {
                dto.MyStats s = LocalStats.of(logs, null, LocalDate.now(), ZoneId.systemDefault());
                prefs(app).edit().putString("user", user).putString("day", LocalDate.now().toString())
                        .putLong("count", s.today).putLong("streak", s.currentStreak).apply();
                refresh(app);
            });
            return;
        }
        Totals.Snapshot s = Totals.latest();
        SharedPreferences p = prefs(app);
        String today = LocalDate.now().toString();
        boolean same = user.equals(p.getString("user", null)) && today.equals(p.getString("day", null));
        long count = store.today(), streak;
        if (s == null) {
            // Woken in the background: only the unsent counts are known, and they are in the copy already.
            if (count <= (same ? p.getLong("count", 0) : 0)) return;
            streak = Math.max(1, same ? p.getLong("streak", 0) : 0);
        } else {
            streak = s.streak(store.waiting().today());
        }
        if (same && count == p.getLong("count", -1) && streak == p.getLong("streak", -1)) return;
        p.edit().putString("user", user).putString("day", today).putLong("count", count).putLong("streak", streak).apply();
        refresh(app);
    }

    /** Days in a row, from a copy that may be a day old: it goes on if yesterday had darood. */
    static long streakNow(@Nullable String day, @NonNull LocalDate today, long count, long streak) {
        if (today.toString().equals(day)) return streak;
        return today.minusDays(1).toString().equals(day) && count > 0 ? streak : 0;
    }

    @NonNull
    private static SharedPreferences prefs(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ── When to draw ────────────────────────────────────────────────────────

    @NonNull
    private static ComponentName name(@NonNull Context ctx) { return new ComponentName(ctx, TodayWidget.class); }

    /** Is it on the Home screen? */
    public static boolean placed(@NonNull Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        return m != null && m.getAppWidgetIds(name(ctx)).length > 0;
    }

    /** After anything it shows changes: the numbers, the target, prayer times, the language, the account. */
    public static void refresh(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        if (!placed(app)) return;
        AppWidgetManager.getInstance(app).updateAppWidget(name(app), draw(app));
        tickLater(app);
    }

    @Override
    public void onUpdate(@NonNull Context ctx, @NonNull AppWidgetManager m, @NonNull int[] ids) { refresh(ctx); }

    @Override
    public void onEnabled(@NonNull Context ctx) { Reminders.sync(ctx); }     // keeps prayer times coming

    @Override
    public void onDisabled(@NonNull Context ctx) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(tick(ctx));
    }

    @Override
    public void onReceive(@NonNull Context ctx, @NonNull Intent i) {
        if (TICK.equals(i.getAction())) refresh(ctx);
        else super.onReceive(ctx, i);
    }

    /** At the next prayer or midnight, whichever is first. It doesn't wake the phone: nobody is looking then. */
    private static void tickLater(@NonNull Context app) {
        AlarmManager am = app.getSystemService(AlarmManager.class);
        if (am == null) return;
        long at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        NextUp next = NextUp.get(app);
        if (next != null) at = Math.min(at, next.at.toInstant().toEpochMilli());
        am.set(AlarmManager.RTC, at + 1_000, tick(app));
    }

    @NonNull
    private static PendingIntent tick(@NonNull Context ctx) {
        return PendingIntent.getBroadcast(ctx, 0, new Intent(ctx, TodayWidget.class).setAction(TICK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // ── Drawing ─────────────────────────────────────────────────────────────

    /** Android shows the largest one that fits. */
    @NonNull
    private static RemoteViews draw(@NonNull Context app) {
        Context c = ReminderReceiver.localized(app, new AppPrefs(app).lang());
        NextUp next = NextUp.get(app);
        return new RemoteViews(Map.of(
                new SizeF(100, 90), count(app, c, R.layout.widget_today_small, R.plurals.p_days),
                new SizeF(230, 90), wide(app, c, next)));
    }

    @NonNull
    private static RemoteViews count(@NonNull Context app, @NonNull Context c, @LayoutRes int layout, int days) {
        RemoteViews v = new RemoteViews(app.getPackageName(), layout);
        v.setOnClickPendingIntent(R.id.widget_count_box, PendingOpen.tap(app, 21, PendingOpen.TASBIH));
        String user = Guest.owner(app);
        boolean in = user != null;
        v.setTextViewText(R.id.widget_label, c.getString(in ? R.string.p_widget_today : R.string.p_widget_sign_in));
        v.setViewVisibility(R.id.widget_count, in ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.widget_target, in ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.widget_streak_row, View.GONE);
        if (!in) {
            v.setContentDescription(R.id.widget_count_box, c.getString(R.string.p_widget_sign_in));
            return v;
        }
        SharedPreferences p = prefs(app);
        boolean mine = user.equals(p.getString("user", null));
        LocalDate today = LocalDate.now();
        String day = mine ? p.getString("day", null) : null;
        long count = p.getLong("count", 0);
        long streak = streakNow(day, today, count, p.getLong("streak", 0));
        String done = Numbers.format(today.toString().equals(day) ? count : 0);
        String goal = Numbers.format(new AppPrefs(app).targetToday());
        v.setTextViewText(R.id.widget_count, done);
        v.setTextViewText(R.id.widget_target, c.getString(R.string.d_of_target, goal));
        if (streak > 1) {
            v.setViewVisibility(R.id.widget_streak_row, View.VISIBLE);
            v.setTextViewText(R.id.widget_streak,
                    c.getResources().getQuantityString(days, (int) streak, Numbers.format(streak)));
        }
        v.setContentDescription(R.id.widget_count_box, c.getString(R.string.p_widget_cd, done, goal));
        return v;
    }

    @NonNull
    private static RemoteViews wide(@NonNull Context app, @NonNull Context c, @Nullable NextUp next) {
        RemoteViews v = count(app, c, R.layout.widget_today_wide, R.plurals.d_days_row);
        boolean fast = next != null && next.kind != NextUp.Kind.PRAYER;
        v.setOnClickPendingIntent(R.id.widget_prayer_box,
                PendingOpen.tap(app, 22, fast ? PendingOpen.RAMADAN : PendingOpen.PRAYER));
        v.setTextViewText(R.id.widget_prayer, next == null ? c.getString(R.string.p_widget_city) : next.word(c));
        v.setViewVisibility(R.id.widget_prayer_time, next == null ? View.GONE : View.VISIBLE);
        if (next != null) {
            v.setTextViewText(R.id.widget_prayer_time,
                    PrayerTimes.clock(c, next.at));
        }
        return v;
    }

    // ── Adding it ───────────────────────────────────────────────────────────

    /** Asks the Home screen to add it. False when this phone's Home screen can't be asked. */
    public static boolean offer(@NonNull Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        return m != null && m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(name(ctx), null, null);
    }
}
