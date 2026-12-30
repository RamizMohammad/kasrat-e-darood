package in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.notifications.NotificationsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/** Receives FCM pushes and shows them, even when the app is in the background. */
public class NoorMessagingService extends FirebaseMessagingService {

    public static final String CHANNEL_ID = "noor_default";
    /** Everything, whatever the switches say: versions up to 3.0.4 follow this one. */
    private static final String OLD_TOPIC = "community";
    private static final String ACTIVITY_TOPIC = "community_activity";
    private static final String SYSTEM_TOPIC = "community_system";
    private static int counter = 1000;

    /** Creates the notification channel (idempotent). Call once at app start. */
    public static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    ctx.getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription(ctx.getString(R.string.notif_channel_desc));
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    /**
     * Follow the community topics that are switched on in Settings (both, until
     * someone turns one off). Safe to call as often as you like.
     */
    public static void syncTopics(Context ctx) {
        AppPrefs prefs = new AppPrefs(ctx);
        // Runs in Application.onCreate: a Firebase problem may cost pushes, never the launch.
        try {
            FirebaseMessaging fm = FirebaseMessaging.getInstance();
            fm.unsubscribeFromTopic(OLD_TOPIC);
            // What others recite is only for members.
            follow(fm, ACTIVITY_TOPIC, prefs.notifyActivity() && new TokenStore(ctx).isLoggedIn());
            follow(fm, SYSTEM_TOPIC, prefs.notifySystem());
        } catch (RuntimeException e) {
            android.util.Log.e("NoorMessaging", "topic sync failed", e);
            Monitor.problem(e);
        }
    }

    private static void follow(FirebaseMessaging fm, String topic, boolean on) {
        if (on) fm.subscribeToTopic(topic);
        else fm.unsubscribeFromTopic(topic);
    }

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        syncTopics(getApplicationContext());
        PushToken.send(getApplicationContext(), token);      // signed in: the server needs the new one
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        super.onMessageReceived(message);

        String title = getString(R.string.app_name);
        String body = "";
        if (message.getNotification() != null) {
            if (message.getNotification().getTitle() != null) {
                title = message.getNotification().getTitle();
            }
            if (message.getNotification().getBody() != null) {
                body = message.getNotification().getBody();
            }
        } else if (!message.getData().isEmpty()) {
            title = message.getData().containsKey("title")
                    ? message.getData().get("title") : title;
            body = message.getData().containsKey("body")
                    ? message.getData().get("body") : body;
        }
        String type = message.getData().get("type");
        show(title, body, type, message.getData().get(
                in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.PendingOpen.idKey(type)));
    }

    private void show(String title, String body, String type, String groupId) {
        ensureChannel(this);
        int id = counter++;                  // also the request code: each keeps its own target

        Intent open = in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.PendingOpen.forPush(this, type, groupId);
        if (open == null) {
            open = new Intent(this, NotificationsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        }
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(this, id, open, flags);

        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT);

        try {
            NotificationManagerCompat.from(this).notify(id, b.build());
        } catch (SecurityException ignored) {
            // POST_NOTIFICATIONS not granted — nothing to show.
        }
    }
}
