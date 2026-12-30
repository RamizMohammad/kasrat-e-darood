package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.google.gson.JsonObject;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.Restart;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.ChoiceSheet;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** English, Hindi or Urdu, from Settings, Me and Help. */
public final class Languages {

    private static final String[] TAGS = {"en", "hi", "ur"};
    private static final int[] NAMES = {R.string.lang_en, R.string.lang_hi, R.string.lang_ur};

    private Languages() { }

    @StringRes
    public static int name(@NonNull Context ctx) {
        String now = new AppPrefs(ctx).lang();
        for (int i = 0; i < TAGS.length; i++) if (TAGS[i].equals(now)) return NAMES[i];
        return NAMES[0];
    }

    public static void pick(@NonNull Context ctx) {
        String now = new AppPrefs(ctx).lang();
        ChoiceSheet s = ChoiceSheet.with(ctx).title(R.string.set_k_language);
        for (int i = 0; i < TAGS.length; i++) {
            String tag = TAGS[i];
            s.option(R.drawable.ic_d_globe, ctx.getString(NAMES[i]), null, tag.equals(now), () -> set(ctx, tag));
        }
        s.show();
    }

    private static void set(@NonNull Context ctx, @NonNull String tag) {
        Context app = ctx.getApplicationContext();
        if (tag.equals(new AppPrefs(app).lang())) return;
        JsonObject body = new JsonObject();
        body.addProperty("lang", tag);
        if (!Guest.on(app)) ApiClient.get(app).updatePreferences(body).enqueue(new Callback<dto.UserDto>() {
            @Override public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) { }
            @Override public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) { }
        });
        Restart.after(ctx, () -> new AppPrefs(app).setLang(tag));
        TodayWidget.refresh(app);
    }
}
