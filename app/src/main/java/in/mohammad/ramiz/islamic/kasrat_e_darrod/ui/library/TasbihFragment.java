package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.SoundEffectConstants;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Chosen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.ForKhatm;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.RecitationStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRingView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * The Tasbih tab. Tap anywhere on the ring (or press a volume key) to count.
 *
 * Every tap is written to the phone's database at once, per recitation, so a count survives the
 * phone locking, the app closing and having no internet. "Save my 21 darood" moves it to the
 * saved counts, which send themselves (OfflineStore).
 */
public final class TasbihFragment extends Fragment implements MainActivity.NavSpaceAware {
    /** The server takes at most this many in one save. */
    private static final int MAX_COUNT = 100_000;
    private static final int MAX_ROUND = 99_999;

    @Nullable private View root;
    private BeadRingView ring;
    private View tapArea;
    private TextView number, hint;
    private MaterialButton save, undo, reset;

    @Nullable private dto.RecitationDto rec;
    /** The shared khatm this count is for, if any. */
    @Nullable private ForKhatm khatm;
    private int count, round = 33;
    private boolean ready, saving;
    /** The next show() reads the count from the database, even for the same recitation. */
    private boolean reread;

    private final ActivityResultLauncher<android.content.Intent> choose = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                String id = ChooseDaroodActivity.picked(r);
                if (id != null && isAdded()) Chosen.set(requireContext(), id);      // onResume shows it
            });

    public TasbihFragment() { super(R.layout.fragment_tasbih); }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        root = view;
        EdgeInsets.padTop(view);
        ring = view.findViewById(R.id.tasbih_ring);
        tapArea = view.findViewById(R.id.tasbih_tap);
        number = view.findViewById(R.id.tasbih_count);
        hint = view.findViewById(R.id.tasbih_hint);
        save = view.findViewById(R.id.tasbih_save);
        undo = view.findViewById(R.id.tasbih_undo);
        reset = view.findViewById(R.id.tasbih_reset);
        for (int n : new int[]{33, 100, 1000}) ((TextView) view.findViewById(roundView(n))).setText(Numbers.format(n));

        tapArea.setOnClickListener(v -> tap());
        view.findViewById(R.id.tasbih_change).setOnClickListener(v -> change());
        view.findViewById(R.id.tasbih_read).setOnClickListener(v -> {
            if (rec == null) change();
            else startActivity(RecitationDetailActivity.intent(requireContext(), rec.id));
        });
        undo.setOnClickListener(v -> undoOne());
        reset.setOnClickListener(v -> askStartAgain());
        save.setOnClickListener(v -> save());
        for (int n : new int[]{33, 100, 1000}) {
            view.findViewById(roundView(n)).setOnClickListener(v -> {
                Haptics.tick(requireContext());
                setRound(n);
            });
        }
        view.findViewById(R.id.round_other).setOnClickListener(v -> askRound());
        view.findViewById(R.id.for_khatm_stop).setOnClickListener(v -> {
            Haptics.tick(requireContext());
            ForKhatm.stop(requireContext());
            khatm = null;
            render(false);
        });
        if (getActivity() instanceof MainActivity) onNavSpace(((MainActivity) getActivity()).navSpace());
        render(false);
    }

    @Override
    public void onNavSpace(int px) {
        if (root != null) root.setPadding(root.getPaddingLeft(), root.getPaddingTop(), root.getPaddingRight(), px);
    }

    @Override
    public void onDestroyView() {
        root = null;
        super.onDestroyView();
    }

    /** The choice or the count may have changed on another screen ("Change", "Undo"). */
    @Override
    public void onResume() {
        super.onResume();
        reload();
    }

    public void reload() {
        if (root == null) return;
        reread = true;
        RecitationStore.get(requireContext()).load(new RecitationStore.Callback() {
            @Override
            public void onList(@NonNull List<dto.RecitationDto> list, boolean fromCache) {
                if (root != null && isAdded()) show(Chosen.current(requireContext(), list));
            }

            @Override
            public void onError(boolean offline) {
                if (root != null && isAdded() && rec == null) hint.setText(R.string.recite_error_hint);
            }
        });
    }

    private void show(@Nullable dto.RecitationDto r) {
        if (r == null || root == null) return;
        boolean same = rec != null && rec.id.equals(r.id);
        // The library answers twice (saved copy, then the server's). Reading the count again the
        // second time could overwrite a tap made in between.
        if (saving || (same && ready && !reread)) return;
        reread = false;
        rec = r;
        ready = false;
        String title = RecitationStore.title(r, new AppPrefs(requireContext()).lang());
        ((TextView) root.findViewById(R.id.tasbih_name)).setText(title);
        TextView arabic = root.findViewById(R.id.tasbih_arabic);
        arabic.setText(r.arabicName);
        arabic.setVisibility(r.arabicName == null || r.arabicName.isEmpty() ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.tasbih_read).setContentDescription(getString(R.string.d_read_full_cd, title));
        OfflineStore.get(requireContext()).tasbih(r.id, t -> {
            if (root == null || !isAdded() || rec == null || !rec.id.equals(r.id)) return;
            count = t == null ? 0 : t.count;
            round = t == null || t.target <= 0 ? new AppPrefs(requireContext()).tasbihTarget() : t.target;
            khatm = ForKhatm.now(requireContext(), r.id);
            ready = true;
            saving = false;
            render(false);
        });
    }

    private void change() {
        Haptics.tick(requireContext());
        choose.launch(ChooseDaroodActivity.pick(requireContext(), rec == null ? null : rec.id));
    }

    // ── Counting ────────────────────────────────────────────────────────────

    /** Also from the volume keys, so the phone can stay in a pocket. */
    public void tap() {
        if (root == null || !isAdded() || !ready || saving) return;
        if (count >= MAX_COUNT) {
            Haptics.reject(requireContext());
            return;
        }
        count++;
        keep();
        boolean end = count % round == 0;
        AppPrefs app = new AppPrefs(requireContext());
        if (app.haptics()) tapArea.performHapticFeedback(end
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CLOCK_TICK);
        if (app.sound()) tapArea.playSoundEffect(SoundEffectConstants.CLICK);
        render(true);
        Fx.beat(number, end);
    }

    private void undoOne() {
        if (!ready || saving || count <= 0) return;
        count--;
        keep();
        Haptics.tick(requireContext());
        render(false);
    }

    private void askStartAgain() {
        if (!ready || saving || count <= 0) return;
        KasratDialog.with(requireContext()).title(R.string.d_start_again_title)
                .body(getString(R.string.d_start_again_body, Numbers.format(count)))
                .primary(R.string.d_start_again, d -> {
                    d.dismiss();
                    if (root == null || !isAdded()) return;
                    count = 0;
                    keep();
                    render(false);
                })
                .secondary(R.string.cancel, null).show();
    }

    private void keep() {
        if (rec != null) OfflineStore.get(requireContext()).keepTasbih(rec.id, count, round);
    }

    private void render(boolean animate) {
        if (root == null) return;
        int in = count % round;
        boolean end = count > 0 && in == 0;
        int shown = end ? round : in;                    // a finished round shows the full number
        int rounds = end ? count / round : count / round + 1;
        number.setText(Numbers.format(shown));
        ring.setCount(shown, round, animate);
        hint.setText(count > round ? getString(R.string.d_round_total, Numbers.format(rounds), Numbers.format(count))
                : getString(R.string.d_tap_to_count));
        tapArea.setContentDescription(getString(R.string.d_tasbih_cd, Numbers.format(shown), Numbers.format(round)));

        boolean can = ready && !saving && count > 0;
        undo.setEnabled(can);
        reset.setEnabled(can);
        save.setEnabled(can);
        save.setText(count <= 0 ? getString(R.string.d_save_none)
                : getString(Chosen.isDarood(rec) ? R.string.d_save_n : R.string.d_save_n_any, Numbers.format(count)));
        markRound();
        root.findViewById(R.id.for_khatm).setVisibility(khatm == null ? View.GONE : View.VISIBLE);
        if (khatm != null) {
            ((TextView) root.findViewById(R.id.for_khatm_text)).setText(getString(R.string.k_for_chip, khatm.title));
        }
    }

    // ── One round ───────────────────────────────────────────────────────────

    private static int roundView(int n) {
        return n == 33 ? R.id.round_33 : n == 100 ? R.id.round_100 : n == 1000 ? R.id.round_1000 : R.id.round_other;
    }

    private void markRound() {
        if (root == null) return;
        int picked = roundView(round);
        for (int id : new int[]{R.id.round_33, R.id.round_100, R.id.round_1000, R.id.round_other}) {
            TextView t = root.findViewById(id);
            boolean on = id == picked;
            t.setSelected(on);
            t.setBackgroundResource(on ? R.drawable.bg_d_pick_14 : 0);
            t.setTextColor(ContextCompat.getColor(requireContext(), on ? R.color.d_tb_on_pick : R.color.d_on_teal));
        }
        ((TextView) root.findViewById(R.id.round_other)).setText(
                picked == R.id.round_other ? Numbers.format(round) : getString(R.string.d_round_other));
    }

    private void setRound(int n) {
        if (!ready || saving) return;
        round = Math.max(1, Math.min(MAX_ROUND, n));
        keep();
        render(false);
    }

    private void askRound() {
        if (!ready || saving) return;
        askNumber(this, R.string.d_one_round, roundView(round) == R.id.round_other ? round : 0, this::setRound);
    }

    interface Typed { void number(int n); }

    /** A small dialog with one number field (1 to 99,999). */
    static void askNumber(@NonNull Fragment f, int title, int now, @NonNull Typed done) {
        askNumber(f.requireContext(), title, now, done);
    }

    static void askNumber(@NonNull android.content.Context ctx, int title, int now, @NonNull Typed done) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.dialog_number, null, false);
        TextInputLayout layout = v.findViewById(R.id.number_layout);
        TextInputEditText input = v.findViewById(R.id.number_input);
        if (now > 0) {
            input.setText(String.valueOf(now));
            input.selectAll();
        }
        androidx.appcompat.app.AlertDialog d = new MaterialAlertDialogBuilder(ctx)
                .setTitle(title).setView(v)
                .setPositiveButton(R.string.d_ok, null)
                .setNegativeButton(R.string.action_cancel, null).create();
        Runnable take = () -> {
            int n;
            try {
                n = Integer.parseInt(String.valueOf(input.getText()).trim());
            } catch (NumberFormatException e) {
                n = 0;
            }
            if (n < 1 || n > MAX_ROUND) {
                layout.setError(ctx.getString(R.string.tasbih_custom_error, Numbers.format(MAX_ROUND)));
                return;
            }
            d.dismiss();
            done.number(n);
        };
        input.setOnEditorActionListener((t, id, e) -> {
            take.run();
            return true;
        });
        d.setOnShowListener(x -> d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(b -> take.run()));
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
        input.requestFocus();
    }

    // ── Saving ──────────────────────────────────────────────────────────────

    private void save() {
        dto.RecitationDto r = rec;
        if (r == null || !ready || saving || count <= 0) return;
        saving = true;
        int n = count, of = round;
        android.content.Context app = requireContext().getApplicationContext();
        String title = RecitationStore.title(r, new AppPrefs(app).lang());
        Haptics.click(app);
        render(false);
        ForKhatm k = khatm;
        OfflineStore.get(app).saveTasbih(r.id, n, of, k == null ? null : k.code, uuid -> {
            saving = false;
            count = 0;
            if (root == null || !isAdded()) return;
            render(false);
            startActivity(SavedActivity.intent(requireContext(), uuid, r.id, title, Chosen.isDarood(r), n, of,
                    k == null ? null : k.title));
        });
    }
}
