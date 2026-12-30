package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.UserPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;

/** Which recitation is being counted, and the few used lately. Per account, on this phone. */
public final class Chosen {
    private static final String KEY = "recent";
    private static final String USED = "used_at";
    private static final int KEEP = 5;
    /** Back after this long: say what is going to be recited. After {@link #FORGET_MS}: the list again. */
    static final long REMIND_MS = 60 * 60_000L, FORGET_MS = 3 * 24 * 60 * 60_000L;

    /** What the Tasbih tab does when it opens. */
    public enum Open { LIST, REMIND, COUNT }

    private Chosen() { }

    @NonNull
    private static SharedPreferences prefs(@NonNull Context ctx) {
        return UserPrefs.open(ctx, UserPrefs.CHOSEN);
    }

    /** Newest first; the first one is the current choice. */
    @NonNull
    public static List<String> recent(@NonNull Context ctx) {
        List<String> out = new ArrayList<>();
        for (String id : prefs(ctx).getString(KEY, "").split(",")) if (!id.isEmpty()) out.add(id);
        return out;
    }

    public static void set(@NonNull Context ctx, @NonNull String id) {
        List<String> ids = recent(ctx);
        ids.remove(id);
        ids.add(0, id);
        while (ids.size() > KEEP) ids.remove(ids.size() - 1);
        prefs(ctx).edit().putString(KEY, String.join(",", ids))
                .putLong(USED, System.currentTimeMillis()).apply();
    }

    /** Still reciting it. */
    public static void touch(@NonNull Context ctx) {
        prefs(ctx).edit().putLong(USED, System.currentTimeMillis()).apply();
    }

    /** Since it was last recited; very long when that is not known. */
    public static long gap(@NonNull Context ctx) {
        long at = prefs(ctx).getLong(USED, 0), now = System.currentTimeMillis();
        return at <= 0 ? REMIND_MS : Math.max(0, now - at);           // chosen in a version that didn't note it
    }

    /** A count that isn't saved is never put behind the list. */
    @NonNull
    public static Open open(boolean picked, long gapMs, int unsaved) {
        if (!picked) return Open.LIST;
        if (gapMs >= FORGET_MS && unsaved == 0) return Open.LIST;
        return gapMs >= REMIND_MS ? Open.REMIND : Open.COUNT;
    }

    /** What they chose themselves, or null: then the Tasbih tab shows the list. */
    @Nullable
    public static dto.RecitationDto picked(@NonNull Context ctx, @NonNull List<dto.RecitationDto> all) {
        for (String id : recent(ctx)) {
            dto.RecitationDto r = find(all, id);
            if (r != null) return r;
        }
        return find(all, UserPrefs.open(ctx, UserPrefs.HOME_PAD).getString("rec", null));
    }

    /** Nothing was ever chosen on this phone. */
    public static boolean never(@NonNull Context ctx) {
        return recent(ctx).isEmpty() && UserPrefs.open(ctx, UserPrefs.HOME_PAD).getString("rec", null) == null;
    }

    /** Used once without becoming the current choice ("Add a count"). */
    public static void used(@NonNull Context ctx, @NonNull String id) {
        List<String> ids = recent(ctx);
        if (ids.isEmpty() || ids.get(0).equals(id)) {
            if (ids.isEmpty()) set(ctx, id);
            return;
        }
        ids.remove(id);
        ids.add(1, id);
        while (ids.size() > KEEP) ids.remove(ids.size() - 1);
        prefs(ctx).edit().putString(KEY, String.join(",", ids)).apply();
    }

    /** The current choice; the first time, the darood Home's old counter used, else the first darood. */
    @Nullable
    public static dto.RecitationDto current(@NonNull Context ctx, @NonNull List<dto.RecitationDto> all) {
        dto.RecitationDto own = picked(ctx, all);
        if (own != null) return own;
        for (dto.RecitationDto r : all) if (isDarood(r)) return r;
        return all.isEmpty() ? null : all.get(0);
    }

    @Nullable
    private static dto.RecitationDto find(@NonNull List<dto.RecitationDto> all, @Nullable String id) {
        if (id != null) for (dto.RecitationDto r : all) if (id.equals(r.id)) return r;
        return null;
    }

    /** Said on the buttons: "Save my 21 darood", but not for a surah or a kalima. */
    public static boolean isDarood(@Nullable dto.RecitationDto r) {
        if (r == null) return true;
        String s = ((r.category == null ? "" : r.category) + " " + (r.englishName == null ? "" : r.englishName))
                .toLowerCase(Locale.ROOT);
        return s.contains("darood") || s.contains("durood") || s.contains("durud") || s.contains("salawat");
    }
}
