package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.ZoneId;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.UserPrefs;

/**
 * The shared khatm that the tasbih is counting for, on this phone and account. It is let go when
 * the khatm's last day has passed, when the server says it is over, or with the ✕ on the tasbih.
 */
public final class ForKhatm {
    private static final String CODE = "khatm_code", TITLE = "khatm_title", RECITATION = "khatm_recitation",
            ENDS = "khatm_ends", MISSED = "khatm_missed:";

    @NonNull public final String code, title, recitationId;

    public ForKhatm(@NonNull String code, @NonNull String title, @NonNull String recitationId) {
        this.code = code;
        this.title = title;
        this.recitationId = recitationId;
    }

    @NonNull
    private static SharedPreferences prefs(@NonNull Context ctx) { return UserPrefs.open(ctx, UserPrefs.CHOSEN); }

    public static void set(@NonNull Context ctx, @NonNull ForKhatm k, @Nullable String endsOn) {
        prefs(ctx).edit().putString(CODE, k.code).putString(TITLE, k.title)
                .putString(RECITATION, k.recitationId).putString(ENDS, endsOn).apply();
    }

    public static void stop(@NonNull Context ctx) {
        prefs(ctx).edit().remove(CODE).remove(TITLE).remove(RECITATION).remove(ENDS).apply();
    }

    /** Only while its own recitation is being counted. */
    @Nullable
    public static ForKhatm now(@NonNull Context ctx, @Nullable String recitationId) {
        SharedPreferences p = prefs(ctx);
        String code = p.getString(CODE, null), rec = p.getString(RECITATION, null);
        if (code == null || rec == null) return null;
        if (over(p.getString(ENDS, null), LocalDate.now(ZoneId.of("Asia/Kolkata")))) {
            stop(ctx);
            return null;
        }
        return rec.equals(recitationId) ? new ForKhatm(code, p.getString(TITLE, ""), rec) : null;
    }

    static boolean over(@Nullable String endsOn, @NonNull LocalDate today) {
        try {
            return endsOn != null && today.isAfter(LocalDate.parse(endsOn));
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ── A count that came too late ──────────────────────────────────────────

    /** The server kept the count but the khatm was over: its page says so, once. (Any thread.) */
    public static void missed(@NonNull Context ctx, @NonNull String code, int count) {
        SharedPreferences p = prefs(ctx);
        p.edit().putLong(MISSED + code, p.getLong(MISSED + code, 0) + count).apply();
        if (code.equals(p.getString(CODE, null))) stop(ctx);
    }

    public static long takeMissed(@NonNull Context ctx, @NonNull String code) {
        SharedPreferences p = prefs(ctx);
        long n = p.getLong(MISSED + code, 0);
        if (n > 0) p.edit().remove(MISSED + code).apply();
        return n;
    }
}
