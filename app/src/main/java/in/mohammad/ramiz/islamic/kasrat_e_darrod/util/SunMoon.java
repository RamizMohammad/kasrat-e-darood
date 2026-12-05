package in.mohammad.ramiz.islamic.kasrat_e_darrod.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/**
 * Sun and moon positions, rise/set times and the moon's phase, worked out on
 * the phone (no network). A Java port of SunCalc by Vladimir Agafonkin
 * (BSD-2-Clause, https://github.com/mourner/suncalc), itself based on
 * http://aa.quae.nl/en/reken/hemelpositie.html formulas. Accurate to about a
 * minute, which is what the Home sky arc needs.
 *
 * Also the Qibla: the great-circle bearing from any point to the Kaaba.
 */
public final class SunMoon {

    private SunMoon() { }

    private static final double PI = Math.PI, RAD = PI / 180;
    private static final double DAY_MS = 86_400_000d, J1970 = 2440588, J2000 = 2451545;
    private static final double E = RAD * 23.4397;                 // obliquity of the Earth

    // ── Time ────────────────────────────────────────────────────────────────

    private static double toJulian(long ms) { return ms / DAY_MS - 0.5 + J1970; }
    private static long fromJulian(double j) { return Math.round((j + 0.5 - J1970) * DAY_MS); }
    private static double toDays(long ms) { return toJulian(ms) - J2000; }

    // ── Coordinates ─────────────────────────────────────────────────────────

    private static double rightAscension(double l, double b) {
        return Math.atan2(Math.sin(l) * Math.cos(E) - Math.tan(b) * Math.sin(E), Math.cos(l));
    }

    private static double declination(double l, double b) {
        return Math.asin(Math.sin(b) * Math.cos(E) + Math.cos(b) * Math.sin(E) * Math.sin(l));
    }

    private static double azimuth(double h, double phi, double dec) {
        return Math.atan2(Math.sin(h), Math.cos(h) * Math.sin(phi) - Math.tan(dec) * Math.cos(phi));
    }

    private static double altitude(double h, double phi, double dec) {
        return Math.asin(Math.sin(phi) * Math.sin(dec) + Math.cos(phi) * Math.cos(dec) * Math.cos(h));
    }

    private static double siderealTime(double d, double lw) { return RAD * (280.16 + 360.9856235 * d) - lw; }

    private static double astroRefraction(double h) {
        if (h < 0) h = 0;
        return 0.0002967 / Math.tan(h + 0.00312536 / (h + 0.08901179));
    }

    // ── Sun ─────────────────────────────────────────────────────────────────

    private static double solarMeanAnomaly(double d) { return RAD * (357.5291 + 0.98560028 * d); }

    private static double eclipticLongitude(double m) {
        double c = RAD * (1.9148 * Math.sin(m) + 0.02 * Math.sin(2 * m) + 0.0003 * Math.sin(3 * m));
        return m + c + RAD * 102.9372 + PI;
    }

    private static final double J0 = 0.0009;

    private static double julianCycle(double d, double lw) { return Math.round(d - J0 - lw / (2 * PI)); }
    private static double approxTransit(double ht, double lw, double n) { return J0 + (ht + lw) / (2 * PI) + n; }
    private static double solarTransitJ(double ds, double m, double l) {
        return J2000 + ds + 0.0053 * Math.sin(m) - 0.0069 * Math.sin(2 * l);
    }

