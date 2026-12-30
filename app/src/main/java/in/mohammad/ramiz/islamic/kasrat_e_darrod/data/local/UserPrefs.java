package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Map;
import java.util.Set;

/**
 * Saved counts, favourites and bookmarks, one file per account, so nothing
 * passes to the next person who signs in on this phone. They stay when a
 * session ends: signing in again brings your unsent counts back.
 */
public final class UserPrefs {
    public static final String CART = "kasrat_cart";
    public static final String HOME_PAD = "kasrat_home_tasbih";
    public static final String TASBIH = "kasrat_tasbih";
    public static final String FAVOURITES = "kasrat_favourites";
    public static final String DUAS = "kasrat_duas";
    /** The recitation being counted and the ones used lately (data/Chosen). */
    public static final String CHOSEN = "kasrat_chosen";

    private static final String[] COUNTS = {CART, HOME_PAD, TASBIH};
    private static final String[] SAVED = {FAVOURITES, DUAS};
    private static final String NOBODY = "signed_out";

    private UserPrefs() { }

    /** The signed-in account's file. Keep the object while a request is out: its owner can't change. */
    @NonNull
    public static SharedPreferences open(@NonNull Context ctx, @NonNull String name) {
        return file(ctx.getApplicationContext(), name, new TokenStore(ctx).userId());
    }

    /** One account's file, whoever is signed in now. */
    @NonNull
    public static SharedPreferences forUser(@NonNull Context ctx, @NonNull String name, @NonNull String userId) {
        return file(ctx.getApplicationContext(), name, userId);
    }

    @NonNull
    private static SharedPreferences file(@NonNull Context app, @NonNull String name, @Nullable String userId) {
        return app.getSharedPreferences(name + "." + (userId == null ? NOBODY : userId), Context.MODE_PRIVATE);
    }

    /**
     * App start: up to 3.0.4 these files were shared by every account. They go
     * to whoever is signed in. With nobody signed in the counts are dropped (we
     * can't know whose they were); favourites wait for the next sign-in.
     */
    public static void upgrade(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        String userId = new TokenStore(app).userId();
        for (String name : COUNTS) {
            if (userId != null) claim(app, name, name, userId);
            else app.deleteSharedPreferences(name);
        }
        if (userId != null) claimSaved(app, userId);
    }

    /** After a sign-in. */
    static void claimSaved(@NonNull Context app, @NonNull String userId) {
        for (String name : SAVED) claim(app, name, name, userId);
        // Favourites and the chosen darood of someone who used the app before signing in.
        for (String name : new String[]{FAVOURITES, DUAS, CHOSEN}) claim(app, name + "." + NOBODY, name, userId);
    }

    /** {@code from}: the file to move into this account's own, unless that has something already. */
    @SuppressWarnings("unchecked")
    private static void claim(@NonNull Context app, @NonNull String from, @NonNull String name, @NonNull String userId) {
        SharedPreferences shared = app.getSharedPreferences(from, Context.MODE_PRIVATE);
        Map<String, ?> all = shared.getAll();
        if (all.isEmpty()) return;
        SharedPreferences mine = file(app, name, userId);
        if (mine.getAll().isEmpty()) {
            SharedPreferences.Editor e = mine.edit();
            for (Map.Entry<String, ?> x : all.entrySet()) {
                Object v = x.getValue();
                if (v instanceof Integer) e.putInt(x.getKey(), (Integer) v);
                else if (v instanceof Long) e.putLong(x.getKey(), (Long) v);
                else if (v instanceof Boolean) e.putBoolean(x.getKey(), (Boolean) v);
                else if (v instanceof Float) e.putFloat(x.getKey(), (Float) v);
                else if (v instanceof String) e.putString(x.getKey(), (String) v);
                else if (v instanceof Set) e.putStringSet(x.getKey(), (Set<String>) v);
            }
            if (!e.commit()) return;               // not saved: keep the original
        }
        app.deleteSharedPreferences(from);
    }

    /** The account was deleted: remove its files from this phone. */
    public static void erase(@NonNull Context ctx, @Nullable String userId) {
        if (userId == null) return;
        Context app = ctx.getApplicationContext();
        for (String[] group : new String[][]{COUNTS, SAVED}) {
            for (String name : group) app.deleteSharedPreferences(name + "." + userId);
        }
        app.deleteSharedPreferences(CHOSEN + "." + userId);
        in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore.get(app).erase(userId);
    }
}
