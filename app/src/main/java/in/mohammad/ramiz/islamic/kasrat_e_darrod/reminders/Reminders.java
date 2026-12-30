package in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.function.Predicate;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerWorker;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Ramadan;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;

/**
 * The reminders, scheduled on the phone: your daily time, Friday morning, a nudge after the
 * prayers you chose, and in Ramadan before sehri ends and at iftar.
 *
 * Only the next one of each kind is ever set; when it fires, ReminderReceiver sets the one after.
 * They are ordinary (inexact) alarms, which need no permission: Android may deliver them some
 * minutes late to save battery. Sehri and iftar can't be late, so they are exact when the person
 * allows "Alarms and reminders" (asked for when they are turned on).
 */
public final class Reminders {
    static final String DAILY = "reminder.daily", FRIDAY = "reminder.friday", PRAYER = "reminder.prayer",
            SEHRI = "reminder.sehri", IFTAR = "reminder.iftar", RENEW = "reminder.renew";
    static final String EXTRA_PRAYER = "prayer";       // 0 Fajr … 4 Isha
    static final String EXTRA_EVENT = "event";         // when sehri ends / iftar begins, epoch ms

    private static final LocalTime FRIDAY_AT = LocalTime.of(10, 30);
    private static final int AFTER_PRAYER_MIN = 15;

    private Reminders() { }

    /** Call after anything they depend on changes: a setting, sign-in or -out, prayer times, a restart. */
    public static void sync(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        AppPrefs prefs = new AppPrefs(app);
        boolean on = new TokenStore(app).userId() != null;
        ZonedDateTime now = ZonedDateTime.now();
        set(app, DAILY, on && prefs.reminderOn() ? nextDaily(now, prefs.reminderTime(), prefs.reminderDays()) : null, null);
        set(app, FRIDAY, on && prefs.fridayReminder() ? nextFriday(now) : null, null);

        boolean needsTimes = on && (prefs.prayerNudges() || prefs.sehriAlert() || prefs.iftarAlert());
        List<PrayerTimes.Day> days = needsTimes ? PrayerTimes.around(app) : List.of();
        Nudge n = nextPrayer(now, days, prefs.nudges());
        set(app, PRAYER, n == null ? null : n.at, n);
        Nudge s = on && prefs.sehriAlert() ? nextSehri(now, days, prefs.sehriBefore(), Ramadan::is) : null;
        set(app, SEHRI, s == null ? null : s.at, s);
        Nudge i = on && prefs.iftarAlert() ? nextIftar(now, days, Ramadan::is) : null;
        set(app, IFTAR, i == null ? null : i.at, i);

        // Looks again tomorrow, so that Ramadan and a new month's times are noticed with the app closed.
        needsTimes |= TodayWidget.placed(app);
        set(app, RENEW, needsTimes ? now.plusDays(1) : null, null);
        if (needsTimes && PrayerTimes.incomplete(app)) PrayerWorker.enqueue(app);
    }

    private static void set(@NonNull Context app, @NonNull String action, @Nullable ZonedDateTime at, @Nullable Nudge n) {
        AlarmManager am = app.getSystemService(AlarmManager.class);
        if (am == null) return;
        Intent i = new Intent(app, ReminderReceiver.class).setAction(action);
        if (n != null) i.putExtra(EXTRA_PRAYER, n.prayer).putExtra(EXTRA_EVENT, n.event.toInstant().toEpochMilli());
        PendingIntent pi = PendingIntent.getBroadcast(app, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (at == null) {
            am.cancel(pi);
            return;
        }
        long when = at.toInstant().toEpochMilli();
        boolean onTime = SEHRI.equals(action) || IFTAR.equals(action);
        if (RENEW.equals(action)) {
            am.set(AlarmManager.RTC, when, pi);                    // never wakes the phone
        } else if (onTime && am.canScheduleExactAlarms()) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } catch (SecurityException e) {                        // taken back this very moment
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }

    /** May sehri and iftar come on the minute? */
    public static boolean onTime(@NonNull Context ctx) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        return am != null && am.canScheduleExactAlarms();
    }

    // ── When (plain java.time, so they can be unit-tested) ──────────────────

    /** {@code days}: digits 0 (Monday) … 6 (Sunday), as the server stores them. */
    static ZonedDateTime nextDaily(@NonNull ZonedDateTime now, @NonNull String hhmm, @NonNull String days) {
        LocalTime t;
        try {
            t = LocalTime.parse(hhmm);
        } catch (RuntimeException e) {
            return null;
        }
        for (int i = 0; i <= 7; i++) {
            LocalDate d = now.toLocalDate().plusDays(i);
            if (days.indexOf('0' + d.getDayOfWeek().getValue() - 1) < 0) continue;
            ZonedDateTime at = d.atTime(t).atZone(now.getZone());
            if (at.isAfter(now)) return at;
        }
        return null;
    }

    static ZonedDateTime nextFriday(@NonNull ZonedDateTime now) {
        return nextDaily(now, FRIDAY_AT.toString(), String.valueOf(DayOfWeek.FRIDAY.getValue() - 1));
    }

    static final class Nudge {
        /** When to remind, and the prayer time it is about. */
        final ZonedDateTime at, event;
        final int prayer;

        Nudge(@NonNull ZonedDateTime at, int prayer, @NonNull ZonedDateTime event) {
            this.at = at;
            this.prayer = prayer;
            this.event = event;
        }
    }

    /** {@code chosen}: one bit per prayer, Fajr first. {@code days} start yesterday: a late Isha can pass midnight. */
    @Nullable
    static Nudge nextPrayer(@NonNull ZonedDateTime now, @NonNull List<PrayerTimes.Day> days, int chosen) {
        Nudge best = null;
        for (PrayerTimes.Day d : days) {
            for (int i = 0; i < 5; i++) {
                if ((chosen >> i & 1) == 1) best = sooner(now, best, i, d.at(i), AFTER_PRAYER_MIN);
            }
        }
        return best;
    }

    @Nullable
    static Nudge nextSehri(@NonNull ZonedDateTime now, @NonNull List<PrayerTimes.Day> days, int before,
                           @NonNull Predicate<LocalDate> fasting) {
        Nudge best = null;
        for (PrayerTimes.Day d : days) {
            if (fasting.test(d.date)) best = sooner(now, best, PrayerTimes.FAJR, d.at(PrayerTimes.FAJR), -before);
        }
        return best;
    }

    @Nullable
    static Nudge nextIftar(@NonNull ZonedDateTime now, @NonNull List<PrayerTimes.Day> days,
                           @NonNull Predicate<LocalDate> fasting) {
        Nudge best = null;
        for (PrayerTimes.Day d : days) {
            if (fasting.test(d.date)) best = sooner(now, best, PrayerTimes.MAGHRIB, d.at(PrayerTimes.MAGHRIB), 0);
        }
        return best;
    }

    @Nullable
    private static Nudge sooner(@NonNull ZonedDateTime now, @Nullable Nudge best, int prayer,
                                @NonNull ZonedDateTime event, int minutes) {
        ZonedDateTime at = event.plusMinutes(minutes);
        return at.isAfter(now) && (best == null || at.isBefore(best.at)) ? new Nudge(at, prayer, event) : best;
    }
}
