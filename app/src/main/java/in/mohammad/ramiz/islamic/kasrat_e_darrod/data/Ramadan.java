package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import androidx.annotation.NonNull;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;

/**
 * When Ramadan is, by the phone's Hijri calendar and the person's moon-sighting adjustment.
 * A day here is the day of a fast; its night is the evening before.
 */
public final class Ramadan {
    private static final int MONTH = 9, SOON_DAYS = 10;
    public static final int LAST_TEN = 21;

    private Ramadan() { }

    @NonNull
    private static int[] hijri(@NonNull LocalDate d) {
        return Dates.hijriFields(Date.from(d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()));
    }

    /** Is {@code d} a day of fasting in Ramadan? */
    public static boolean is(@NonNull LocalDate d) { return hijri(d)[1] == MONTH; }

    /** 1–30, inside Ramadan. */
    public static int day(@NonNull LocalDate d) { return hijri(d)[2]; }

    /** First day of the Ramadan that {@code d} is in, or else of the next one. */
    @NonNull
    public static LocalDate start(@NonNull LocalDate d) {
        int[] h = hijri(d);
        return Instant.ofEpochMilli(Dates.hijriMonthSpan(h[1] > MONTH ? h[0] + 1 : h[0], MONTH)[0])
                .atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** 29 or 30 days, for the Ramadan that starts on {@code start}. */
    public static int length(@NonNull LocalDate start) {
        return (int) Dates.hijriMonthSpan(hijri(start)[0], MONTH)[1];
    }

    public static int daysUntil(@NonNull LocalDate d) {
        return is(d) ? 0 : (int) java.time.temporal.ChronoUnit.DAYS.between(d, start(d));
    }

    /** In Ramadan or a few days before it: time to show it on the Prayer tab. */
    public static boolean near(@NonNull LocalDate d) { return daysUntil(d) <= SOON_DAYS; }
}
