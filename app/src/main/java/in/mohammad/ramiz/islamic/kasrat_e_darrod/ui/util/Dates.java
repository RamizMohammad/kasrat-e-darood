package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util;

import android.content.Context;
import android.icu.text.DateFormat;
import android.icu.util.Calendar;
import android.icu.util.ULocale;

import androidx.annotation.NonNull;

import java.util.Date;
import java.util.Locale;

/**
 * Hijri (Umm al-Qura) and Gregorian dates in the app's language, worked out on the phone.
 *
 * Moon sighting differs by country (India and Pakistan are often a day behind Umm al-Qura),
 * so every Hijri date here follows the user's adjustment of −2…+2 days from the Islamic
 * calendar screen. {@link #init} loads it at app start.
 */
public final class Dates {

    private Dates() { }

    public static final String PREFS = "kasrat_calendar";
    private static final String KEY_OFFSET = "hijri_offset";
    private static final long DAY = 86_400_000L;
    private static volatile int offsetDays;

    public static void init(@NonNull Context c) {
        offsetDays = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_OFFSET, 0);
    }

    public static int hijriOffset() { return offsetDays; }

    public static void setHijriOffset(@NonNull Context c, int days) {
        offsetDays = Math.max(-2, Math.min(2, days));
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_OFFSET, offsetDays).apply();
    }

    /** The instant whose Umm al-Qura date is the user's local Hijri date for {@code date}. */
    @NonNull
    private static Date shift(@NonNull Date date) {
        return offsetDays == 0 ? date : new Date(date.getTime() + offsetDays * DAY);
    }

    @NonNull
    private static ULocale app(@NonNull String calendar) {
        return ULocale.forLocale(Locale.getDefault()).setKeywordValue("calendar", calendar);
    }

    @NonNull
    private static Calendar hijriCal(@NonNull Date date, @NonNull ULocale ul) {
        Calendar cal = Calendar.getInstance(ul.setKeywordValue("calendar", "islamic-umalqura"));
        cal.setTime(date);
        return cal;
    }

    @NonNull
    public static String hijri(@NonNull Date date) {
        Date d = shift(date);
        ULocale ul = app("islamic-umalqura");
        return DateFormat.getInstanceForSkeleton(hijriCal(d, ul), "dMMMMy", ul).format(d);
    }

    @NonNull
    public static String gregorian(@NonNull Date date) {
        return DateFormat.getInstanceForSkeleton("EEEEdMMMM", app("gregorian")).format(date);
    }

    /** Home's date line part: "Friday, 27 Nov" (short month, Stitch home). */
    @NonNull
    public static String gregorianShort(@NonNull Date date) {
        return DateFormat.getInstanceForSkeleton("EEEEdMMM", app("gregorian")).format(date);
    }

    /** "Saturday, 5 December 2026" in the app's language. */
    @NonNull
    public static String gregorianFull(@NonNull Date date) {
        return DateFormat.getInstanceForSkeleton("EEEEdMMMMy", app("gregorian")).format(date);
    }

    /** "5 Dec 2026" in the app's language. */
    @NonNull
    public static String gregorianDayMonthYear(@NonNull Date date) {
        return DateFormat.getInstanceForSkeleton("dMMMy", app("gregorian")).format(date);
    }

    /** "Dec 2026" in the app's language. */
    @NonNull
    public static String gregorianMonthYear(@NonNull Date date) {
        return DateFormat.getInstanceForSkeleton("MMMy", app("gregorian")).format(date);
    }

    /** {year, month 1–12, day} of the local Hijri date. */
    @NonNull
    public static int[] hijriFields(@NonNull Date date) {
        Calendar cal = hijriCal(shift(date), ULocale.US);
        return new int[]{cal.get(Calendar.EXTENDED_YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)};
    }

    /** The Hijri month number (1–12) for today, e.g. 9 = Ramadan. */
    public static int hijriMonth(@NonNull Date date) { return hijriFields(date)[1]; }

    public static int hijriDay(@NonNull Date date) { return hijriFields(date)[2]; }

    /**
     * Local midnight of the Gregorian day that is day 1 of Hijri {@code month} in {@code year}
     * (after the user's adjustment), and how many days that month has.
     */
    @NonNull
    public static long[] hijriMonthSpan(int year, int month) {
        Calendar h = Calendar.getInstance(ULocale.US.setKeywordValue("calendar", "islamic-umalqura"));
        h.clear();
        h.set(Calendar.EXTENDED_YEAR, year);
        h.set(Calendar.MONTH, month - 1);
        h.set(Calendar.DAY_OF_MONTH, 1);
        h.set(Calendar.HOUR_OF_DAY, 12);
        int len = h.getActualMaximum(Calendar.DAY_OF_MONTH);
        long noon = h.getTimeInMillis() - offsetDays * DAY;
        java.util.Calendar g = java.util.Calendar.getInstance();
        g.setTimeInMillis(noon);
        g.set(java.util.Calendar.HOUR_OF_DAY, 0);
        g.set(java.util.Calendar.MINUTE, 0);
        g.set(java.util.Calendar.SECOND, 0);
        g.set(java.util.Calendar.MILLISECOND, 0);
        return new long[]{g.getTimeInMillis(), len};
    }

    /** Hijri day of month in the app's language and digits ("25", "२५", "۲۵"). */
    @NonNull
    public static String hijriDayText(@NonNull Date date) {
        Date d = shift(date);
        ULocale ul = app("islamic-umalqura");
        return DateFormat.getInstanceForSkeleton(hijriCal(d, ul), "d", ul).format(d);
    }

    /** Hijri month name in the app's language ("Jumada II", "जुमादा II", "جمادی الثانی"). */
    @NonNull
    public static String hijriMonthName(@NonNull Date date) {
        Date d = shift(date);
        ULocale ul = app("islamic-umalqura");
        return DateFormat.getInstanceForSkeleton(hijriCal(d, ul), "MMMM", ul).format(d);
    }

    /** Hijri year number in the app's digits ("1448"). */
    @NonNull
    public static String hijriYear(@NonNull Date date) {
        Date d = shift(date);
        ULocale ul = app("islamic-umalqura");
        return DateFormat.getInstanceForSkeleton(hijriCal(d, ul), "y", ul).format(d)
                .replaceAll("[^\\p{Nd}]", "");
    }

    /** A number in the app's digits ("12", "१२", "۱۲"). */
    @NonNull
    public static String digits(long n) {
        return android.icu.text.NumberFormat.getIntegerInstance(ULocale.forLocale(Locale.getDefault())).format(n)
                .replaceAll("[^\\p{Nd}]", "");
    }
}
