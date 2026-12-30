package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth;

import android.app.Activity;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrefsSync;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiErrors;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.DetailsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.Nav;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.IsoTime;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/** Shared bits of the sign-in screens: store the session, show errors. */
final class AuthSession {

    /** Made this recently: a new account (phones' clocks differ a little). */
    private static final long NEW_MS = 60 * 60_000L;

    private AuthSession() { }

    /** {@code how}: "password" or "google". Save the tokens + profile, then continue to wherever this account should be now (ui/base/Router). */
    static void complete(@NonNull Activity activity, @NonNull dto.LoginResponse body, @NonNull String how) {
        TokenStore store = new TokenStore(activity);
        dto.UserDto u = body.user;
        boolean before = Guest.on(activity), fresh = u != null && u.rulesVersion <= 0
                && Math.abs(System.currentTimeMillis() - IsoTime.parse(u.createdAt)) < NEW_MS;
        store.saveSession(body.accessToken, body.refreshToken,
                u != null ? u.id : null, u != null ? u.displayName : null, u != null ? u.email : null);
        Guest.stop(activity);
        Monitor.event(fresh ? Monitor.SIGN_UP : Monitor.LOGIN, Monitor.METHOD, how);
        Monitor.describe();
        store.setPhotoUrl(u != null ? u.photoUrl : null);
        store.setAvatar(u != null ? u.avatar : null);
        DetailsActivity.askAgain();
        store.setDetails(u != null && u.needsDetails, u != null ? u.gender : null);
        in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Rules.take(activity, u);
        // Used without signing in: a new account keeps what was set then, an older one brings its own.
        if (before && !fresh) new AppPrefs(activity).clearServerPrefs();
        if (before && fresh) PrefsSync.adopt(activity);
        else if (u != null && u.preferences != null) {
            new AppPrefs(activity).saveServerPrefs(u.preferences);
            PrefsSync.take(activity, u.preferences);
        }
        in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.NoorMessagingService.syncTopics(activity);
        in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders.sync(activity);
        in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.PushToken.register(activity);
        // Home's data starts loading while the next screen opens.
        in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Prefetch.warm(activity);
        Nav.next(activity);
        activity.finish();
    }

    /** Map a server failure to a friendly message in the user's language. */
    @StringRes
    static int messageFor(@NonNull ApiErrors.Failure f, @StringRes int fallback) {
        if (f.rateLimited()) return R.string.err_too_many;
        if (f.code != null) {
            switch (f.code) {
                case "invalid_credentials": return R.string.err_wrong_password;
                case "email_taken": return R.string.err_email_taken;
                case "email_unverified": return R.string.err_email_unverified;
                case "invalid_code": return R.string.err_code_expired;
                case "incorrect_code": return R.string.err_code_wrong;
                case "too_many_attempts": return R.string.err_code_too_many;
                case "app_not_verified": return R.string.err_not_from_play;
                default: break;
            }
        }
        if (f.status == 401) return R.string.err_wrong_password;
        if (f.status == 409) return R.string.err_email_taken;
        return fallback;
    }

    /** Show (or hide, with null) the brick error plate. */
    static void showError(@NonNull TextView plate, @Nullable CharSequence message) {
        if (message == null) {
            plate.setVisibility(android.view.View.GONE);
        } else {
            plate.setText(message);
            in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion.show(plate);
            plate.announceForAccessibility(message);
        }
    }
}