    /** Sunrise and sunset (epoch ms) on the day containing {@code ms}; null when the sun doesn't rise or set. */
    @Nullable
    public static long[] sunTimes(long ms, double lat, double lng) {
        double lw = RAD * -lng, phi = RAD * lat, d = toDays(ms);
        double n = julianCycle(d, lw), ds = approxTransit(0, lw, n);
        double m = solarMeanAnomaly(ds), l = eclipticLongitude(m), dec = declination(l, 0);
        double noon = solarTransitJ(ds, m, l);
        double cosW = (Math.sin(-0.833 * RAD) - Math.sin(phi) * Math.sin(dec)) / (Math.cos(phi) * Math.cos(dec));
        if (cosW < -1 || cosW > 1) return null;                     // polar day / night
        double w = Math.acos(cosW);
        double set = solarTransitJ(approxTransit(w, lw, n), m, l);
        double rise = noon - (set - noon);
        return new long[]{fromJulian(rise), fromJulian(set)};
    }

    /** Sun altitude in degrees (negative = below the horizon). */
    public static double sunAltitude(long ms, double lat, double lng) {
        double lw = RAD * -lng, phi = RAD * lat, d = toDays(ms);
        double m = solarMeanAnomaly(d), l = eclipticLongitude(m);
        double h = siderealTime(d, lw) - rightAscension(l, 0);
        return altitude(h, phi, declination(l, 0)) / RAD;
    }

    // ── Moon ────────────────────────────────────────────────────────────────

    private static double[] moonCoords(double d) {                 // {ra, dec, distance km}
        double l = RAD * (218.316 + 13.176396 * d);
        double m = RAD * (134.963 + 13.064993 * d);
        double f = RAD * (93.272 + 13.229350 * d);
        double lon = l + RAD * 6.289 * Math.sin(m);
        double lat = RAD * 5.128 * Math.sin(f);
        double dist = 385001 - 20905 * Math.cos(m);
        return new double[]{rightAscension(lon, lat), declination(lon, lat), dist};
    }

    /** Moon altitude in radians, with refraction. */
    private static double moonAltitude(long ms, double lat, double lng) {
        double lw = RAD * -lng, phi = RAD * lat, d = toDays(ms);
        double[] c = moonCoords(d);
        double h = siderealTime(d, lw) - c[0];
        double alt = altitude(h, phi, c[1]);
        return alt + astroRefraction(alt);
    }

    /** Fraction of the moon that is lit (0–1) and its phase (0 new, 0.25 first quarter, 0.5 full, 0.75 last). */
    @NonNull
    public static double[] moonIllumination(long ms) {
        double d = toDays(ms);
        double sm = solarMeanAnomaly(d), sl = eclipticLongitude(sm);
        double sRa = rightAscension(sl, 0), sDec = declination(sl, 0);
        double[] mc = moonCoords(d);
        double sdist = 149598000;
        double phi = Math.acos(Math.sin(sDec) * Math.sin(mc[1]) + Math.cos(sDec) * Math.cos(mc[1]) * Math.cos(sRa - mc[0]));
        double inc = Math.atan2(sdist * Math.sin(phi), mc[2] - sdist * Math.cos(phi));
        double angle = Math.atan2(Math.cos(sDec) * Math.sin(sRa - mc[0]),
                Math.sin(sDec) * Math.cos(mc[1]) - Math.cos(sDec) * Math.sin(mc[1]) * Math.cos(sRa - mc[0]));
        double fraction = (1 + Math.cos(inc)) / 2;
        double phase = 0.5 + 0.5 * inc * (angle < 0 ? -1 : 1) / PI;
        return new double[]{fraction, phase};
    }

