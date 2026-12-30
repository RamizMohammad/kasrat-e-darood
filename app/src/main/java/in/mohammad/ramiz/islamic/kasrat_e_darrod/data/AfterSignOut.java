package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.PushToken;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;

/** What stops when an account leaves this phone: its pushes and its reminders. Call after TokenStore.clear(). */
public final class AfterSignOut {

    private AfterSignOut() { }

    /** {@code accessToken}: the one just cleared, or null when it no longer works. */
    public static void run(@NonNull Context ctx, @Nullable String accessToken) {
        new AppPrefs(ctx).clearServerPrefs();
        PushToken.forget(ctx, accessToken);
        Reminders.sync(ctx);
        TodayWidget.refresh(ctx);
    }
}
