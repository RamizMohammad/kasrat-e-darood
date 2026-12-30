package in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.messaging.FirebaseMessaging;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Tells the server which phone is yours. It then subscribes this phone to your
 * circles' topics and can push to you alone (join requests, role changes).
 */
public final class PushToken {
    private static final String PREFS = "kasrat_push";
    private static final String KEY_TOKEN = "token", KEY_USER = "user", KEY_AT = "at";
    private static final long REFRESH_MS = 7 * 24 * 60 * 60 * 1000L;

    private PushToken() { }

    /** After a sign-in and at each start; does nothing when the server already knows. */
    public static void register(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        if (!new TokenStore(app).isLoggedIn()) return;
        try {
            FirebaseMessaging.getInstance().getToken().addOnSuccessListener(t -> send(app, t));
        } catch (RuntimeException e) {
            android.util.Log.e("PushToken", "no FCM token", e);
            Monitor.problem(e);
        }
    }

    static void send(@NonNull Context app, @Nullable String token) {
        TokenStore store = new TokenStore(app);
        String user = store.userId();
        if (token == null || user == null || !store.isLoggedIn()) return;
        SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean known = token.equals(p.getString(KEY_TOKEN, null)) && user.equals(p.getString(KEY_USER, null))
                && Math.abs(System.currentTimeMillis() - p.getLong(KEY_AT, 0)) < REFRESH_MS;
        if (known) return;
        ApiClient.get(app).registerDevice(new dto.DeviceRequest(token)).enqueue(new Callback<dto.OkResponse>() {
            @Override
            public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) {
                if (r.isSuccessful() && user.equals(new TokenStore(app).userId())) {
                    p.edit().putString(KEY_TOKEN, token).putString(KEY_USER, user)
                            .putLong(KEY_AT, System.currentTimeMillis()).apply();
                }
            }

            @Override
            public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) { }   // next start tries again
        });
    }

    /**
     * Signed out: this phone must stop getting that account's pushes. The server
     * is told while the old access token still works, and the FCM token is thrown
     * away as well, so it holds even if that call fails.
     */
    public static void forget(@NonNull Context ctx, @Nullable String accessToken) {
        Context app = ctx.getApplicationContext();
        SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String token = p.getString(KEY_TOKEN, null);
        p.edit().clear().apply();
        if (token != null && accessToken != null) {
            ApiClient.get(app).unregisterDevice("Bearer " + accessToken, token).enqueue(new Callback<dto.OkResponse>() {
                @Override public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) { }
                @Override public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) { }
            });
        }
        try {
            // Asking for the community topics again makes a new token (onNewToken).
            FirebaseMessaging.getInstance().deleteToken()
                    .addOnCompleteListener(t -> NoorMessagingService.syncTopics(app));
        } catch (RuntimeException e) {
            android.util.Log.e("PushToken", "token not deleted", e);
        }
    }
}
