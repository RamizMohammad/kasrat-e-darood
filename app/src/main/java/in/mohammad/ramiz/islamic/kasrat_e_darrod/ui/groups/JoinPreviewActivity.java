package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.gson.Gson;

import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupLook;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.AuraAvatarView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.ranks.RankRows;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * A group seen from outside, from its code or from Find groups, then "Join this group".
 * Joined → the group's page; "requested" (a group that approves each person) → the button
 * says the request is sent.
 */
public class JoinPreviewActivity extends BaseActivity {

    private static final String EXTRA_CODE = "code", EXTRA_GROUP = "group";
    private static final Gson GSON = new Gson();

    @NonNull
    public static Intent intent(@NonNull Context ctx, @NonNull String code, @NonNull dto.GroupDetail g) {
        return new Intent(ctx, JoinPreviewActivity.class)
                .putExtra(EXTRA_CODE, code)
                .putExtra(EXTRA_GROUP, GSON.toJson(g));
    }

    /** A public group opened by id (no code): Join calls POST /groups/{id}/join. */
    @NonNull
    public static Intent intentPublic(@NonNull Context ctx, @NonNull dto.GroupDetail g) {
        return new Intent(ctx, JoinPreviewActivity.class).putExtra(EXTRA_GROUP, GSON.toJson(g));
    }

    private String code;
    private dto.GroupDetail group;
    private MaterialButton join;
    private TextView error;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_join_preview);
        EdgeInsets.padTop(findViewById(R.id.preview_hero));
        EdgeInsets.padBottom(findViewById(R.id.root), false);
        GroupLook.lightBars(this, false);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        code = getIntent().getStringExtra(EXTRA_CODE);
        try {
            group = GSON.fromJson(getIntent().getStringExtra(EXTRA_GROUP), dto.GroupDetail.class);
        } catch (RuntimeException e) {
            group = null;
        }
        if (group == null || group.id == null) {
            finish();
            return;
        }
        join = findViewById(R.id.preview_join);
        error = findViewById(R.id.preview_error);
        join.setOnClickListener(v -> join());
        bind(group);
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.preview_column));
    }

    private void bind(@NonNull dto.GroupDetail g) {
        GroupLook.hero(findViewById(R.id.preview_hero), GroupLook.ground(this, GroupLook.colour(g.avatar, g.id)));
        ((TextView) findViewById(R.id.preview_label)).setText(code != null ? R.string.g_invited : R.string.g_public_group);
        ((TextView) findViewById(R.id.preview_name)).setText(g.name);
        TextView about = findViewById(R.id.preview_about);
        about.setText(g.description);
        about.setVisibility(g.description == null || g.description.isEmpty() ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.preview_meta)).setText(Groups.members(this, g.memberCount));
        View report = findViewById(R.id.preview_report);
        report.setVisibility(g.isPublic() ? View.VISIBLE : View.GONE);
        report.setOnClickListener(v -> {
            startActivity(ReportActivity.intent(this, "group", g.id, g.name));
            finish();
        });
        bindFaces(g.top, g.memberCount);

        boolean hasGoal = g.weeklyGoal != null && g.weeklyGoal > 0;
        ((TextView) findViewById(R.id.preview_week)).setText(Numbers.format(g.weekTotal));
        BeadRowView bar = findViewById(R.id.preview_bar);
        bar.setVisibility(hasGoal ? View.VISIBLE : View.GONE);
        findViewById(R.id.preview_of).setVisibility(hasGoal ? View.VISIBLE : View.GONE);
        if (hasGoal) {
            ((TextView) findViewById(R.id.preview_of)).setText(getString(R.string.g_of_goal, Numbers.format(g.weeklyGoal)));
            bar.setProgress(g.weekTotal, g.weeklyGoal);
        }

        if (g.isMember() || "member".equals(g.viewerStatus)) {
            join.setText(R.string.circles_open);
            join.setOnClickListener(v -> openCircle());
        } else if ("requested".equals(g.viewerStatus)) {
            requested();
        } else if (g.full) {
            join.setEnabled(false);
            join.setText(R.string.groups_err_full);
        }
    }

    /** Up to four faces from the week's top members, then "+N" for the rest (36dp, white ring). */
    private void bindFaces(List<dto.BoardEntry> top, int members) {
        LinearLayout row = findViewById(R.id.preview_faces);
        row.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        int shown = 0;
        if (top != null) {
            for (dto.BoardEntry e : top) {
                if (shown == 4) break;
                FrameLayout ring = face(row, shown, dp);
                AuraAvatarView av = new AuraAvatarView(this);
                ring.addView(av, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
                RankRows.avatar(av, e);
                shown++;
            }
        }
        int rest = members - shown;
        if (rest > 0 && shown > 0) {
            FrameLayout ring = face(row, shown, dp);
            ring.setBackgroundResource(R.drawable.bg_k_more_face);
            TextView t = new TextView(this);
            t.setText(getString(R.string.circles_more, rest));
            t.setTextAppearance(R.style.TextAppearance_K_LabelSm);
            t.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            t.setGravity(Gravity.CENTER);
            ring.addView(t, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        }
        row.setVisibility(row.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    @NonNull
    private FrameLayout face(@NonNull LinearLayout row, int index, float dp) {
        FrameLayout ring = new FrameLayout(this);
        ring.setBackgroundResource(R.drawable.bg_k_avatar_stack);
        int pad = (int) (2 * dp);
        ring.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (36 * dp), (int) (36 * dp));
        if (index > 0) lp.setMarginStart((int) (-10 * dp));
        row.addView(ring, lp);
        return ring;
    }

    private void join() {
        if (busy) return;
        busy = true;
        error.setVisibility(View.GONE);
        join.setEnabled(false);
        join.setText(R.string.circles_joining);
        Call<dto.JoinResult> call;
        if (code != null) {
            call = ApiClient.get(this).joinByCode(code);
        } else {
            call = ApiClient.get(this).joinPublicGroup(group.id);
        }
        call.enqueue(new Callback<dto.JoinResult>() {
            @Override
            public void onResponse(@NonNull Call<dto.JoinResult> call, @NonNull Response<dto.JoinResult> r) {
                if (isFinishing()) return;
                busy = false;
                if (r.isSuccessful() && r.body() != null) {
                    Haptics.click(JoinPreviewActivity.this);
                    Monitor.event(Monitor.JOIN_GROUP, "result", "requested".equals(r.body().status) ? "requested" : "joined");
                    if ("requested".equals(r.body().status)) requested();
                    else openCircle();
                } else {
                    join.setEnabled(true);
                    join.setText(R.string.g_join_this);
                    showError(Groups.error(JoinPreviewActivity.this, r));
                }
            }

            @Override
            public void onFailure(@NonNull Call<dto.JoinResult> call, @NonNull Throwable t) {
                if (isFinishing()) return;
                busy = false;
                join.setEnabled(true);
                join.setText(R.string.g_join_this);
                showError(getString(R.string.error_network));
            }
        });
    }

    private void requested() {
        join.setEnabled(false);
        join.setText(R.string.circles_requested);
        ((TextView) findViewById(R.id.preview_note)).setText(R.string.circles_requested_note);
    }

    private void openCircle() {
        startActivity(GroupActivity.intent(this, group.id));
        finish();
    }

    private void showError(@NonNull String text) {
        Haptics.reject(this);
        error.setText(text);
        Motion.show(error);
    }
}
