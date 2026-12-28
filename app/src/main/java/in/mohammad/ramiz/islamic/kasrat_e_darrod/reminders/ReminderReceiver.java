package in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import java.util.Locale;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.SplashActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/** Shows a reminder when its alarm fires, then sets the next. Alarms are lost on a restart or update: set them again. */
public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "kasrat_reminders";
    private static final int[] PRAYERS = {R.string.prayer_fajr, R.string.prayer_dhuhr, R.string.prayer_asr,
            R.string.prayer_maghrib, R.string.prayer_isha};

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent == null || intent.getAction() == null ? "" : intent.getAction();
        AppPrefs prefs = new AppPrefs(ctx);
        if (new TokenStore(ctx).userId() != null) {
            Context c = localized(ctx, prefs.lang());
            if (Reminders.DAILY.equals(action) && prefs.reminderOn()) {
                show(ctx, c, 11, c.getString(R.string.reminder_daily_title), c.getString(R.string.reminder_daily_body));
            } else if (Reminders.FRIDAY.equals(action) && prefs.fridayReminder()) {
                show(ctx, c, 12, c.getString(R.string.reminder_friday_title), c.getString(R.string.reminder_friday_body));
            } else if (Reminders.PRAYER.equals(action) && prefs.prayerNudges()) {
                int i = Math.max(0, Math.min(4, intent.getIntExtra(Reminders.EXTRA_PRAYER, 0)));
                show(ctx, c, 13, c.getString(R.string.reminder_prayer_title, c.getString(PRAYERS[i])),
                        c.getString(R.string.reminder_prayer_body));
            }
        }
        Reminders.sync(ctx);
    }

    /** The app's own language: outside an activity Android 12 would use the phone's. */
    @NonNull
    private static Context localized(@NonNull Context ctx, @NonNull String lang) {
        Configuration cfg = new Configuration(ctx.getResources().getConfiguration());
        cfg.setLocale(Locale.forLanguageTag(lang));
        return ctx.createConfigurationContext(cfg);
    }

    private static void show(@NonNull Context ctx, @NonNull Context text, int id, @NonNull String title, @NonNull String body) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, text.getString(R.string.reminder_channel),
                NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(ctx, id,
                new Intent(ctx, SplashActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            // One id per kind: a new nudge replaces the last one instead of piling up.
            NotificationManagerCompat.from(ctx).notify(id, new NotificationCompat.Builder(ctx, CHANNEL)
                    .setSmallIcon(R.drawable.ic_bell)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setAutoCancel(true)
                    .setContentIntent(open)
                    .build());
        } catch (SecurityException ignored) {
            // Notifications aren't allowed.
        }
    }
}
