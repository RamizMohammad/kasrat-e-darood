package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.ZonedDateTime;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * What to wait for now, in one place for Home, the Prayer tab and the widget: the next prayer,
 * and in Ramadan iftar through the whole fast and the end of sehri from Isha on.
 */
public final class NextUp {
    public enum Kind { PRAYER, SEHRI, IFTAR }

    @NonNull public final Kind kind;
    public final int prayer;
    @NonNull public final ZonedDateTime at;
    @NonNull private final ZonedDateTime now;

    private NextUp(@NonNull Kind kind, int prayer, @NonNull ZonedDateTime at, @NonNull ZonedDateTime now) {
        this.kind = kind;
        this.prayer = prayer;
        this.at = at;
        this.now = now;
    }

    /** Null while no times are known. */
    @Nullable
    public static NextUp get(@NonNull Context ctx) {
        ZonedDateTime now = PrayerTimes.now(ctx);
        PrayerTimes.Next n = PrayerTimes.next(now, PrayerTimes.around(ctx));
        if (n == null) return null;
        LocalDate day = n.at.toLocalDate();
        if (n.prayer == PrayerTimes.FAJR) {
            return new NextUp(Ramadan.is(day) ? Kind.SEHRI : Kind.PRAYER, n.prayer, n.at, now);
        }
        if (n.prayer <= PrayerTimes.MAGHRIB && Ramadan.is(day)) {
            PrayerTimes.Day d = PrayerTimes.day(ctx, day);
            if (d != null) return new NextUp(Kind.IFTAR, PrayerTimes.MAGHRIB, d.at(PrayerTimes.MAGHRIB), now);
        }
        return new NextUp(Kind.PRAYER, n.prayer, n.at, now);
    }

    /** "52 min", "1 h 24 min" */
    @NonNull
    public String left(@NonNull Context ctx) { return left(ctx, PrayerTimes.minutes(now, at)); }

    @NonNull
    public static String left(@NonNull Context ctx, int minutes) {
        int m = Math.max(1, minutes);                  // never "0 min" in the last minute
        return m >= 60 ? ctx.getString(R.string.p_left_hm, m / 60, m % 60) : ctx.getString(R.string.p_left_m, m);
    }

    /** "Next prayer in 52 min", "Iftar in 1 h 24 min" */
    @NonNull
    public String label(@NonNull Context ctx) {
        int text = kind == Kind.IFTAR ? R.string.p_iftar_in : kind == Kind.SEHRI ? R.string.p_sehri_in
                : R.string.p_next_in;
        return ctx.getString(text, left(ctx));
    }

    /** "Asr 3:06 PM" */
    @NonNull
    public String title(@NonNull Context ctx) {
        return ctx.getString(R.string.nz_next_title, ctx.getString(PrayerTimes.NAMES[prayer]), PrayerTimes.clock(ctx, at));
    }

    /** One word for the widget: "Asr", "Iftar", "Sehri ends". */
    @NonNull
    public String word(@NonNull Context ctx) {
        return ctx.getString(kind == Kind.IFTAR ? R.string.p_iftar : kind == Kind.SEHRI ? R.string.p_sehri_ends
                : PrayerTimes.NAMES[prayer]);
    }
}