    /** Moonrise and moonset (epoch ms, or -1) during the local day starting at {@code dayStartMs}. */
    @NonNull
    private static long[] moonTimesForDay(long dayStartMs, double lat, double lng) {
        double hc = 0.133 * RAD;
        double h0 = moonAltitude(dayStartMs, lat, lng) - hc;
        double rise = -1, set = -1;
        for (int i = 1; i <= 24; i += 2) {
            double h1 = moonAltitude(dayStartMs + i * 3_600_000L, lat, lng) - hc;
            double h2 = moonAltitude(dayStartMs + (i + 1) * 3_600_000L, lat, lng) - hc;
            double a = (h0 + h2) / 2 - h1, b = (h2 - h0) / 2;
            double xe = -b / (2 * a), ye = (a * xe + b) * xe + h1;
            double disc = b * b - 4 * a * h1;
            int roots = 0;
            double x1 = 0, x2 = 0;
            if (disc >= 0) {
                double dx = Math.sqrt(disc) / (Math.abs(a) * 2);
                x1 = xe - dx;
                x2 = xe + dx;
                if (Math.abs(x1) <= 1) roots++;
                if (Math.abs(x2) <= 1) roots++;
                if (x1 < -1) x1 = x2;
            }
            if (roots == 1) {
                if (h0 < 0) rise = i + x1; else set = i + x1;
            } else if (roots == 2) {
                rise = i + (ye < 0 ? x2 : x1);
                set = i + (ye < 0 ? x1 : x2);
            }
            if (rise >= 0 && set >= 0) break;
            h0 = h2;
        }
        return new long[]{rise < 0 ? -1 : dayStartMs + Math.round(rise * 3_600_000),
                set < 0 ? -1 : dayStartMs + Math.round(set * 3_600_000)};
    }

