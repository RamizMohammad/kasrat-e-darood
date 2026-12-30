package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.NonNull;

import java.util.function.Consumer;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Changing my own name or picture. */
public final class EditMe {

    private static final int LONGEST = 80;                 // the server's limit

    private EditMe() { }

    public static void name(@NonNull Activity a, @NonNull Runnable done) {
        KasratDialog.with(a).title(R.string.m_name).body(R.string.m_name_sub).textField(R.string.hint_name)
                .prefill(new TokenStore(a).userName())
                .primary(R.string.action_save, d -> {
                    String name = d.text().trim().replaceAll("\\s+", " ");
                    if (name.isEmpty() || name.length() > LONGEST) {
                        d.error(a.getString(R.string.m_name_bad));
                        return;
                    }
                    d.busy(true);
                    dto.UserUpdateRequest body = new dto.UserUpdateRequest();
                    body.displayName = name;
                    ApiClient.get(a).updateMe(body).enqueue(new Callback<dto.UserDto>() {
                        @Override
                        public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) {
                            if (r.isSuccessful()) {
                                new TokenStore(a).setUserName(name);
                                if (a.isFinishing() || a.isDestroyed()) return;
                                d.dismiss();
                                done.run();
                            } else if (!a.isFinishing()) {
                                d.busy(false);
                                d.error(a.getString(r.code() == 422 ? R.string.m_name_bad : R.string.m_name_failed));
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) {
                            if (a.isFinishing()) return;
                            d.busy(false);
                            d.error(a.getString(R.string.m_name_failed));
                        }
                    });
                })
                .secondary(R.string.cancel, null).show();
    }

    /** {@code spec}: what the avatar studio returned. */
    public static void picture(@NonNull Context ctx, @NonNull String spec, @NonNull Consumer<Boolean> done) {
        Context app = ctx.getApplicationContext();
        ApiClient.get(app).updateMe(dto.UserUpdateRequest.avatar(spec)).enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) {
                if (r.isSuccessful()) new TokenStore(app).setAvatar(spec);
                done.accept(r.isSuccessful());
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) { done.accept(false); }
        });
    }
}
