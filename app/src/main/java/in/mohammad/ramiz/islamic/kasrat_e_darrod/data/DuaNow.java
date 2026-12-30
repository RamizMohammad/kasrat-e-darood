package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.UserPrefs;

/**
 * The duas for this time of day and which of them were recited, for Home's card and its page.
 * Kept on this phone. The next part of the day starts again with its own duas.
 */
public final class DuaNow {
    private static final String WHEN = "now", DONE = "now_done";

    public final TimeDuas.Slot slot;
    public final List<TimeDuas.Dua> duas;
    /** This morning, tonight…: "2026-12-31 NIGHT". */
    public final String when;
    private final SharedPreferences prefs;

    private DuaNow(@NonNull Context ctx, @NonNull LocalDateTime t) {
        slot = TimeDuas.Slot.at(t);
        duas = TimeDuas.forSlot(slot);
        when = key(t);
        prefs = UserPrefs.open(ctx, UserPrefs.DUAS);
    }

    @NonNull
    public static DuaNow get(@NonNull Context ctx) { return new DuaNow(ctx, LocalDateTime.now()); }

    /** After midnight it is still the same night. */
    @NonNull
    static String key(@NonNull LocalDateTime t) {
        LocalDate day = t.getHour() < 4 ? t.toLocalDate().minusDays(1) : t.toLocalDate();
        return day + " " + TimeDuas.Slot.at(t).name();
    }

    @NonNull
    private Set<String> done() {
        return when.equals(prefs.getString(WHEN, null)) ? prefs.getStringSet(DONE, Collections.emptySet()) : Collections.emptySet();
    }

    public boolean recited(@NonNull TimeDuas.Dua d) { return done().contains(d.id); }

    public void recite(@NonNull TimeDuas.Dua d) {
        Set<String> all = new HashSet<>(done());                 // the stored set must not be changed itself
        all.add(d.id);
        prefs.edit().putString(WHEN, when).putStringSet(DONE, all).apply();
    }

    /** Place in {@link #duas} of the next one to recite, looking from {@code from} on and then from the start; -1: all done. */
    public int next(int from) { return next(duas, done(), from); }

    static int next(@NonNull List<TimeDuas.Dua> duas, @NonNull Set<String> done, int from) {
        for (int i = 0; i < duas.size(); i++) {
            int at = (from + i) % duas.size();
            if (!done.contains(duas.get(at).id)) return at;
        }
        return -1;
    }

    /** The one to recite now; null when they are done for now. */
    @Nullable
    public TimeDuas.Dua now() {
        int at = next(0);
        return at < 0 ? null : duas.get(at);
    }
}
