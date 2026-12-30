package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.content.DialogInterface;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.function.LongConsumer;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;

/** A small dialog that asks for one number. */
public final class AskNumber {
    private AskNumber() { }

    public static void ask(@NonNull Context ctx, @StringRes int title, long now, long min, long max, @NonNull LongConsumer done) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.dialog_number, null, false);
        TextInputLayout layout = v.findViewById(R.id.number_layout);
        TextInputEditText input = v.findViewById(R.id.number_input);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(String.valueOf(max).length())});
        layout.setPlaceholderText(null);
        if (now > 0) {
            input.setText(String.valueOf(now));
            input.selectAll();
        }
        AlertDialog d = new MaterialAlertDialogBuilder(ctx).setTitle(title).setView(v)
                .setPositiveButton(R.string.d_ok, null).setNegativeButton(R.string.action_cancel, null).create();
        Runnable take = () -> {
            long n;
            try {
                n = Long.parseLong(String.valueOf(input.getText()).trim());
            } catch (NumberFormatException e) {
                n = -1;
            }
            if (n < min || n > max) {
                layout.setError(ctx.getString(R.string.k_err_number, Numbers.format(min), Numbers.format(max)));
                return;
            }
            d.dismiss();
            done.accept(n);
        };
        input.setOnEditorActionListener((t, id, e) -> {
            take.run();
            return true;
        });
        d.setOnShowListener(x -> d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(b -> take.run()));
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
        input.requestFocus();
    }
}
