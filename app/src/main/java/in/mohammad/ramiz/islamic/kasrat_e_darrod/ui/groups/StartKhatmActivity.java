package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.CompositeDateValidator;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Chosen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.RecitationStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.ApiCache;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.LeaveGuard;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.AskNumber;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SegmentRow;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.ChooseDaroodActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.SimpleTextWatcher;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Start a shared khatm: for whom, what, how many, until when. The same page changes one later. */
public final class StartKhatmActivity extends BaseActivity {
    private static final String GROUP = "group_id", EDIT = "khatm";
    private static final long[] TARGETS = {11_000, 41_000, 1_00_000};           // then "Other"
    private static final int[] DAYS = {3, 7, 40};                                // then "Other"
    private static final long MIN = 100, MAX = 1_000_000_000, DAY_MS = 86_400_000L;

    /** {@code groupId}: started inside that group, its members see it there. */
    @NonNull
    static Intent intent(@NonNull Context ctx, @Nullable String groupId) {
        return new Intent(ctx, StartKhatmActivity.class).putExtra(GROUP, groupId);
    }

    @NonNull
    static Intent change(@NonNull Context ctx, @NonNull dto.Khatm k) {
        return new Intent(ctx, StartKhatmActivity.class).putExtra(EDIT, new Gson().toJson(k, dto.Khatm.class));
    }

    private EditText name;
    private TextView error;
    private SegmentRow target, days;
    private MaterialSwitch guests;
    private MaterialButton go;
    @Nullable private dto.Khatm edit;
    @Nullable private String recitationId;
    private long goal = 1_00_000;
    private LocalDate end = Khatms.today().plusDays(7);
    private boolean busy;

