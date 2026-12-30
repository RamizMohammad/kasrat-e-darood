package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.res.Resources;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * About 11,000 cities with their positions (assets/cities.txt, from GeoNames), so choosing a city
 * and naming the one you are in work without internet and without asking anyone.
 * Reading the file takes a moment: not on the main thread.
 */
public final class Cities {
    private static final int MOST = 40, BIG = 15;
    private static final double NEAR_KM = 60;
    private static SoftReference<List<City>> cache = new SoftReference<>(null);

    public static final class City {
        @NonNull public final String name;
        public final double lat, lon;
        @NonNull private final String state, country;
        private final int thousands;
        @NonNull private final String[] others;

        private City(@NonNull String[] f) {
            name = f[0];
            state = f[1];
            country = f[2];
            lat = Double.parseDouble(f[3]);
            lon = Double.parseDouble(f[4]);
            thousands = Integer.parseInt(f[5]);
            others = f.length > 6 && !f[6].isEmpty() ? f[6].split(";") : new String[0];
        }

        /** "Uttar Pradesh", or the country in the reader's language. */
        @NonNull
        public String where(@NonNull Locale language) {
            return state.isEmpty() ? new Locale("", country).getDisplayCountry(language) : state;
        }

        /** 2 = a name starts with it, 1 = a later word does, 0 = no. */
        private int matches(@NonNull String q) {
            int best = matches(name, q);
            for (int i = 0; best < 2 && i < others.length; i++) best = Math.max(best, matches(others[i], q));
            return best;
        }

        private static int matches(@NonNull String name, @NonNull String q) {
            String n = name.toLowerCase(Locale.ROOT);
            return n.startsWith(q) ? 2 : n.contains(" " + q) ? 1 : 0;
        }

        /** The name as it was typed: someone searching in Hindi or Urdu sees it in that script. */
        @NonNull
        public String shown(@NonNull String query) {
            String q = clean(query);
            if (q.isEmpty() || q.charAt(0) < 0x0600) return name;
            String best = null;
            for (String o : others) {
                if (o.startsWith(q) && (best == null || o.length() < best.length())) best = o;
            }
            return best == null ? name : best;
        }
    }

    private Cities() { }

    @WorkerThread
    @NonNull
    private static synchronized List<City> all(@NonNull Context ctx) {
        List<City> list = cache.get();
        if (list != null) return list;
        list = new ArrayList<>(11_200);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                ctx.getApplicationContext().getAssets().open("cities.txt"), StandardCharsets.UTF_8))) {
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                if (!line.isEmpty() && line.charAt(0) != '#') list.add(new City(line.split("\\|", -1)));
            }
        } catch (IOException e) {
            return list;                              // not cached: try again next time
        }
        cache = new SoftReference<>(list);
        return list;
    }

    /** Biggest first; names that start with the words come before names that only contain them. */
    @WorkerThread
    @NonNull
    public static List<City> search(@NonNull Context ctx, @NonNull String query) {
        String q = clean(query);
        if (q.isEmpty()) return big(ctx);
        List<City> first = new ArrayList<>(), then = new ArrayList<>();
        for (City c : all(ctx)) {
            int m = c.matches(q);
            if (m == 2 && first.size() < MOST) first.add(c);
            else if (m == 1 && then.size() < MOST) then.add(c);
        }
        for (City c : then) if (first.size() < MOST) first.add(c);
        return first;
    }

    /** Before anything is typed: the largest cities of the phone's country (India when it isn't known). */
    @NonNull
    private static List<City> big(@NonNull Context ctx) {
        String here = Resources.getSystem().getConfiguration().getLocales().get(0).getCountry();
        List<City> out = biggest(ctx, here);
        return out.isEmpty() ? biggest(ctx, "IN") : out;
    }

    @NonNull
    private static List<City> biggest(@NonNull Context ctx, @NonNull String country) {
        List<City> out = new ArrayList<>();
        for (City c : all(ctx)) if (out.size() < BIG && c.country.equals(country)) out.add(c);
        return out;
    }

    /**
     * What people there would call it: a big city reaches further than a small town, so the middle
     * of Delhi is "Delhi" and the middle of Noida is "Noida". Null when nothing is near.
     */
    @WorkerThread
    @Nullable
    public static City near(@NonNull Context ctx, double lat, double lon) {
        City best = null;
        double bestScore = Double.MAX_VALUE;
        for (City c : all(ctx)) {
            if (Math.abs(c.lat - lat) > 1) continue;
            double km = km(lat, lon, c.lat, c.lon);
            if (km > NEAR_KM) continue;
            double score = km / Math.sqrt(c.thousands);
            if (score < bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    /** Distance over the ground. */
    static double km(double lat1, double lon1, double lat2, double lon2) {
        double a = Math.toRadians(lat1), b = Math.toRadians(lat2);
        double x = Math.sin((b - a) / 2), y = Math.sin(Math.toRadians(lon2 - lon1) / 2);
        return 12742 * Math.asin(Math.min(1, Math.sqrt(x * x + Math.cos(a) * Math.cos(b) * y * y)));
    }

    @NonNull
    private static String clean(@NonNull String q) {
        return q.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
