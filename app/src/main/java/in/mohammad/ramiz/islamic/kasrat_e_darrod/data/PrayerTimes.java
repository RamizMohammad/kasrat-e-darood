package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.aladhan.AlAdhanClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.aladhan.AlAdhanDto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.LocationHelper;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;
import retrofit2.Response;

/**
 * Prayer times for one place: where the phone is, or a city the person chose.
 *
 * This month and the next are kept on the phone ("kasrat_prayer"), so Home, the Prayer tab,
 * Ramadan, the reminders and the widget all work without internet. Everything is in the
 * place's own time zone. Without saved times for a day, those of a few days earlier serve:
 * they move by a minute or two a day.
 */
public final class PrayerTimes {
    private static final String PREFS = "kasrat_prayer";
    private static final int KEEP_DAYS = 10;
    private static final double MOVED_KM = 10;
    public static final int FAJR = 0, MAGHRIB = 3, ISHA = 4;
    /** Fajr … Isha. */
    public static final int[] NAMES = {R.string.prayer_fajr, R.string.prayer_dhuhr, R.string.prayer_asr,
            R.string.prayer_maghrib, R.string.prayer_isha};

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> new Thread(r, "kasrat-prayer"));

    /** {@code ok}: today's times are here (new, or saved earlier). */
    public interface Loaded { @MainThread void done(boolean ok); }

    public static final class Place {
        /** Null when no city is near: say "Your location". */
        @Nullable public final String name;
        public final double lat, lon;
        /** Chosen by hand, so it doesn't follow the phone. */
        public final boolean chosen;

        Place(@Nullable String name, double lat, double lon, boolean chosen) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
            this.chosen = chosen;
        }
    }

    /** One day's times. */
    public static final class Day {
        @NonNull public final LocalDate date;
        @NonNull private final ZoneId zone;
        @NonNull private final LocalTime[] times;
        @Nullable private final LocalTime sunrise;

        private Day(@NonNull LocalDate date, @NonNull ZoneId zone, @NonNull LocalTime[] times,
                    @Nullable LocalTime sunrise) {
            this.date = date;
            this.zone = zone;
            this.times = times;
            this.sunrise = sunrise;
        }

        /** "Fajr sunrise Dhuhr Asr Maghrib Isha", 24-hour, "-" for no sunrise. Null when it can't be read. */
        @Nullable
        public static Day parse(@NonNull LocalDate date, @NonNull ZoneId zone, @NonNull String line) {
            String[] f = line.trim().split(" ");
            if (f.length != 6) return null;
            try {
                LocalTime[] t = {LocalTime.parse(f[0]), LocalTime.parse(f[2]), LocalTime.parse(f[3]),
                        LocalTime.parse(f[4]), LocalTime.parse(f[5])};
                return new Day(date, zone, t, "-".equals(f[1]) ? null : LocalTime.parse(f[1]));
            } catch (RuntimeException e) {
                return null;
            }
        }

        @NonNull
        public ZonedDateTime at(int prayer) {
            // In a northern summer Isha can come after midnight.
            boolean late = prayer == ISHA && times[ISHA].isBefore(times[MAGHRIB]);
            return date.plusDays(late ? 1 : 0).atTime(times[prayer]).atZone(zone);
        }

        @Nullable
        public ZonedDateTime sunrise() { return sunrise == null ? null : date.atTime(sunrise).atZone(zone); }
    }

    /** The next prayer. */
    public static final class Next {
        public final int prayer;
        @NonNull public final ZonedDateTime at;

        Next(int prayer, @NonNull ZonedDateTime at) {
            this.prayer = prayer;
            this.at = at;
        }
    }

    private PrayerTimes() { }

    private static void main(@NonNull Runnable r) { new Handler(Looper.getMainLooper()).post(r); }

    @NonNull
    private static SharedPreferences prefs(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ── The place ───────────────────────────────────────────────────────────

    @Nullable
    public static Place place(@NonNull Context ctx) {
        SharedPreferences p = prefs(ctx);
        try {
            String lat = p.getString("place_lat", null), lon = p.getString("place_lon", null);
            return lat == null || lon == null ? null : new Place(p.getString("place_name", null),
                    Double.parseDouble(lat), Double.parseDouble(lon), p.getBoolean("place_chosen", false));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** "Choose my city myself". */
    public static void choose(@NonNull Context ctx, @NonNull String name, @NonNull Cities.City c) {
        savePlace(ctx, name, c.lat, c.lon, true);
    }

    /** "Use my location", once there is a fix. Calls back when the city's name is known. */
    public static void follow(@NonNull Context ctx, @NonNull double[] latLon, @NonNull Runnable then) {
        Context app = ctx.getApplicationContext();
        IO.execute(() -> {
            nameAndSave(app, latLon);
            main(then);
        });
    }

    @WorkerThread
    private static void nameAndSave(@NonNull Context app, @NonNull double[] latLon) {
        Cities.City c = Cities.near(app, latLon[0], latLon[1]);
        savePlace(app, c == null ? null : c.name, latLon[0], latLon[1], false);
    }

    private static void savePlace(@NonNull Context ctx, @Nullable String name, double lat, double lon, boolean chosen) {
        // Two decimals (about a kilometre) are plenty for prayer times, and say less about where you live.
        prefs(ctx).edit().putString("place_name", name)
                .putString("place_lat", String.format(Locale.US, "%.2f", lat))
                .putString("place_lon", String.format(Locale.US, "%.2f", lon))
                .putBoolean("place_chosen", chosen).apply();
    }

    @NonNull
    public static ZoneId zone(@NonNull Context ctx) {
        String id = prefs(ctx).getString("zone", null);
        try {
            return id == null ? ZoneId.systemDefault() : ZoneId.of(id);
        } catch (RuntimeException e) {
            return ZoneId.systemDefault();
        }
    }

    /** The time there. */
    @NonNull
    public static ZonedDateTime now(@NonNull Context ctx) { return ZonedDateTime.now(zone(ctx)); }

    // ── Reading ─────────────────────────────────────────────────────────────

    /** Times belong to a place, a method and a way to work out Asr; other ones would be wrong. */
    @Nullable
    private static String key(@NonNull Context ctx) {
        Place p = place(ctx);
        AppPrefs app = new AppPrefs(ctx);
        return p == null ? null : app.prayerMethod() + "|" + app.prayerSchool() + "|" + p.lat + "|" + p.lon;
    }

    @Nullable
    public static Day day(@NonNull Context ctx, @NonNull LocalDate date) {
        SharedPreferences p = prefs(ctx);
        ZoneId zone = zone(ctx);
        String kept = p.getString("for", null);
        if (kept == null) return beforeUpdate(ctx, date, zone);
        if (!kept.equals(key(ctx))) return null;
        for (int back = 0; back <= KEEP_DAYS; back++) {
            LocalDate d = date.minusDays(back);
            String month = p.getString("m." + YearMonth.from(d), null);
            if (month == null) continue;
            String start = d.getDayOfMonth() + " ";
            for (String line : month.split("\n")) {
                if (!line.startsWith(start)) continue;
                Day day = Day.parse(date, zone, line.substring(start.length()));
                if (day != null) return day;
            }
        }
        return null;
    }

    /** Up to 3.1.1 one day was kept ("day" and "times"). It serves until the months are here. */
    @Nullable
    private static Day beforeUpdate(@NonNull Context ctx, @NonNull LocalDate date, @NonNull ZoneId zone) {
        SharedPreferences p = prefs(ctx);
        AppPrefs app = new AppPrefs(ctx);
        String day = p.getString("day", null), times = p.getString("times", null);
        if (day == null || times == null || !day.endsWith("|" + app.prayerMethod() + "|" + app.prayerSchool())) return null;
        String[] t = times.split(",");
        try {
            LocalDate from = LocalDate.parse(day.substring(0, 10));
            if (t.length != 5 || from.isBefore(date.minusDays(KEEP_DAYS))) return null;
        } catch (RuntimeException e) {
            return null;
        }
        return Day.parse(date, zone, t[0] + " - " + t[1] + " " + t[2] + " " + t[3] + " " + t[4]);
    }

    /** Yesterday, today and the next two days, as far as they are known. */
    @NonNull
    public static List<Day> around(@NonNull Context ctx) {
        LocalDate today = now(ctx).toLocalDate();
        List<Day> out = new ArrayList<>();
        for (int d = -1; d <= 2; d++) {
            Day day = day(ctx, today.plusDays(d));
            if (day != null) out.add(day);
        }
        return out;
    }

    @Nullable
    public static Next next(@NonNull Context ctx) { return next(now(ctx), around(ctx)); }

    /** Pure, for the tests. */
    @Nullable
    static Next next(@NonNull ZonedDateTime now, @NonNull List<Day> days) {
        Next best = null;
        for (Day d : days) {
            for (int i = 0; i < 5; i++) {
                ZonedDateTime at = d.at(i);
                if (at.isAfter(now) && (best == null || at.isBefore(best.at))) best = new Next(i, at);
            }
        }
        return best;
    }

    /** Whole minutes as a clock shows them: 2:14 to 3:06 is 52. */
    public static int minutes(@NonNull ZonedDateTime from, @NonNull ZonedDateTime to) {
        return (int) ChronoUnit.MINUTES.between(from.truncatedTo(ChronoUnit.MINUTES), to);
    }

    /** "3:06 PM" or "15:06", as the phone is set, in the place's zone. */
    @NonNull
    public static String clock(@NonNull Context ctx, @NonNull ZonedDateTime at) {
        java.text.DateFormat f = DateFormat.getTimeFormat(ctx);
        f.setTimeZone(TimeZone.getTimeZone(at.getZone()));
        return f.format(Date.from(at.toInstant()));
    }

    // ── Loading ─────────────────────────────────────────────────────────────

    /** This month and the next: at least four weeks ahead on any day. */
    @NonNull
    private static List<YearMonth> missing(@NonNull Context ctx) {
        SharedPreferences p = prefs(ctx);
        YearMonth now = YearMonth.from(now(ctx));
        boolean ours = p.getString("for", "").equals(key(ctx));
        List<YearMonth> out = new ArrayList<>();
        for (YearMonth m : new YearMonth[]{now, now.plusMonths(1)}) {
            if (!ours || !p.contains("m." + m)) out.add(m);
        }
        return out;
    }

    /** The place is known but not all its times are here. */
    public static boolean incomplete(@NonNull Context ctx) {
        return place(ctx) != null && !missing(ctx).isEmpty();
    }

    /** Follows the phone if it moved to another city, then loads what is missing. Calls back once. */
    @MainThread
    public static void refresh(@NonNull Context ctx, @NonNull Loaded cb) {
        Context app = ctx.getApplicationContext();
        Place p = place(app);
        if ((p != null && p.chosen) || !LocationHelper.hasPermission(app)) {
            load(app, null, cb);
            return;
        }
        LocationHelper.current(app, latLon -> load(app, latLon, cb));
    }

    private static void load(@NonNull Context app, @Nullable double[] latLon, @NonNull Loaded cb) {
        IO.execute(() -> {
            Place p = place(app);                      // a city may have been chosen meanwhile
            if (latLon != null && (p == null
                    || (!p.chosen && Cities.km(p.lat, p.lon, latLon[0], latLon[1]) > MOVED_KM))) {
                nameAndSave(app, latLon);
            }
            loadNow(app);
            boolean ok = day(app, now(app).toLocalDate()) != null;
            main(() -> cb.done(ok));
        });
    }

    /** About 1 km: enough for prayer times, and nobody learns the house (the privacy page says so). */
    private static double near(double degrees) { return Math.round(degrees * 100) / 100.0; }

    /** Asks AlAdhan for the missing months. False when one didn't come. */
    @WorkerThread
    static synchronized boolean loadNow(@NonNull Context app) {
        Place p = place(app);
        String key = key(app);
        if (p == null || key == null) return true;     // nothing to load for
        AppPrefs prefs = new AppPrefs(app);
        boolean all = true, changed = false;
        for (YearMonth m : missing(app)) {
            try {
                Response<AlAdhanDto.MonthResponse> r = AlAdhanClient.get().month(m.getYear(), m.getMonthValue(),
                        near(p.lat), near(p.lon), prefs.prayerMethod(), prefs.prayerSchool()).execute();
                boolean saved = r.isSuccessful() && r.body() != null && save(app, key, m, r.body().data);
                changed |= saved;
                all &= saved;
            } catch (IOException | RuntimeException e) {   // no internet, or not the answer we know
                all = false;
            }
        }
        if (changed || !all) {                         // not all: the reminders ask again when there is internet
            main(() -> {
                Reminders.sync(app);
                TodayWidget.refresh(app);
            });
        }
        return all;
    }

    private static boolean save(@NonNull Context app, @NonNull String key, @NonNull YearMonth m,
                                @Nullable List<AlAdhanDto.Data> days) {
        if (days == null || days.size() != m.lengthOfMonth()) return false;
        StringBuilder text = new StringBuilder();
        String zone = null;
        int n = 0;
        for (AlAdhanDto.Data d : days) {                   // in order, the 1st first
            n++;
            if (d == null || d.timings == null || !isDay(d, n)) return false;
            AlAdhanDto.Timings t = d.timings;
            String line = clean(t.fajr) + " " + clean(t.sunrise) + " " + clean(t.dhuhr) + " " + clean(t.asr)
                    + " " + clean(t.maghrib) + " " + clean(t.isha);
            if (Day.parse(m.atDay(n), ZoneId.of("UTC"), line) == null) return false;
            text.append(n).append(' ').append(line).append('\n');
            if (d.meta != null && d.meta.timezone != null) zone = d.meta.timezone;
        }
        if (!key.equals(key(app))) return false;           // the city or method was changed while we asked
        SharedPreferences p = prefs(app);
        boolean other = !key.equals(p.getString("for", null));
        SharedPreferences.Editor e = p.edit();
        String oldest = "m." + YearMonth.from(LocalDate.now()).minusMonths(1);
        for (String k : p.getAll().keySet()) {
            if (k.startsWith("m.") && (other || k.compareTo(oldest) < 0)) e.remove(k);
        }
        e.putString("for", key).putString("zone", zone).putString("m." + m, text.toString())
                .remove("day").remove("times").apply();
        return true;
    }

    /** The answer says which day it is for; another day's times must never slip in. */
    private static boolean isDay(@NonNull AlAdhanDto.Data d, int n) {
        String day = d.date == null || d.date.gregorian == null ? null : d.date.gregorian.day;
        try {
            return day == null || Integer.parseInt(day) == n;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** "06:03 (IST)" → "06:03". */
    @NonNull
    private static String clean(@Nullable String time) {
        if (time == null) return "-";
        int space = time.indexOf(' ');
        return space > 0 ? time.substring(0, space) : time;
    }
}
