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
    private static final int KEEP = 5;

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
        prefs(ctx).edit().putString(KEY, String.join(",", ids)).apply();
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
        for (String id : recent(ctx)) {
            dto.RecitationDto r = find(all, id);
            if (r != null) return r;
        }
        dto.RecitationDto old = find(all, UserPrefs.open(ctx, UserPrefs.HOME_PAD).getString("rec", null));
        if (old != null) return old;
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
