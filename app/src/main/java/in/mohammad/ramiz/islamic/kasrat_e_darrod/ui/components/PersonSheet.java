package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.HiddenPeople;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.ReportActivity;

/** Tap someone on a board: don't show me this person, or report them. */
public final class PersonSheet {

    private PersonSheet() { }

    /** {@code changed} runs when the person was hidden, to draw the line again without the name. */
    public static void attach(@NonNull View v, @Nullable dto.BoardUser u, boolean me, @NonNull Runnable changed) {
        Context ctx = v.getContext();
        if (me || u == null || u.id == null || u.hidden || u.displayName == null || HiddenPeople.has(ctx, u.id)) {
            v.setOnClickListener(null);
            v.setClickable(false);
            return;
        }
        v.setOnClickListener(x -> show(ctx, u.id, u.displayName, changed));
        ViewCompat.replaceAccessibilityAction(v, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                ctx.getString(R.string.g_more), null);
    }

    public static void show(@NonNull Context ctx, @NonNull String id, @NonNull String name, @NonNull Runnable changed) {
        ChoiceSheet.with(ctx).title(name)
                .option(R.drawable.ic_d_eye_off, ctx.getString(R.string.pe_hide), ctx.getString(R.string.pe_hide_sub),
                        false, () -> hide(ctx, id, changed))
                .danger(R.drawable.ic_d_flag, ctx.getString(R.string.pe_report), ctx.getString(R.string.pe_report_sub),
                        () -> ctx.startActivity(ReportActivity.intent(ctx, "user", id, name)))
                .show();
    }

    public static void hide(@NonNull Context ctx, @NonNull String id, @NonNull Runnable changed) {
        Context app = ctx.getApplicationContext();
        HiddenPeople.hide(app, id, ok -> {
            Toast.makeText(app, ok ? R.string.pe_hidden : R.string.pe_failed, Toast.LENGTH_LONG).show();
            if (!ok) changed.run();
        });
        changed.run();
    }
}