    /** The moon's current or next pass: {rise, set} in epoch ms (either -1 if not found within ±2 days). */
    @NonNull
    public static long[] moonPass(long now, double lat, double lng) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long today = c.getTimeInMillis();
        List<long[]> events = new ArrayList<>();                    // {time, 1=rise / 0=set}
        for (int k = -1; k <= 1; k++) {
            long[] t = moonTimesForDay(today + k * 86_400_000L, lat, lng);
            if (t[0] > 0) events.add(new long[]{t[0], 1});
            if (t[1] > 0) events.add(new long[]{t[1], 0});
        }
        Collections.sort(events, (x, y) -> Long.compare(x[0], y[0]));
        // Walk the rises in order: the first whose pass covers now (up now),
        // otherwise the first one still to come (down now: the next pass).
        for (int i = 0; i < events.size(); i++) {
            if (events.get(i)[1] != 1) continue;
            long r = events.get(i)[0], s = -1;
            for (int j = i + 1; j < events.size(); j++) {
                if (events.get(j)[1] == 0) { s = events.get(j)[0]; break; }
            }
            if (r <= now && (s < 0 || s >= now)) return new long[]{r, s};
            if (r > now) return new long[]{r, s};
        }
        return new long[]{-1, -1};
    }

    // ── Overhead points and moon altitude (Home globe) ─────────────────────

    /** Where on Earth the sun is straight overhead right now: {lat, lng} in degrees. */
    @NonNull
    public static double[] subSolarPoint(long ms) {
        double d = toDays(ms);
        double m = solarMeanAnomaly(d), l = eclipticLongitude(m);
        double ra = rightAscension(l, 0), dec = declination(l, 0);
        return new double[]{dec / RAD, wrapLng((ra - siderealTime(d, 0)) / RAD)};
    }

    /** Where on Earth the moon is straight overhead right now: {lat, lng} in degrees. */
    @NonNull
    public static double[] subLunarPoint(long ms) {
        double d = toDays(ms);
        double[] c = moonCoords(d);
        return new double[]{c[1] / RAD, wrapLng((c[0] - siderealTime(d, 0)) / RAD)};
    }

    /** Moon altitude in degrees (negative = below the horizon). */
    public static double moonAltitudeDeg(long ms, double lat, double lng) {
        return moonAltitude(ms, lat, lng) / RAD;
    }

    /**
     * The parts of the local day starting at {@code dayStart} when the moon is up, as pairs
     * of fractions of the day (0–1), sampled every 10 minutes.
     */
    @NonNull
    public static float[] moonUpSpans(long dayStart, double lat, double lng) {
        float[] out = new float[8];
        int n = 0;
        float start = -1f;
        for (int i = 0; i <= 144; i++) {
            boolean up = moonAltitude(dayStart + i * 600_000L, lat, lng) > 0;
            float u = i / 144f;
            if (up && start < 0) start = u;
            if ((!up || i == 144) && start >= 0) {
                if (n + 2 > out.length) out = java.util.Arrays.copyOf(out, out.length * 2);
                out[n++] = start;
                out[n++] = u;
                start = -1f;
            }
        }
        return java.util.Arrays.copyOf(out, n);
    }

    private static double wrapLng(double lng) {
        lng = ((lng + 180) % 360 + 360) % 360 - 180;
        return lng;
    }

    // ── Where each body is on its 24-hour loop ──────────────────────────────

    /**
     * The sun's loop around now: {from, to, up} where up = 1 means it's day
     * (from = sunrise, to = sunset) and 0 means night (from = last sunset,
     * to = next sunrise). Null near the poles when there's no rise/set.
     */
    @Nullable
    public static long[] sunLoop(long now, double lat, double lng) {
        long[] today = sunTimes(now, lat, lng);
        if (today == null) return null;
        if (now >= today[0] && now <= today[1]) return new long[]{today[0], today[1], 1};
        if (now < today[0]) {
            long[] y = sunTimes(now - 86_400_000L, lat, lng);
            return y == null ? null : new long[]{y[1], today[0], 0};
        }
        long[] tm = sunTimes(now + 86_400_000L, lat, lng);
        return tm == null ? null : new long[]{today[1], tm[0], 0};
    }

    /** The moon's loop around now: {from, to, up} like {@link #sunLoop}; null if no rise/set found. */
    @Nullable
    public static long[] moonLoop(long now, double lat, double lng) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long day = c.getTimeInMillis();
        List<long[]> ev = new ArrayList<>();                         // {time, 1 rise / 0 set}
        for (int k = -2; k <= 2; k++) {
            long[] t = moonTimesForDay(day + k * 86_400_000L, lat, lng);
            if (t[0] > 0) ev.add(new long[]{t[0], 1});
            if (t[1] > 0) ev.add(new long[]{t[1], 0});
        }
        Collections.sort(ev, (x, y) -> Long.compare(x[0], y[0]));
        long[] last = null, next = null;
        for (long[] e : ev) {
            if (e[0] <= now) last = e;
            else { next = e; break; }
        }
        if (last == null || next == null) return null;
        return new long[]{last[0], next[0], last[1]};               // up when the last event was a rise
    }

    /** The next moonrise and moonset after now (either −1 if not within two days). */
    @NonNull
    public static long[] nextMoonEvents(long now, double lat, double lng) {
        long rise = -1, set = -1;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long day = c.getTimeInMillis();
        for (int k = 0; k <= 2 && (rise < 0 || set < 0); k++) {
            long[] t = moonTimesForDay(day + k * 86_400_000L, lat, lng);
            if (rise < 0 && t[0] > now) rise = t[0];
            if (set < 0 && t[1] > now) set = t[1];
        }
        return new long[]{rise, set};
    }

    // ── Qibla ───────────────────────────────────────────────────────────────

    private static final double KAABA_LAT = 21.422487, KAABA_LNG = 39.826206;

    /** Great-circle bearing (degrees from true north, 0–360) from a point to the Kaaba. */
    public static double qiblaBearing(double lat, double lng) {
        double phi = Math.toRadians(lat), phiK = Math.toRadians(KAABA_LAT);
        double dl = Math.toRadians(KAABA_LNG - lng);
        double y = Math.sin(dl);
        double x = Math.cos(phi) * Math.tan(phiK) - Math.sin(phi) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    /** Distance to the Kaaba in km (haversine). */
    public static double kaabaDistanceKm(double lat, double lng) {
        double r = 6371.0;
        double dLat = Math.toRadians(KAABA_LAT - lat), dLng = Math.toRadians(KAABA_LNG - lng);
        double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(KAABA_LAT))
                * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }
}
