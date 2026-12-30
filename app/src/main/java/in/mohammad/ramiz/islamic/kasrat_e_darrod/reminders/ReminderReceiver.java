package in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import java.time.Instant;
import java.util.Locale;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.NextUp;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.PendingOpen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;

/** Shows a reminder when its alarm fires, then sets the next. Alarms are lost on a restart or update: set them again. */
public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "kasrat_reminders", RAMADAN = "kasrat_ramadan";
    private static final long MINUTE = 60_000L;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent == null || intent.getAction() == null ? "" : intent.getAction();
        AppPrefs prefs = new AppPrefs(ctx);
        if (new TokenStore(ctx).userId() != null) {
            Context c = localized(ctx, prefs.lang());
            if (Reminders.DAILY.equals(action) && prefs.reminderOn()) {
                show(ctx, c, 11, PendingOpen.TASBIH, 0, c.getString(R.string.reminder_daily_title), c.getString(R.string.reminder_daily_body));
            } else if (Reminders.FRIDAY.equals(action) && prefs.fridayReminder()) {
                show(ctx, c, 12, PendingOpen.TASBIH, 0, c.getString(R.string.reminder_friday_title), c.getString(R.string.reminder_friday_body));
            } else if (Reminders.PRAYER.equals(action)) {
                int i = Math.max(0, Math.min(4, intent.getIntExtra(Reminders.EXTRA_PRAYER, 0)));
                if (prefs.prayerNudge(i)) {
                    show(ctx, c, 13, PendingOpen.TASBIH, 0,
                            c.getString(R.string.reminder_prayer_title, c.getString(PrayerTimes.NAMES[i])),
                            c.getString(R.string.reminder_prayer_body));
                }
            } else if (Reminders.SEHRI.equals(action) && prefs.sehriAlert()) {
                sehri(ctx, c, intent.getLongExtra(Reminders.EXTRA_EVENT, 0));
            } else if (Reminders.IFTAR.equals(action) && prefs.iftarAlert()) {
                iftar(ctx, c, intent.getLongExtra(Reminders.EXTRA_EVENT, 0));
            }
        }
        Reminders.sync(ctx);
        TodayWidget.refresh(ctx);
    }

    /** Android may bring it late. Once sehri has ended it would only mislead. */
    private static void sehri(@NonNull Context ctx, @NonNull Context c, long ends) {
        long left = ends - System.currentTimeMillis();
        if (left < MINUTE) return;
        show(ctx, c, 14, PendingOpen.RAMADAN, left, c.getString(R.string.p_note_sehri_title, clock(ctx, c, ends)),
                c.getString(R.string.p_note_sehri_body, NextUp.left(c, (int) (left / MINUTE))));
    }

    /** Never before Maghrib, and not long after it either. */
    private static void iftar(@NonNull Context ctx, @NonNull Context c, long begins) {
        long now = System.currentTimeMillis();
        if (now < begins || now > begins + 45 * MINUTE) return;
        show(ctx, c, 15, PendingOpen.RAMADAN, 60 * MINUTE, c.getString(R.string.p_note_iftar_title),
                c.getString(R.string.p_note_iftar_body, clock(ctx, c, begins)));
    }

    @NonNull
    private static String clock(@NonNull Context ctx, @NonNull Context c, long at) {
        return PrayerTimes.clock(c, Instant.ofEpochMilli(at).atZone(PrayerTimes.zone(ctx)));
    }

    /** The app's own language: outside an activity Android 12 would use the phone's. */
    @NonNull
    public static Context localized(@NonNull Context ctx, @NonNull String lang) {
        Configuration cfg = new Configuration(ctx.getResources().getConfiguration());
        cfg.setLocale(Locale.forLanguageTag(lang));
        return ctx.createConfigurationContext(cfg);
    }

    /** {@code open}: the screen a tap leads to. {@code forMs}: it goes away by itself after this (0 = it stays). */
    private static void show(@NonNull Context ctx, @NonNull Context text, int id, @NonNull String open, long forMs,
                             @NonNull String title, @NonNull String body) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return;
        boolean ramadan = PendingOpen.RAMADAN.equals(open);
        String channel = ramadan ? RAMADAN : CHANNEL;
        nm.createNotificationChannel(new NotificationChannel(channel,
                text.getString(ramadan ? R.string.p_note_channel : R.string.reminder_channel),
                ramadan ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_DEFAULT));
        try {
            // One id per kind: a new nudge replaces the last one instead of piling up.
            NotificationManagerCompat.from(ctx).notify(id, new NotificationCompat.Builder(ctx, channel)
                    .setSmallIcon(R.drawable.ic_bell)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setAutoCancel(true)
                    .setPriority(ramadan ? NotificationCompat.PRIORITY_HIGH : NotificationCompat.PRIORITY_DEFAULT)
                    .setTimeoutAfter(forMs)
                    .setContentIntent(PendingOpen.tap(ctx, id, open))
                    .build());
        } catch (SecurityException ignored) {
            // Notifications aren't allowed.
        }
    }
}
