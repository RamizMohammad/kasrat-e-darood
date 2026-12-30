package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;

import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Chosen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.ForKhatm;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.RecitationStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.LeaveGuard;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/** "Add a count I did by hand": darood recited on a real tasbih or after prayer. What, how many, save. */
public final class AddCountActivity extends BaseActivity {
    private static final String EXTRA_ID = "recitation_id", EXTRA_KHATM = "khatm", EXTRA_TITLE = "khatm_title";
    private static final int[] QUICK = {33, 100, 300, 500};
    private static final int[] QUICK_VIEWS = {R.id.quick_33, R.id.quick_100, R.id.quick_300, R.id.quick_500};
    private static final int MAX = 99_999;

    /** {@code recitationId} null = the one being counted now. */
    @NonNull
    public static Intent intent(@NonNull Context ctx, @Nullable String recitationId) {
        return new Intent(ctx, AddCountActivity.class).putExtra(EXTRA_ID, recitationId);
    }

    /** For a shared khatm: what to recite is fixed. */
    @NonNull
    public static Intent forKhatm(@NonNull Context ctx, @NonNull ForKhatm k) {
        return intent(ctx, k.recitationId).putExtra(EXTRA_KHATM, k.code).putExtra(EXTRA_TITLE, k.title);
    }

    private TextView name, number;
    private MaterialButton save;
    @Nullable private String id, khatm, khatmTitle;
    @Nullable private dto.RecitationDto rec;
    private int count = 100;
    private boolean saving, changed;
    /** From here on "is this right?": one zero too many is easy to type. */
    private static final int MANY = 10_000;

    private final ActivityResultLauncher<Intent> choose = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                String picked = ChooseDaroodActivity.picked(r);
                if (picked == null) return;
                id = picked;
                load();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_count);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        LeaveGuard.on(this, findViewById(R.id.btn_back), () -> changed && !saving);
        name = findViewById(R.id.add_name);
        number = findViewById(R.id.add_count);
        save = findViewById(R.id.add_save);
        id = getIntent().getStringExtra(EXTRA_ID);
        if (savedInstanceState != null) {
            id = savedInstanceState.getString("id", id);
            count = savedInstanceState.getInt("count", count);
        }

        khatm = getIntent().getStringExtra(EXTRA_KHATM);
        khatmTitle = getIntent().getStringExtra(EXTRA_TITLE);
        if (khatm == null) {
            findViewById(R.id.add_what).setOnClickListener(v -> change());
            findViewById(R.id.add_change).setOnClickListener(v -> change());
        } else {
            findViewById(R.id.add_what).setClickable(false);
            findViewById(R.id.add_change).setVisibility(View.GONE);
            findViewById(R.id.for_khatm).setVisibility(View.VISIBLE);
            findViewById(R.id.for_khatm_stop).setVisibility(View.GONE);
            ((TextView) findViewById(R.id.for_khatm_text)).setText(getString(R.string.k_for_chip, khatmTitle));
        }
        findViewById(R.id.add_less).setOnClickListener(v -> set(count - 1, true));
        findViewById(R.id.add_more).setOnClickListener(v -> set(count + 1, true));
        number.setOnClickListener(v -> TasbihFragment.askNumber(this, R.string.d_count_title, count, n -> set(n, false)));
        for (int i = 0; i < QUICK.length; i++) {
            int n = QUICK[i];
            TextView q = findViewById(QUICK_VIEWS[i]);
            q.setText(Numbers.format(n));
            q.setOnClickListener(v -> set(n, true));
        }
        save.setOnClickListener(v -> check());
        render();
        load();
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.add_column));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("id", id);
        out.putInt("count", count);
    }

    private void change() {
        Haptics.tick(this);
        choose.launch(ChooseDaroodActivity.pick(this, rec == null ? null : rec.id));
    }

    private void load() {
        RecitationStore store = RecitationStore.get(this);
        store.load(new RecitationStore.Callback() {
            @Override
            public void onList(@NonNull List<dto.RecitationDto> list, boolean fromCache) {
                if (isFinishing()) return;
                dto.RecitationDto r = store.byId(id);
                rec = r != null || khatm != null ? r : Chosen.current(AddCountActivity.this, list);
                if (rec != null) id = rec.id;
                render();
            }

            @Override
            public void onError(boolean offline) { }
        });
    }

    private void set(int n, boolean pop) {
        if (saving) return;
        int next = Math.max(1, Math.min(MAX, n));
        if (next != count) Haptics.tick(this);
        changed |= next != count;
        count = next;
        render();
        if (pop) Fx.beat(number, false);
    }

    private void render() {
        name.setText(rec == null ? getString(R.string.d_choose)
                : RecitationStore.title(rec, new AppPrefs(this).lang()));
        ((MaterialButton) findViewById(R.id.add_change)).setText(rec == null ? R.string.d_choose : R.string.d_change);
        number.setText(Numbers.format(count));
        number.setContentDescription(getString(R.string.d_count_cd, Numbers.format(count)));
        for (int i = 0; i < QUICK.length; i++) {
            boolean on = QUICK[i] == count;
            findViewById(QUICK_VIEWS[i]).setSelected(on);
            findViewById(QUICK_VIEWS[i]).setBackgroundResource(on ? R.drawable.bg_d_soft_16_on : R.drawable.bg_d_soft_16);
        }
        save.setEnabled(rec != null && !saving);
        save.setText(getString(Chosen.isDarood(rec) ? R.string.d_save_count : R.string.d_save_count_any,
                Numbers.format(count)));
    }

    private void check() {
        if (count < MANY || rec == null || saving) {
            save();
            return;
        }
        KasratDialog.with(this).title(getString(R.string.ac_sure, Numbers.format(count))).body(R.string.ac_sure_body)
                .primary(R.string.ac_yes, d -> {
                    d.dismiss();
                    save();
                })
                .secondary(R.string.ac_change, null).show();
    }

    private void save() {
        dto.RecitationDto r = rec;
        if (r == null || saving) return;
        saving = true;
        int n = count;
        render();
        Haptics.click(this);
        Chosen.used(this, r.id);
        OfflineStore.get(this).saveCount(r.id, n, khatm, uuid -> {
            startActivity(SavedActivity.intent(this, uuid, r.id,
                    RecitationStore.title(r, new AppPrefs(this).lang()), Chosen.isDarood(r), n, 0, khatmTitle));
            finish();
        });
    }
}
