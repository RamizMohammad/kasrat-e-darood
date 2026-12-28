package in.mohammad.ramiz.islamic.kasrat_e_darrod.security;

import android.app.Activity;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.NonNull;

/**
 * For screens that show passwords, one-time codes or account deletion:
 *  - no screenshots, screen recording or preview in Recents (FLAG_SECURE);
 *  - taps are ignored while another app draws over the window
 *    (tapjacking: a fake overlay tricking someone into confirming).
 */
public final class ScreenGuard {

    private ScreenGuard() { }

    /** Call in onCreate, before or after setContentView. */
    public static void protect(@NonNull Activity a) {
        a.getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        View decor = a.getWindow().getDecorView();
        decor.setFilterTouchesWhenObscured(true);
        // Needs HIDE_OVERLAY_WINDOWS (declared in the manifest). An extra layer only: if a
        // device refuses it, the screen must still open.
        try {
            a.getWindow().setHideOverlayWindows(true);
        } catch (SecurityException e) {
            android.util.Log.e("ScreenGuard", "setHideOverlayWindows refused", e);
        }
    }
}
