package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * People this person chose not to see. Their name shows as "A member" and their picture is left
 * out, everywhere. Kept on the account; the phone's copy is what the lists look at.
 */
public final class HiddenPeople {

    private static final String FILE = "kasrat_hidden_people";
    @Nullable private static String owner;
    @NonNull private static Set<String> ids = new HashSet<>();

    private HiddenPeople() { }

    public static synchronized boolean has(@NonNull Context ctx, @Nullable String userId) {
        load(ctx);
        return userId != null && ids.contains(userId);
    }

    private static synchronized void load(@NonNull Context ctx) {
        String me = new TokenStore(ctx).userId();
        if (Objects.equals(me, owner)) return;
        owner = me;
        ids = me == null ? new HashSet<>()
                : new HashSet<>(file(ctx).getStringSet(me, Collections.emptySet()));
    }

    private static synchronized void keep(@NonNull Context ctx, @NonNull Set<String> now) {
        load(ctx);
        ids = now;
        if (owner != null) file(ctx).edit().putStringSet(owner, new HashSet<>(now)).apply();
    }

    /** Also after a report: the server hides that person itself. */
    public static void add(@NonNull Context ctx, @NonNull String userId) {
        load(ctx);
        Set<String> now = new HashSet<>(ids);
        now.add(userId);
        keep(ctx, now);
    }

    /** Hides at once, and puts the name back if the server couldn't be told. */
    public static void hide(@NonNull Context ctx, @NonNull String userId, @NonNull Consumer<Boolean> done) {
        Context app = ctx.getApplicationContext();
        add(app, userId);
        ApiClient.get(app).hide(new dto.HideRequest("user", userId)).enqueue(new Callback<dto.OkResponse>() {
            @Override
            public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) {
                boolean ok = r.isSuccessful() || r.code() == 404;            // 404: that account is gone
                if (!ok) remove(app, userId);
                done.accept(ok);
            }

            @Override
            public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) {
                remove(app, userId);
                done.accept(false);
            }
        });
    }

    private static void remove(@NonNull Context ctx, @NonNull String userId) {
        load(ctx);
        Set<String> now = new HashSet<>(ids);
        now.remove(userId);
        keep(ctx, now);
    }

    /** They were all brought back. */
    public static void clear(@NonNull Context ctx) { keep(ctx, new HashSet<>()); }

    /** The app opened: what the account has, also hidden on another phone. */
    public static void refresh(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        String me = new TokenStore(app).userId();
        if (me == null) return;
        ApiClient.get(app).hidden("user").enqueue(new Callback<dto.HiddenIds>() {
            @Override
            public void onResponse(@NonNull Call<dto.HiddenIds> c, @NonNull Response<dto.HiddenIds> r) {
                if (r.body() == null || r.body().ids == null || !me.equals(new TokenStore(app).userId())) return;
                keep(app, new HashSet<>(r.body().ids));
            }

            @Override
            public void onFailure(@NonNull Call<dto.HiddenIds> c, @NonNull Throwable t) { }
        });
    }

    @NonNull
    private static SharedPreferences file(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
