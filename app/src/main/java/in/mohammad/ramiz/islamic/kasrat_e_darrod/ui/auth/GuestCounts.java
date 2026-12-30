package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth;

import android.app.Activity;
import android.widget.Toast;

import androidx.annotation.NonNull;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;

/**
 * After a sign-in: what was counted before it. Asked, not assumed, because a phone is often
 * shared at home and the counts may be someone else's. Said no: they stay on the phone.
 */
public final class GuestCounts {

    private GuestCounts() { }

    public static void offer(@NonNull Activity a) {
        TokenStore store = new TokenStore(a);
        String user = store.userId();
        if (user == null || !store.isLoggedIn() || Guest.leftBy(a, user)) return;
        OfflineStore counts = OfflineStore.get(a);
        counts.earlier(e -> {
            if (!e.anything || a.isFinishing() || a.isDestroyed()) return;
            if (e.total == 0) {                                      // only a tasbih half way: nothing is published
                counts.give(user, () -> { });
                return;
            }
            KasratDialog.with(a).icon(R.drawable.ic_d_tasbih).title(R.string.gc_title)
                    .body(a.getString(R.string.gc_body, Numbers.format(e.total)))
                    .cancelable(false)
                    .primary(R.string.gc_add, d -> {
                        d.dismiss();
                        counts.give(user, () -> Toast.makeText(a.getApplicationContext(),
                                a.getString(R.string.gc_added, Numbers.format(e.total)), Toast.LENGTH_LONG).show());
                    })
                    .secondary(R.string.gc_leave, () -> Guest.leave(a, user)).show();
        });
    }
}
