package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.button.MaterialButton;
import com.google.gson.JsonObject;

import java.util.Random;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.AskNumber;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupColourPicker;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupLook;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SegmentRow;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.LeaveGuard;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.SimpleTextWatcher;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** New group, on one page: name, colour, weekly target, who can join. Then its invite page. */
public final class CreateGroupActivity extends BaseActivity {
    private static final long[] TARGETS = {0, 30_000, 1_00_000};       // then "Other"

    private EditText name, about;
    private TextView error;
    private GroupColourPicker colour;
    private SegmentRow target, who;
    private MaterialButton make;
    private long goal = 1_00_000;
    private boolean isPublic, busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_group);
        EdgeInsets.padTop(findViewById(R.id.create_hero));
        EdgeInsets.padBottom(findViewById(R.id.root), true);
        GroupLook.lightBars(this, false);
        name = findViewById(R.id.create_name);
        about = findViewById(R.id.create_desc);
        error = findViewById(R.id.create_error);
        colour = findViewById(R.id.create_colour);
        target = findViewById(R.id.create_target);
        who = findViewById(R.id.create_who);
        make = findViewById(R.id.create_next);

        int start = new Random().nextInt(GroupLook.COLOURS);
        if (savedInstanceState != null) {
            start = savedInstanceState.getInt("colour", start);
            goal = savedInstanceState.getLong("goal", goal);
            isPublic = savedInstanceState.getBoolean("public");
        }
        colour.pick(start);
        colour.setOnPick(this::paint);
        paint(start);
        name.addTextChangedListener(new SimpleTextWatcher(t -> {
            error.setVisibility(View.GONE);
            shown();
        }));
        shown();
        target.set(new CharSequence[]{getString(R.string.g_none), Numbers.format(30_000), getString(R.string.g_lakh, 1),
                getString(R.string.g_other)}, this::pickTarget);
        showTarget();
        who.set(new CharSequence[]{getString(R.string.g_private), getString(R.string.g_public)}, i -> setPublic(i == 1));
        setPublic(isPublic);
        LeaveGuard.on(this, findViewById(R.id.btn_back), () -> busy || !Groups.clean(name.getText()).isEmpty());
        make.setOnClickListener(v -> submit());
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.create_column));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("colour", colour.picked());
        out.putLong("goal", goal);
        out.putBoolean("public", isPublic);
    }

    private void paint(int c) { GroupLook.hero(findViewById(R.id.create_hero), GroupLook.ground(this, c)); }

    private void shown() {
        String n = Groups.clean(name.getText());
        ((TextView) findViewById(R.id.create_shown)).setText(n.isEmpty() ? getString(R.string.g_your_group) : n);
    }

    private void pickTarget(int i) {
        if (i < TARGETS.length) {
            goal = TARGETS[i];
            showTarget();
            return;
        }
        AskNumber.ask(this, R.string.g_target, target.picked() == TARGETS.length ? goal : 0, 1, 1_000_000_000, n -> {
            goal = n;
            showTarget();
        });
    }

    private void showTarget() {
        int at = TARGETS.length;
        for (int i = 0; i < TARGETS.length; i++) if (TARGETS[i] == goal) at = i;
        target.label(TARGETS.length, at == TARGETS.length ? Numbers.format(goal) : getString(R.string.g_other));
        target.pick(at);
    }

    private void setPublic(boolean on) {
        isPublic = on;
        who.pick(on ? 1 : 0);
        ((TextView) findViewById(R.id.create_who_sub)).setText(on ? R.string.g_public_sub : R.string.g_private_sub);
        findViewById(R.id.create_about).setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void submit() {
        if (busy) return;
        String n = Groups.clean(name.getText());
        if (!Groups.validName(n)) {
            fail(getString(R.string.groups_err_name));
            Motion.nudge(name);
            name.requestFocus();
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("name", n);
        String d = Groups.clean(about.getText());
        if (isPublic && !d.isEmpty()) body.addProperty("description", d);
        body.addProperty("avatar", GroupLook.code(colour.picked()));
        body.addProperty("privacy", isPublic ? "public" : "private");
        body.addProperty("join_rule", "code");
        if (goal > 0) body.addProperty("weekly_goal", goal);
        setBusy(true);
        ApiClient.get(this).createGroup(body).enqueue(new Callback<dto.GroupDetail>() {
            @Override
            public void onResponse(@NonNull Call<dto.GroupDetail> call, @NonNull Response<dto.GroupDetail> r) {
                if (isFinishing()) return;
                dto.GroupDetail g = r.body();
                if (r.isSuccessful() && g != null) {
                    Haptics.click(CreateGroupActivity.this);
                    Monitor.event(Monitor.GROUP_CREATED);
                    startActivities(new Intent[]{GroupActivity.intent(CreateGroupActivity.this, g.id),
                            InviteActivity.intent(CreateGroupActivity.this, g, true)});
                    finish();
                } else {
                    setBusy(false);
                    fail(Groups.error(CreateGroupActivity.this, r));
                }
            }

            @Override
            public void onFailure(@NonNull Call<dto.GroupDetail> call, @NonNull Throwable t) {
                if (isFinishing()) return;
                setBusy(false);
                fail(getString(R.string.error_network));
            }
        });
    }

    private void setBusy(boolean on) {
        busy = on;
        make.setEnabled(!on);
        make.setText(on ? R.string.g_making : R.string.g_make);
    }

    private void fail(@NonNull String text) {
        Haptics.reject(this);
        error.setText(text);
        Motion.show(error);
    }
}