    private final ActivityResultLauncher<Intent> choose = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                String id = ChooseDaroodActivity.picked(r);
                if (id == null) return;
                recitationId = id;
                recitation();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_start_khatm);
        EdgeInsets.padSystemBars(findViewById(R.id.root), true);
        name = findViewById(R.id.start_name);
        error = findViewById(R.id.start_error);
        target = findViewById(R.id.start_target);
        days = findViewById(R.id.start_days);
        guests = findViewById(R.id.start_guests);
        go = findViewById(R.id.start_go);
        String json = getIntent().getStringExtra(EDIT);
        if (json != null) edit = new Gson().fromJson(json, dto.Khatm.class);
        if (edit != null) {
            ((TextView) findViewById(R.id.start_title)).setText(R.string.k_change_title);
            go.setText(R.string.action_save);
            findViewById(R.id.start_change).setVisibility(View.GONE);      // what is recited can't change under people
            findViewById(R.id.start_note).setVisibility(View.GONE);
            recitationId = edit.recitationId;
            goal = edit.target;
            LocalDate d = Khatms.day(edit.endsOn);
            if (d != null) end = d;
            if (savedInstanceState == null) {
                name.setText(edit.title);
                guests.setChecked(edit.guests);
            }
        }
        if (savedInstanceState != null) {
            recitationId = savedInstanceState.getString("rec");
            goal = savedInstanceState.getLong("goal", goal);
            end = LocalDate.ofEpochDay(savedInstanceState.getLong("end", end.toEpochDay()));
        }
        LeaveGuard.on(this, findViewById(R.id.btn_back), () -> busy || !Groups.clean(name.getText()).equals(edit == null ? "" : edit.title));
        name.addTextChangedListener(new SimpleTextWatcher(t -> error.setVisibility(View.GONE)));
        if (edit == null) {
            View.OnClickListener change = v -> choose.launch(ChooseDaroodActivity.pick(this, recitationId));
            findViewById(R.id.start_what).setOnClickListener(change);
            findViewById(R.id.start_change).setOnClickListener(change);
        } else {
            findViewById(R.id.start_what).setClickable(false);
        }
        String other = getString(R.string.g_other);
        target.set(new CharSequence[]{Numbers.format(11_000), Numbers.format(41_000), getString(R.string.g_lakh, 1), other},
                this::pickTarget);
        days.set(new CharSequence[]{getString(R.string.k_3_days), getString(R.string.k_1_week), getString(R.string.k_40_days), other},
                this::pickDays);
        showTarget();
        showEnd();
        go.setOnClickListener(v -> submit());
        recitation();
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.start_column));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("rec", recitationId);
        out.putLong("goal", goal);
        out.putLong("end", end.toEpochDay());
    }

    /** The chosen one, else what is being counted now. */
    private void recitation() {
        RecitationStore store = RecitationStore.get(this);
        store.load(new RecitationStore.Callback() {
            @Override
            public void onList(@NonNull List<dto.RecitationDto> list, boolean fromCache) {
                if (isFinishing()) return;
                dto.RecitationDto r = store.byId(recitationId);
                if (r == null && edit == null) r = Chosen.current(StartKhatmActivity.this, list);
                if (r != null) recitationId = r.id;
                ((TextView) findViewById(R.id.start_rec)).setText(r != null
                        ? RecitationStore.title(r, new AppPrefs(StartKhatmActivity.this).lang())
                        : edit != null ? edit.recitationName : getString(R.string.d_choose));
            }

            @Override
            public void onError(boolean offline) { }
        });
    }

    private void pickTarget(int i) {
        if (i < TARGETS.length) {
            goal = TARGETS[i];
            showTarget();
            return;
        }
        AskNumber.ask(this, R.string.k_how_many, target.picked() == TARGETS.length ? goal : 0, MIN, MAX, n -> {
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

    private void pickDays(int i) {
        if (i < DAYS.length) {
            end = Khatms.today().plusDays(DAYS[i]);
            showEnd();
            return;
        }
        long today = Khatms.today().toEpochDay() * DAY_MS, last = today + 365 * DAY_MS;
        MaterialDatePicker<Long> p = MaterialDatePicker.Builder.datePicker().setTitleText(R.string.k_finish)
                .setSelection(Math.max(today, end.toEpochDay() * DAY_MS))
                .setCalendarConstraints(new CalendarConstraints.Builder().setStart(today).setEnd(last)
                        .setValidator(CompositeDateValidator.allOf(Arrays.asList(
                                DateValidatorPointForward.from(today), DateValidatorPointBackward.before(last)))).build())
                .build();
        p.addOnPositiveButtonClickListener(ms -> {
            end = LocalDate.ofEpochDay(Math.floorDiv(ms, DAY_MS));
            showEnd();
        });
        p.show(getSupportFragmentManager(), "end");
    }

    private void showEnd() {
        long left = end.toEpochDay() - Khatms.today().toEpochDay();
        int at = DAYS.length;
        for (int i = 0; i < DAYS.length; i++) if (DAYS[i] == left) at = i;
        days.pick(at);
        ((TextView) findViewById(R.id.start_day)).setText(getString(R.string.k_until, Khatms.dayText(this, end)));
    }

    private void submit() {
        if (busy) return;
        String title = Groups.clean(name.getText());
        if (title.length() < 2) {
            fail(getString(R.string.k_err_name));
            Motion.nudge(name);
            name.requestFocus();
            return;
        }
        if (recitationId == null) {
            fail(getString(R.string.k_err_rec));
            return;
        }
        JsonObject b = new JsonObject();
        b.addProperty("title", title);
        b.addProperty("target", goal);
        b.addProperty("ends_on", end.toString());
        b.addProperty("guests", guests.isChecked());
        if (edit == null) {
            b.addProperty("recitation_id", recitationId);
            String group = getIntent().getStringExtra(GROUP);
            if (group != null) b.addProperty("group_id", group);
        }
        setBusy(true);
        Call<dto.KhatmDetail> call = edit == null ? ApiClient.get(this).startKhatm(b) : ApiClient.get(this).updateKhatm(edit.code, b);
        call.enqueue(new Callback<dto.KhatmDetail>() {
            @Override
            public void onResponse(@NonNull Call<dto.KhatmDetail> c, @NonNull Response<dto.KhatmDetail> r) {
                if (isFinishing()) return;
                dto.KhatmDetail k = r.body();
                if (r.isSuccessful() && k != null) {
                    Haptics.click(StartKhatmActivity.this);
                    ApiCache.put(StartKhatmActivity.this, Khatms.key(k.code), k);
                    if (edit == null) {
                        Monitor.event(Monitor.KHATM_STARTED);
                        startActivity(KhatmActivity.intent(StartKhatmActivity.this, k.code));
                    }
                    finish();
                } else {
                    setBusy(false);
                    fail(Khatms.error(StartKhatmActivity.this, r));
                }
            }

            @Override
            public void onFailure(@NonNull Call<dto.KhatmDetail> c, @NonNull Throwable t) {
                if (isFinishing()) return;
                setBusy(false);
                fail(getString(R.string.error_network));
            }
        });
    }

    private void setBusy(boolean on) {
        busy = on;
        go.setEnabled(!on);
        go.setText(edit != null ? (on ? R.string.k_saving : R.string.action_save) : on ? R.string.k_starting : R.string.k_start_this);
    }

    private void fail(@NonNull String text) {
        Haptics.reject(this);
        error.setText(text);
        Motion.show(error);
    }
}
