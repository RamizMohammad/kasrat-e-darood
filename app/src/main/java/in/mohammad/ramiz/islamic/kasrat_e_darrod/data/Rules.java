package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonObject;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * The rules (the server's /rules page, strings ru_*). Everyone agrees once per account before
 * other people can see what they write; Google Play asks for it. When the rules change, raise
 * {@link #VERSION} and everyone is asked again.
 */
public final class Rules {

    public static final int VERSION = 1;
    private static final String FILE = "kasrat_rules", SENT = "sent:";

    private Rules() { }

    /** Nobody signed in counts as agreed: there is nobody to ask. */
    public static boolean agreed(@NonNull Context ctx) {
        String user = new TokenStore(ctx).userId();
        return user == null || file(ctx).getInt(user, 0) >= VERSION;
    }

    public static void agree(@NonNull Context ctx) {
        String user = new TokenStore(ctx).userId();
        if (user == null) return;
        file(ctx).edit().putInt(user, VERSION).apply();
        push(ctx);
    }

    /** What the account says at sign-in, so a new phone doesn't ask again. */
    public static void take(@NonNull Context ctx, @Nullable dto.UserDto u) {
        if (u == null || u.id == null || u.rulesVersion <= 0) return;
        file(ctx).edit().putInt(u.id, u.rulesVersion).putInt(SENT + u.id, u.rulesVersion).apply();
    }

    /** Tells the server, now or the next time the app opens. */
    public static void push(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        String user = new TokenStore(app).userId();
        if (user == null) return;
        int agreed = file(app).getInt(user, 0);
        if (agreed <= file(app).getInt(SENT + user, 0)) return;
        JsonObject body = new JsonObject();
        body.addProperty("version", agreed);
        ApiClient.get(app).agreeToRules(body).enqueue(new Callback<dto.OkResponse>() {
            @Override
            public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) {
                if (r.isSuccessful()) file(app).edit().putInt(SENT + user, agreed).apply();
            }

            @Override
            public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) { }
        });
    }

    @NonNull
    private static SharedPreferences file(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
