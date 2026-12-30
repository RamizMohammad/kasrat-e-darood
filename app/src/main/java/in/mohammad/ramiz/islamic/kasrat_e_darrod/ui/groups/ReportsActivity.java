package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.snackbar.Snackbar;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.ChoiceSheet;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** For super admins (the server checks): what people reported, and what to do about each. */
public final class ReportsActivity extends BaseActivity {
    private LinearLayout rows;
    private TextView state;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reports);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        rows = findViewById(R.id.ad_rows);
        state = findViewById(R.id.ad_state);
        load();
    }

    private void load() {
        ApiClient.get(this).openReports().enqueue(new Callback<List<dto.ReportedItem>>() {
            @Override
            public void onResponse(@NonNull Call<List<dto.ReportedItem>> c, @NonNull Response<List<dto.ReportedItem>> r) {
                if (isFinishing()) return;
                rows.removeAllViews();
                if (!r.isSuccessful() || r.body() == null) {
                    say(R.string.g_find_error);
                    return;
                }
                for (dto.ReportedItem i : r.body()) rows.addView(row(i));
                if (r.body().isEmpty()) say(R.string.ad_none);
                else state.setVisibility(View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<List<dto.ReportedItem>> c, @NonNull Throwable t) {
                if (!isFinishing()) say(R.string.error_network);
            }
        });
    }

    private void say(int text) {
        state.setText(text);
        state.setVisibility(View.VISIBLE);
    }

    @NonNull
    private View row(@NonNull dto.ReportedItem i) {
        View v = LayoutInflater.from(this).inflate(R.layout.item_report, rows, false);
        boolean khatm = "khatm".equals(i.kind);
        put(v, R.id.ar_kind, getString(khatm ? R.string.ad_khatm : "user".equals(i.kind) ? R.string.ad_person : R.string.ad_group) + " · "
                + Groups.members(this, i.people) + (i.hidden ? " · " + getString(R.string.ad_hidden) : ""));
        put(v, R.id.ar_name, i.name == null ? "" : i.name);
        put(v, R.id.ar_about, (i.description == null ? "" : i.description + "\n")
                + (i.ownerName == null ? "" : getString(R.string.ad_by, i.ownerName)));
        List<String> why = new ArrayList<>();
        if (i.reasons != null) {
            for (Map.Entry<String, Integer> e : i.reasons.entrySet()) {
                why.add(getString(R.string.ad_reason, getString(reason(e.getKey())), e.getValue()));
            }
        }
        put(v, R.id.ar_reasons, String.join("\n", why));
        put(v, R.id.ar_words, i.notes == null ? "" : String.join("\n", i.notes));
        if (khatm && i.link != null) {
            v.setOnClickListener(x -> startActivity(KhatmActivity.intent(this, i.link.substring(i.link.lastIndexOf('/') + 1))));
        }
        v.findViewById(R.id.ar_decide).setOnClickListener(x -> ChoiceSheet.with(this).title(i.name == null ? "" : i.name)
                .option(R.drawable.ic_d_check, getString(R.string.ad_keep), null, false, () -> decide(i, "keep"))
                .option(R.drawable.ic_d_eye_off, getString(R.string.ad_hide), null, false, () -> decide(i, "hide"))
                .option(R.drawable.ic_d_trash, getString(R.string.ad_remove), null, false, () -> KasratDialog.with(this)
                        .title(R.string.ad_remove).body(R.string.ad_remove_body).danger()
                        .primary(R.string.ad_remove, d -> {
                            d.dismiss();
                            decide(i, "remove");
                        }).secondary(R.string.cancel, null).show())
                .show());
        return v;
    }

    private static void put(@NonNull View row, int id, @NonNull String text) {
        TextView t = row.findViewById(id);
        t.setText(text.trim());
        t.setVisibility(text.trim().isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static int reason(@NonNull String key) {
        switch (key) {
            case "rude": return R.string.rp_rude;
            case "misleading": return R.string.rp_misleading;
            case "spam": return R.string.rp_spam;
            default: return R.string.rp_other;
        }
    }

    private void decide(@NonNull dto.ReportedItem i, @NonNull String decision) {
        if (busy) return;
        busy = true;
        JsonObject b = new JsonObject();
        b.addProperty("decision", decision);
        ApiClient.get(this).decideReport(i.kind, i.targetId, b).enqueue(new Callback<dto.OkResponse>() {
            @Override
            public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) {
                busy = false;
                if (isFinishing()) return;
                if (!r.isSuccessful() && r.code() != 409) failed(R.string.g_find_error);     // 409: already decided
                load();
            }

            @Override
            public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) {
                busy = false;
                if (!isFinishing()) failed(R.string.error_network);
            }
        });
    }

    private void failed(int text) { Snackbar.make(findViewById(R.id.root), text, Snackbar.LENGTH_LONG).show(); }
}
