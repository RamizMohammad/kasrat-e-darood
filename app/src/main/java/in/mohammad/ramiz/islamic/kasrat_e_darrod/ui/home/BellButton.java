package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.provider.Settings;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;

/** The button beside a prayer time that says in words whether its reminder is on. */
final class BellButton {
    private BellButton() { }

    static void bind(@NonNull MaterialButton b, @NonNull String what, boolean on, @NonNull Runnable toggle) {
        Context c = b.getContext();
        ColorStateList words = ColorStateList.valueOf(ContextCompat.getColor(c, on ? R.color.d_on_teal : R.color.d_text2));
        b.setText(on ? R.string.p_on : R.string.p_off);
        b.setTextColor(words);
        b.setIconTint(words);
        b.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, on ? R.color.d_teal : R.color.d_off)));
        b.setContentDescription(c.getString(R.string.p_bell_cd, what, c.getString(on ? R.string.p_on : R.string.p_off)));
        b.setOnClickListener(v -> {
            Haptics.tick(c);
            toggle.run();
        });
    }

    /** A reminder that is on but can't be shown: say so, with the way to fix it. */
    static void warnIfBlocked(@NonNull View anywhere) {
        Context c = anywhere.getContext();
        if (NotificationManagerCompat.from(c).areNotificationsEnabled()) return;
        Snackbar.make(anywhere, R.string.reminder_blocked, Snackbar.LENGTH_LONG)
                .setAction(R.string.reminder_allow, v -> c.startActivity(
                        new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName())))
                .show();
    }
}
