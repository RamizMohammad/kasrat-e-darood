package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.gson.reflect.TypeToken;

import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Totals;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.ApiCache;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Prefetch;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Net;

/** "Saved. JazakAllah khair": what was added, where today stands, and "Made a mistake? Undo". */
public final class SavedActivity extends BaseActivity implements Totals.Listener, OfflineStore.Listener {
    private static final String UUID = "uuid", ID = "id", NAME = "name", DAROOD = "darood", COUNT = "count",
            ROUND = "round", KHATM = "khatm";

    /** {@code khatm}: the title of the shared khatm it is for, if any. {@code round} > 0 when it came from the tasbih: "Undo" then puts the count back on it. */
    @NonNull
    static Intent intent(@NonNull Context ctx, @NonNull String uuid, @NonNull String recitationId,
                         @NonNull String name, boolean darood, int count, int round, @Nullable String khatm) {
        return new Intent(ctx, SavedActivity.class).putExtra(UUID, uuid).putExtra(ID, recitationId)
                .putExtra(NAME, name).putExtra(DAROOD, darood).putExtra(COUNT, count).putExtra(ROUND, round)
                .putExtra(KHATM, khatm);
    }

    private MaterialButton undo, done;
    private boolean undoing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_saved);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);          // teal ground in both themes
        bars.setAppearanceLightNavigationBars(false);

        int count = getIntent().getIntExtra(COUNT, 0);
        ((TextView) findViewById(R.id.saved_count)).setText(Numbers.format(count));
        if (!getIntent().getBooleanExtra(DAROOD, true)) {
            ((TextView) findViewById(R.id.saved_unit)).setText(
                    getString(R.string.d_saved_unit_any, getIntent().getStringExtra(NAME)));
        }
        ((BeadRowView) findViewById(R.id.saved_beads)).setColors(ContextCompat.getColor(this, R.color.d_gold),
                ContextCompat.getColor(this, R.color.d_saved_bead_off));
        done = findViewById(R.id.saved_done);
        undo = findViewById(R.id.saved_undo);
        done.setOnClickListener(v -> home());
        undo.setOnClickListener(v -> undo());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { if (!undoing) home(); }
        });
        if (savedInstanceState == null) {
            Motion.enterStack(findViewById(R.id.saved_column));
            Fx.pop(findViewById(R.id.saved_tick));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        Totals.addListener(this);
        OfflineStore.get(this).addListener(this);
        render();
    }

    @Override
    protected void onStop() {
        Totals.removeListener(this);
        OfflineStore.get(this).removeListener(this);
        super.onStop();
    }

    @Override public void onTotals(@NonNull Totals.Snapshot s) { render(); }

    @Override public void onWaiting(@NonNull OfflineStore.Waiting w) { render(); }

    private void render() {
        long today = OfflineStore.get(this).today();
        int goal = new AppPrefs(this).targetToday();
        ((TextView) findViewById(R.id.saved_today)).setText(
                getString(R.string.d_saved_today, Numbers.format(today), Numbers.format(goal)));
        ((BeadRowView) findViewById(R.id.saved_beads)).setProgress(today, goal);
        TextView note = findViewById(R.id.saved_note);
        if (Guest.on(this)) {
            note.setText(R.string.si_saved_here);
            note.setVisibility(View.VISIBLE);
            return;
        }
        boolean here = !Net.online(this) && OfflineStore.get(this).waiting().logs > 0;
        String khatm = getIntent().getStringExtra(KHATM);
        if (here) note.setText(R.string.d_saved_later);
        else if (khatm != null) note.setText(getString(R.string.k_saved, khatm));
        else if (inGroup()) note.setText(R.string.d_saved_groups);
        note.setVisibility(here || khatm != null || inGroup() ? View.VISIBLE : View.GONE);
    }

    private boolean inGroup() {
        List<dto.MyGroup> groups = ApiCache.get(this, Prefetch.MY_GROUPS,
                new TypeToken<List<dto.MyGroup>>() { }.getType());
        if (groups != null) for (dto.MyGroup g : groups) if (!g.isGlobal) return true;
        return false;
    }

    private void home() {
        startActivity(MainActivity.tab(this, MainActivity.TAB_HOME));
        finish();
    }

    private void undo() {
        if (undoing) return;
        undoing = true;
        undo.setEnabled(false);
        done.setEnabled(false);
        undo.setText(R.string.d_undoing);
        String uuid = getIntent().getStringExtra(UUID), id = getIntent().getStringExtra(ID);
        int count = getIntent().getIntExtra(COUNT, 0), round = getIntent().getIntExtra(ROUND, 0);
        OfflineStore store = OfflineStore.get(this);
        store.undo(uuid, how -> {
            undoing = false;
            if (how == OfflineStore.Undone.YES) {
                if (round > 0) store.keepTasbih(id, count, round);     // back where it was
                Toast.makeText(getApplicationContext(), R.string.d_undone, Toast.LENGTH_SHORT).show();
                if (!isFinishing()) finish();
                return;
            }
            if (isFinishing()) return;
            Haptics.reject(this);
            done.setEnabled(true);
            undo.setEnabled(how == OfflineStore.Undone.OFFLINE);
            undo.setText(R.string.d_undo);
            TextView note = findViewById(R.id.saved_note);
            note.setText(how == OfflineStore.Undone.OFFLINE ? R.string.d_undo_offline : R.string.d_undo_late);
            note.setVisibility(View.VISIBLE);
        });
    }
}
