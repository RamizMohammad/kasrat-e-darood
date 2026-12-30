package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.SystemClock;
import android.util.SparseIntArray;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;

import java.util.ArrayList;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.LanguageActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings.SettingsActivity;

/**
 * A new language, theme or text size, chosen inside the app: the screen fades over into itself.
 *
 * Left alone, Android and AppCompat each destroy and rebuild every open screen, in view, with
 * blank frames in between and all the opening animations again. Here the old screen stays up
 * until the new one has drawn; the ones below it start afresh when you go back to them.
 * Changes from outside (the phone's own settings) are BaseActivity.onConfigurationChanged's.
 */
public final class Restart {
    private static final long TAKES_MS = 1500;
    private static final int[] SCROLLS = {R.id.settings_scroll, R.id.me_scroll, R.id.help_scroll};
    private static final SparseIntArray scrolled = new SparseIntArray();
    private static long until;

    private Restart() { }

    /** Being replaced right now: no opening animations, and the old screens ignore the change. */
    public static boolean now() { return SystemClock.elapsedRealtime() < until; }

    /** Makes the {@code change}, then shows the current screen again with it. */
    public static void after(@NonNull Context ctx, @NonNull Runnable change) {
        Activity a = activity(ctx);
        if (a == null || a.isFinishing() || a.isDestroyed()) {
            change.run();
            return;
        }
        until = SystemClock.elapsedRealtime() + TAKES_MS;
        scrolled.clear();
        for (int id : SCROLLS) {
            View v = a.findViewById(id);
            if (v != null) scrolled.put(id, v.getScrollY());
        }
        change.run();

        List<Intent> open = new ArrayList<>();
        Intent same = new Intent(a.getIntent()).setComponent(new ComponentName(a, a.getClass())).setFlags(0);
        if (a instanceof LanguageActivity) {
            open.add(same);
        } else {
            open.add(MainActivity.onLastTab(Router.start(a)));
            if (a instanceof SettingsActivity && ((SettingsActivity) a).isMore()) {
                open.add(new Intent(a, SettingsActivity.class));
            }
            if (!(a instanceof MainActivity)) open.add(same);
        }
        open.get(0).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        a.startActivities(open.toArray(new Intent[0]),
                ActivityOptions.makeCustomAnimation(a, R.anim.look_in, R.anim.look_under).toBundle());
    }

    /** In a new screen: back to where the old one was scrolled to, before the first frame. */
    public static void scrollBack(@NonNull View scroll) {
        int y = now() ? scrolled.get(scroll.getId(), 0) : 0;
        if (y > 0) OneShotPreDrawListener.add(scroll, () -> scroll.scrollTo(0, y));
    }

    @Nullable
    private static Activity activity(@Nullable Context c) {
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }
}
