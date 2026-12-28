package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.UserPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;

/**
 * The recitation cart: recitation id → chosen count. One process-wide instance
 * shared by the Library, the cart sheet and Recitation detail.
 *
 * Saved to disk on every change, so a cart survives the app being killed.
 * Each line carries a client_uuid the server uses to ignore duplicates: a
 * "Log all" that is retried after a network error never counts twice, even
 * when the count changed in between (see {@link LogPart}).
 */
public final class Cart {

    /** One selected recitation and how many times it was recited. */
    public static final class Line {
        public final String id;
        public final String arabicName;
        public final String englishName;
        public final int step;
        public int count;
        /** Up to 3.0.4: the uuid this line was sent with. Read once, then in {@link #parts}. */
        @Nullable String clientUuid;
        /** The parts of {@link #count} that were sent but not confirmed. */
        List<LogPart> parts = new ArrayList<>();

        Line(String id, String arabicName, String englishName, int step, int count) {
            this.id = id;
            this.arabicName = arabicName;
            this.englishName = englishName;
            this.step = Math.max(1, step);
            this.count = count;
        }

        Line copy() {
            Line c = new Line(id, arabicName, englishName, step, count);
            c.parts = LogPart.copy(parts);
            return c;
        }

        /** After reading from disk. */
        void repair() {
            parts = LogPart.copy(parts);
            if (clientUuid != null && parts.isEmpty()) parts.add(new LogPart(clientUuid, count));
            clientUuid = null;
            LogPart.trim(parts, count);
        }
    }

    public interface Listener { void onCartChanged(); }

    /** The server takes at most this many items in one request; the rest wait for the next. */
    private static final int MAX_ITEMS = 200;
    private static final String KEY = "lines";
    private static final Cart INSTANCE = new Cart();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static Cart get() { return INSTANCE; }

    private final Map<String, Line> lines = new LinkedHashMap<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    @Nullable private SharedPreferences prefs;

    private Cart() { }

    /** Loads the signed-in account's cart: at app start and after each sign-in. */
    public synchronized void attach(@NonNull Context context) {
        lines.clear();
        prefs = new TokenStore(context).userId() == null ? null : UserPrefs.open(context, UserPrefs.CART);
        String json = prefs == null ? null : prefs.getString(KEY, null);
        if (json != null) {
            try {
                List<Line> saved = new Gson().fromJson(json, new TypeToken<List<Line>>() { }.getType());
                if (saved != null) {
                    for (Line l : saved) {
                        if (l == null || l.id == null || l.count <= 0) continue;
                        l.repair();
                        lines.put(l.id, l);
                    }
                }
            } catch (RuntimeException ignored) {
                prefs.edit().remove(KEY).apply();          // unreadable: start empty
            }
        }
        tell();
    }

    /** Signed out: empty here, but still saved for that account. */
    public synchronized void detach() {
        prefs = null;
        lines.clear();
        tell();
    }

    public void addListener(@NonNull Listener l) { if (!listeners.contains(l)) listeners.add(l); }

    public void removeListener(@NonNull Listener l) { listeners.remove(l); }

    public synchronized int countFor(String id) {
        Line l = lines.get(id);
        return l == null ? 0 : l.count;
    }

    /** Set an exact count for a recitation (<= 0 removes it). */
    public synchronized void set(@NonNull String id, String arabicName, String englishName, int step, int count) {
        if (count <= 0) {
            lines.remove(id);
        } else {
            Line l = lines.get(id);
            if (l == null) {
                lines.put(id, new Line(id, arabicName, englishName, step, count));
            } else {
                l.count = count;
                LogPart.trim(l.parts, count);
            }
        }
        changed();
    }

    /** Adds one step (the recitation's default increment). */
    public synchronized void add(@NonNull String id, String arabicName, String englishName, int step) {
        set(id, arabicName, englishName, step, countFor(id) + Math.max(1, step));
    }

    /** Removes one step; drops the line at zero. */
    public synchronized void subtract(@NonNull String id) {
        Line l = lines.get(id);
        if (l == null) return;
        set(id, l.arabicName, l.englishName, l.step, l.count - l.step);
    }

    public synchronized void remove(@NonNull String id) {
        if (lines.remove(id) != null) changed();
    }

    @NonNull
    public synchronized List<Line> lines() {
        List<Line> out = new ArrayList<>(lines.size());
        for (Line l : lines.values()) out.add(l.copy());
        return out;
    }

    public synchronized int distinctCount() { return lines.size(); }

    public synchronized long totalCount() {
        long t = 0;
        for (Line l : lines.values()) t += l.count;
        return t;
    }

    public synchronized boolean isEmpty() { return lines.isEmpty(); }

    /**
     * What to send now. Saved first, so if the app dies or the answer is lost,
     * the next try sends the same uuids.
     */
    @NonNull
    public synchronized List<dto.BulkItem> beginSend() {
        List<dto.BulkItem> out = new ArrayList<>();
        for (Line l : lines.values()) {
            LogPart.seal(l.parts, l.count);
            for (LogPart p : l.parts) {
                if (out.size() < MAX_ITEMS) out.add(new dto.BulkItem(l.id, p.count, p.uuid));
            }
        }
        persist();
        return out;
    }

    /** The server has these. Anything added while they were on their way stays. */
    public synchronized void removeLogged(@NonNull List<dto.BulkItem> logged) {
        Set<String> done = new HashSet<>();
        for (dto.BulkItem i : logged) done.add(i.clientUuid);
        for (Line l : new ArrayList<>(lines.values())) {
            for (LogPart p : new ArrayList<>(l.parts)) {
                if (!done.contains(p.uuid)) continue;
                l.parts.remove(p);
                l.count -= p.count;
            }
            if (l.count <= 0) lines.remove(l.id);
        }
        changed();
    }

    private void persist() {
        if (prefs != null) {
            prefs.edit().putString(KEY, new Gson().toJson(new ArrayList<>(lines.values()))).apply();
        }
    }

    private void changed() {
        persist();
        tell();
    }

    private void tell() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            for (Listener l : listeners) l.onCartChanged();
        } else {
            MAIN.post(() -> {
                for (Listener l : listeners) l.onCartChanged();
            });
        }
    }
}
