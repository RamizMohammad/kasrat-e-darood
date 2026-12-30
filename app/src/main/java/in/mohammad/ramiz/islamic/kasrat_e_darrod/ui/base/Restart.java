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
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings.SettingsActivity;

/**
 * A new language, theme or text size, chosen inside the app: the screen fades over into itself.
 *
 * Left alone, Android and AppCompat each destroy and rebuild every open screen, in view, with
 * blank frames in between and all the opening animations again. Here the new screens open on
 * top of the old ones, as any screen does, and the old ones are closed once they are covered.
 * (Clearing the task instead looks simpler, but then Android puts a blank start window in between.)
 * Changes from outside (the phone's own settings) are BaseActivity.onConfigurationChanged's.
 */
public final class Restart {
    private static final long TAKES_MS = 1500, COVERED_MS = 600;       // look_in takes 320
    private static final int[] SCROLLS = {R.id.settings_scroll, R.id.me_scroll, R.id.help_scroll};
    private static final SparseIntArray scrolled = new SparseIntArray();
    private static long until;
    /** Every open screen, and the ones that are being replaced. */
    private static final List<Activity> live = new ArrayList<>(), old = new ArrayList<>();
    private static int turn;

    private Restart() { }

    /** Being replaced right now: no opening animations, and the old screens ignore the change. */
    public static boolean now() { return SystemClock.elapsedRealtime() < until; }

    static boolean leaving(@NonNull Activity a) { return old.contains(a); }

    // From ui/util/ScreenMotion, which hears about every screen.
    public static void created(@NonNull Activity a) { live.add(a); }

    public static void destroyed(@NonNull Activity a) {
        live.remove(a);
        old.remove(a);
    }

    public static void resumed(@NonNull Activity a) {
        if (old.isEmpty() || old.contains(a)) return;
        int mine = turn;
        a.getWindow().getDecorView().postDelayed(() -> {
            if (mine != turn) return;                               // changed again meanwhile: a newer one does it
            for (Activity x : new ArrayList<>(old)) x.finish();     // behind the new screen: nothing is seen
            old.clear();
        }, COVERED_MS);
    }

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
        open.add(MainActivity.onLastTab(Router.start(a)).setFlags(0));
        if (a instanceof SettingsActivity && ((SettingsActivity) a).isMore()) {
            open.add(new Intent(a, SettingsActivity.class));
        }
        if (!(a instanceof MainActivity)) open.add(same);
        turn++;
        old.clear();
        old.addAll(live);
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
