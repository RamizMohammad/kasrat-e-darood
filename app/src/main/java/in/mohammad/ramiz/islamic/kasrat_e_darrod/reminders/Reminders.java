package in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * The three reminders in Settings, scheduled on the phone: your daily time,
 * Friday morning, and a nudge after each prayer.
 *
 * Only the next one of each kind is ever set; when it fires, ReminderReceiver
 * sets the one after. They are ordinary (inexact) alarms, which need no
 * permission: Android may deliver them some minutes late to save battery.
 */
public final class Reminders {
    static final String DAILY = "reminder.daily", FRIDAY = "reminder.friday", PRAYER = "reminder.prayer";
    static final String EXTRA_PRAYER = "prayer";       // 0 Fajr … 4 Isha

    private static final LocalTime FRIDAY_AT = LocalTime.of(10, 30);
    private static final int AFTER_PRAYER_MIN = 15;

    private Reminders() { }

    /** Call after anything they depend on changes: a setting, sign-in or -out, prayer times, a restart. */
    public static void sync(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        AppPrefs prefs = new AppPrefs(app);
        boolean on = new TokenStore(app).userId() != null;
        ZonedDateTime now = ZonedDateTime.now();
        set(app, DAILY, on && prefs.reminderOn() ? nextDaily(now, prefs.reminderTime(), prefs.reminderDays()) : null, 0);
        set(app, FRIDAY, on && prefs.fridayReminder() ? nextFriday(now) : null, 0);

        SharedPreferences p = app.getSharedPreferences("kasrat_prayer", Context.MODE_PRIVATE);
        String times = on && prefs.prayerNudges() ? p.getString("times", null) : null;
        Nudge n = times == null ? null : nextPrayer(now, times.split(","), zone(p.getString("zone", null)));
        set(app, PRAYER, n == null ? null : n.at, n == null ? 0 : n.prayer);
    }

    private static void set(@NonNull Context app, @NonNull String action, ZonedDateTime at, int prayer) {
        AlarmManager am = app.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getBroadcast(app, 0,
                new Intent(app, ReminderReceiver.class).setAction(action).putExtra(EXTRA_PRAYER, prayer),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (at == null) am.cancel(pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), pi);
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
        final ZonedDateTime at;
        final int prayer;

        Nudge(ZonedDateTime at, int prayer) {
            this.at = at;
            this.prayer = prayer;
        }
    }

    /**
     * The times Home last loaded; they move by a minute or two a day, so they
     * still serve when the app hasn't been opened for a while.
     */
    static Nudge nextPrayer(@NonNull ZonedDateTime now, @NonNull String[] times, @NonNull ZoneId zone) {
        ZonedDateTime here = now.withZoneSameInstant(zone);
        Nudge best = null;
        for (int i = 0; i < Math.min(5, times.length); i++) {
            LocalTime t;
            try {
                t = LocalTime.parse(times[i].trim());
            } catch (RuntimeException e) {
                continue;
            }
            // From yesterday, because a late Isha plus 15 minutes can pass midnight.
            for (int day = -1; day <= 1; day++) {
                ZonedDateTime at = here.toLocalDate().plusDays(day).atTime(t).atZone(zone).plusMinutes(AFTER_PRAYER_MIN);
                if (!at.isAfter(here)) continue;
                if (best == null || at.isBefore(best.at)) best = new Nudge(at, i);
                break;
            }
        }
        return best;
    }

    @NonNull
    private static ZoneId zone(String id) {
        try {
            return id == null ? ZoneId.systemDefault() : ZoneId.of(id);
        } catch (RuntimeException e) {
            return ZoneId.systemDefault();
        }
    }
}
