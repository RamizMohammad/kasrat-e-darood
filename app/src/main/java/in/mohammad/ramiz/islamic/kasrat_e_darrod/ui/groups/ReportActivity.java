package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.material.button.MaterialButton;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.HiddenPeople;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.LeaveGuard;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** "Tell us about a problem" with a group, a khatm or a person. It is also hidden from this person. */
public final class ReportActivity extends BaseActivity {
    private static final String KIND = "kind", ID = "id", NAME = "name";
    private static final int[] VIEWS = {R.id.rp_rude, R.id.rp_misleading, R.id.rp_spam, R.id.rp_other};
    private static final String[] REASONS = {"rude", "misleading", "spam", "other"};

    /** {@code kind}: "group", "khatm" or "user". */
    @NonNull
    public static Intent intent(@NonNull Context ctx, @NonNull String kind, @NonNull String id, @NonNull String name) {
        return new Intent(ctx, ReportActivity.class).putExtra(KIND, kind).putExtra(ID, id).putExtra(NAME, name);
    }

    private MaterialButton send;
    private EditText words;
    private TextView error;
    private int picked = -1;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_report);
        EdgeInsets.padSystemBars(findViewById(R.id.root), true);
        LeaveGuard.on(this, findViewById(R.id.btn_back), () -> busy || picked >= 0);
        ((TextView) findViewById(R.id.rp_what)).setText(getString(R.string.rp_what, getIntent().getStringExtra(NAME)));
        send = findViewById(R.id.rp_send);
        words = findViewById(R.id.rp_words);
        error = findViewById(R.id.rp_error);
        send.setOnClickListener(v -> send());
        for (int i = 0; i < VIEWS.length; i++) {
            int n = i;
            findViewById(VIEWS[i]).setOnClickListener(v -> {
                Haptics.tick(this);
                pick(n);
            });
        }
        if (savedInstanceState != null) pick(savedInstanceState.getInt("picked", -1));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("picked", picked);
    }

    private void pick(int n) {
        picked = n;
        for (int i = 0; i < VIEWS.length; i++) findViewById(VIEWS[i]).setSelected(i == n);
        words.setVisibility(n < 0 ? View.GONE : View.VISIBLE);
        send.setEnabled(n >= 0 && !busy);
    }

    private void send() {
        if (busy || picked < 0) return;
        setBusy(true);
        String note = Groups.clean(words.getText());
        ApiClient.get(this).report(new dto.ReportRequest(getIntent().getStringExtra(KIND), getIntent().getStringExtra(ID),
                REASONS[picked], note.isEmpty() ? null : note)).enqueue(new Callback<dto.OkResponse>() {
            @Override
            public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) {
                if (isFinishing()) return;
                if (r.isSuccessful() || r.code() == 404) {                   // 404: already gone
                    Haptics.click(ReportActivity.this);
                    if ("user".equals(getIntent().getStringExtra(KIND))) {
                        HiddenPeople.add(getApplicationContext(), getIntent().getStringExtra(ID));
                    }
                    Toast.makeText(getApplicationContext(), R.string.rp_thanks, Toast.LENGTH_LONG).show();
                    finish();
                } else {
                    setBusy(false);
                    fail(r.code() == 429 ? R.string.rp_many : R.string.g_find_error);
                }
            }

            @Override
            public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) {
                if (isFinishing()) return;
                setBusy(false);
                fail(R.string.error_network);
            }
        });
    }

    private void setBusy(boolean on) {
        busy = on;
        send.setEnabled(!on);
        send.setText(on ? R.string.rp_sending : R.string.rp_send);
    }

    private void fail(int text) {
        Haptics.reject(this);
        error.setText(text);
        Motion.show(error);
    }
}
