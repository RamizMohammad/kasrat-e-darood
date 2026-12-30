package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Ramadan choices, the moon-sighting adjustment and the prayer reminders. The phone's own copy
 * is the one that counts, so they work without internet; the account keeps them for a new phone.
 * A change that couldn't be sent goes out the next time the app opens.
 */
public final class PrefsSync {

    private PrefsSync() { }

    /** Something changed here. */
    public static void changed(@NonNull Context ctx) {
        new AppPrefs(ctx).markUnsent();
        push(ctx);
    }

    /** A new account takes over what was set on this phone before signing in: these, the daily reminder and prayer times. */
    public static void adopt(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        changed(app);
        AppPrefs p = new AppPrefs(app);
        JsonObject reminder = new JsonObject(), all = new JsonObject(), body = new JsonObject();
        reminder.addProperty("enabled", p.reminderOn());
        reminder.addProperty("time", p.reminderTime());
        all.add("reminders", reminder);
        all.addProperty("prayer_method", p.prayerMethod());
        all.addProperty("prayer_school", p.prayerSchool());
        body.add("preferences", all);
        ApiClient.get(app).updatePreferences(body).enqueue(new Callback<dto.UserDto>() {
            @Override public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) { }
            @Override public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) { }
        });
    }

    /** Sends the choices if the server doesn't have them yet. */
    public static void push(@NonNull Context ctx) {
        Context app = ctx.getApplicationContext();
        AppPrefs p = new AppPrefs(app);
        String user = new TokenStore(app).userId();
        if (user == null || !unsent(p)) return;
        int change = p.unsentChange();

        JsonObject ramadan = new JsonObject();
        ramadan.addProperty("target", p.ramadanTarget());
        ramadan.addProperty("sehri", p.sehriAlert());
        ramadan.addProperty("sehri_before", p.sehriBefore());
        ramadan.addProperty("iftar", p.iftarAlert());
        JsonArray prayers = new JsonArray();
        for (int i = 0; i < 5; i++) if (p.prayerNudge(i)) prayers.add(i);
        JsonObject all = new JsonObject();
        all.add("ramadan", ramadan);
        all.addProperty("hijri_offset", Dates.hijriOffset());
        all.add("prayer_reminders", prayers);
        JsonObject body = new JsonObject();
        body.add("preferences", all);
        ApiClient.get(app).updatePreferences(body).enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) {
                // Changed again meanwhile, or another account now: that one is still to be sent.
                if (r.isSuccessful() && user.equals(new TokenStore(app).userId())) p.markSent(change);
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) { }
        });
    }

    /** What the account has, just read from the server. What was changed here and not sent yet stays. */
    public static void take(@NonNull Context ctx, @Nullable dto.Preferences s) {
        AppPrefs p = new AppPrefs(ctx);
        if (s == null || unsent(p)) return;
        if (s.ramadan != null) {
            p.setRamadan(s.ramadan.target, s.ramadan.sehri, s.ramadan.sehriBefore, s.ramadan.iftar);
        }
        if (s.hijriOffset != null) Dates.setHijriOffset(ctx, s.hijriOffset);
        List<Integer> prayers = s.prayerReminders;
        if (prayers != null) {
            for (int i = 0; i < 5; i++) p.setPrayerNudge(i, prayers.contains(i));
        }
    }

    /** Set in a version that kept them only on the phone: the account doesn't have them either. */
    private static boolean unsent(@NonNull AppPrefs p) { return p.unsent(Dates.hijriOffset() != 0); }
}
