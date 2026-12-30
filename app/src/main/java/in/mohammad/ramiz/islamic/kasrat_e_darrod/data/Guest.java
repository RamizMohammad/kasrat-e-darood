package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;

/**
 * Using the app without signing in. Everything that only needs this phone works: the tasbih,
 * counts by hand, history, prayer times, Qibla, reminders. The counts are kept in the same
 * database as anyone's, under {@link #ID}, and are offered to the account after a sign-in
 * (ui/auth/GuestCounts). Groups, khatms and boards ask to sign in (ui/auth/SignInAsk).
 */
public final class Guest {
    /** Owner of the rows counted without an account. Never sent to the server. */
    public static final String ID = "guest";
    private static final String FILE = "kasrat_guest", ON = "on", LEFT = "left:";

    private Guest() { }

    public static boolean on(@NonNull Context ctx) {
        return file(ctx).getBoolean(ON, false) && !new TokenStore(ctx).isLoggedIn();
    }

    /** Whose counts this phone is keeping now: the account, the guest, or nobody (before the first page). */
    @Nullable
    public static String owner(@NonNull Context ctx) {
        String user = new TokenStore(ctx).userId();
        return user != null ? user : on(ctx) ? ID : null;
    }

    public static void start(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        TokenStore store = new TokenStore(app);
        if (store.isLoggedIn()) return;
        if (store.userId() != null) store.clear();               // a session whose key was lost
        file(app).edit().putBoolean(ON, true).commit();
        OfflineStore.get(app).attach();
        Reminders.sync(app);
        TodayWidget.refresh(app);
        Monitor.event(Monitor.GUEST);
        Monitor.describe();
    }

    /** Someone signed in: signing out later leads to the sign-in page, not back here. */
    public static void stop(@NonNull Context ctx) { file(ctx).edit().putBoolean(ON, false).apply(); }

    /** This account said the earlier counts are not theirs: don't ask it again. */
    public static boolean leftBy(@NonNull Context ctx, @NonNull String userId) {
        return file(ctx).getBoolean(LEFT + userId, false);
    }

    public static void leave(@NonNull Context ctx, @NonNull String userId) {
        file(ctx).edit().putBoolean(LEFT + userId, true).apply();
    }

    @NonNull
    private static SharedPreferences file(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
