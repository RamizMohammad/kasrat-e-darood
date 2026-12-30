package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util;

import android.view.View;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;

import java.util.function.BooleanSupplier;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;

/** Back on a page that is being filled in: ask first, if something would be lost. */
public final class LeaveGuard {

    private LeaveGuard() { }

    /** {@code changed}: something was typed or chosen that isn't saved. */
    public static void on(@NonNull ComponentActivity a, @NonNull View backButton, @NonNull BooleanSupplier changed) {
        a.getOnBackPressedDispatcher().addCallback(a, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!changed.getAsBoolean()) {
                    a.finish();
                    return;
                }
                KasratDialog.with(a).title(R.string.lv_title).body(R.string.lv_body)
                        .primary(R.string.lv_stay, KasratDialog::dismiss)
                        .secondary(R.string.lv_leave, a::finish).show();
            }
        });
        backButton.setOnClickListener(v -> a.getOnBackPressedDispatcher().onBackPressed());
    }
}
