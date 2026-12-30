package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.RecitationStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiErrors;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import retrofit2.Response;

/** Small shared bits of the khatm screens. */
public final class Khatms {
    static final String MINE = "khatms:mine";

    private Khatms() { }

    /** Where one khatm is kept for showing it without internet. */
    @NonNull
    static String key(@NonNull String code) { return "khatm:" + code; }

    /** A khatm in a list: title, how far, how long, beads. */
    static void row(@NonNull LinearLayout into, @NonNull dto.Khatm k) {
        Context ctx = into.getContext();
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_khatm_row, into, false);
        ((TextView) v.findViewById(R.id.kr_title)).setText(k.title);
        String meta = ctx.getString(R.string.g_of, Numbers.format(k.total), Numbers.format(k.target)) + " · " + left(ctx, k);
        ((TextView) v.findViewById(R.id.kr_meta)).setText(meta);
        ((BeadRowView) v.findViewById(R.id.kr_beads)).setProgress(k.total, k.target);
        v.setContentDescription(k.title + ". " + meta);
        v.setOnClickListener(x -> ctx.startActivity(KhatmActivity.intent(ctx, k.code)));
        into.addView(v);
    }

    @NonNull
    private static String left(@NonNull Context ctx, @NonNull dto.Khatm k) {
        if (!k.isOpen()) return ctx.getString(R.string.k_over_short);
        int days = (int) daysLeft(k.endsOn);
        return days <= 0 ? ctx.getString(R.string.k_today_short)
                : ctx.getResources().getQuantityString(R.plurals.k_days_left, days, days);
    }

    /** Khatm days are Indian days, like every day in the app. */
    @NonNull
    static LocalDate today() { return LocalDate.now(ZoneId.of("Asia/Kolkata")); }

    static long daysLeft(@Nullable String endsOn) {
        LocalDate d = day(endsOn);
        return d == null ? 0 : d.toEpochDay() - today().toEpochDay();
    }

    @Nullable
    static LocalDate day(@Nullable String iso) {
        try {
            return iso == null ? null : LocalDate.parse(iso);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** "Wednesday, 6 January" */
    @NonNull
    static String dayText(@NonNull Context ctx, @Nullable LocalDate d) {
        if (d == null) return "";
        Locale l = ctx.getResources().getConfiguration().getLocales().get(0);
        return d.format(DateTimeFormatter.ofPattern(d.getYear() == today().getYear() ? "EEEE, d MMMM" : "EEEE, d MMMM yyyy", l));
    }

    @NonNull
    static String recitation(@NonNull Context ctx, @NonNull dto.Khatm k) {
        dto.RecitationDto r = RecitationStore.get(ctx).byId(k.recitationId);
        String lang = new AppPrefs(ctx).lang();
        if (r != null) return RecitationStore.title(r, lang);
        return "ur".equals(lang) && k.urduName != null && !k.urduName.isEmpty() ? k.urduName
                : k.recitationName == null ? "" : k.recitationName;
    }

    static void share(@NonNull Context ctx, @NonNull dto.Khatm k) {
        String text = ctx.getString(k.guests ? R.string.k_share_text : R.string.k_share_text_app, k.title,
                Numbers.format(k.target), recitation(ctx, k), dayText(ctx, day(k.endsOn)), k.link);
        ctx.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text), ctx.getString(R.string.k_send)));
    }

    /** A readable message for a failed khatm call. */
    @NonNull
    static String error(@NonNull Context ctx, @NonNull Response<?> r) {
        ApiErrors.Failure f = ApiErrors.of(r);
        if (f.status == 404 || f.status == 410) return ctx.getString(R.string.k_missing);
        if ("too_many_khatms".equals(f.code)) return ctx.getString(R.string.k_err_many);
        if ("validation_error".equals(f.code)) return ctx.getString(R.string.k_err_name);
        if (f.status == 429) return ctx.getString(R.string.groups_err_rate);
        return ctx.getString(R.string.g_find_error);
    }
}
