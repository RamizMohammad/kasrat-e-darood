package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;

/** For someone without an account: a card or a small popup where a feature needs one. */
public final class SignInAsk {

    private SignInAsk() { }

    /** True (and the popup is up) when nobody is signed in. {@code why}: what signing in is good for here. */
    public static boolean needed(@NonNull Context ctx, @StringRes int why) {
        if (!Guest.on(ctx)) return false;
        KasratDialog.with(ctx).icon(R.drawable.ic_d_user).title(R.string.si_title).body(why)
                .primary(R.string.login_sign_in, d -> {
                    d.dismiss();
                    ctx.startActivity(LoginActivity.fromGuest(ctx));
                })
                .secondary(R.string.si_later, null).show();
        return true;
    }

    /** Fills view_sign_in_card. */
    public static void card(@NonNull View card, @StringRes int title, @StringRes int why) {
        ((TextView) card.findViewById(R.id.si_title)).setText(title);
        ((TextView) card.findViewById(R.id.si_text)).setText(why);
        card.findViewById(R.id.si_go).setOnClickListener(v -> {
            Haptics.tick(v.getContext());
            v.getContext().startActivity(LoginActivity.fromGuest(v.getContext()));
        });
        card.setVisibility(View.VISIBLE);
    }
}
