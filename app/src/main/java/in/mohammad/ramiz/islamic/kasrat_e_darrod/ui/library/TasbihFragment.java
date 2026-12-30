package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library;

import android.animation.ValueAnimator;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.SoundEffectConstants;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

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
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.ChoiceSheet;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * The Tasbih tab: first the list, then counting. What was chosen stays chosen while the app is in
 * use. Back after an hour it says what is going to be recited; after some days it is the list again
 * (data/Chosen#open). A count that isn't saved is never hidden behind the list.
 *
 * Counting: at 0 press Start first, so a stray touch or a pocket counts nothing. Then tap anywhere
 * on the ring (or press a volume key). Undo and Save show once something is
 * counted; the round, the full text and starting again are under Options.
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
    private MaterialButton save, undo, start;
    private View done, page, list;
    private DaroodPicker picker;
    @Nullable private KasratDialog asking;
    @Nullable private ValueAnimator breath;
    /** Decided once per visit whether to show the list, remind, or just go on. */
    private boolean decided;
    private long listAt;                      // when the list was opened

    @Nullable private dto.RecitationDto rec;
    /** The shared khatm this count is for, if any. */
    @Nullable private ForKhatm khatm;
    private int count, round = 33;
    private boolean ready, saving;
    /** Start was pressed. Only matters at 0; forgotten when this screen is left at 0. */
    private boolean started;
    private long startedAt;
    /** The next show() reads the count from the database, even for the same recitation. */
    private boolean reread;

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
        done = view.findViewById(R.id.tasbih_done);
        page = view.findViewById(R.id.tasbih_page);
        list = view.findViewById(R.id.tasbih_pick);
        picker = new DaroodPicker(list.findViewById(R.id.picker), this::choose);
        if (savedInstanceState != null) picker.filter(savedInstanceState.getString("filter", ""));
        if (Chosen.never(requireContext())) showList(false);

        start = view.findViewById(R.id.tasbih_start);
        start.setOnClickListener(v -> start());
        tapArea.setOnClickListener(v -> tap());
        view.findViewById(R.id.tasbih_change).setOnClickListener(v -> change());
        view.findViewById(R.id.tasbih_options).setOnClickListener(v -> options());
        undo.setOnClickListener(v -> undoOne());
        save.setOnClickListener(v -> save(null));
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
        picker.close();
        if (asking != null) asking.dismiss();
        super.onDestroyView();
    }

    /** The choice or the count may have changed on another screen (Home's list, "Undo"). */
    @Override
    public void onResume() {
        super.onResume();
        decided = false;
        if (picking() && System.currentTimeMillis() - Chosen.gap(requireContext()) > listAt
                && !Chosen.never(requireContext())) {
            decided = true;                              // chosen meanwhile, on Home's own list
            list.setVisibility(View.GONE);
        }
        bars();
        if (picking()) picker.load(chosenId());
        reload();
        breathe(true);
    }

    @Override
    public void onPause() {
        breathe(false);
        if (count <= 0 && started) {
            started = false;
            render(false);
        }
        if (counting() && decided && rec != null) Chosen.touch(requireContext());
        super.onPause();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if (picker != null) out.putString("filter", picker.filter());
    }

    public void reload() {
        if (root == null) return;
        reread = true;
        RecitationStore.get(requireContext()).load(new RecitationStore.Callback() {
            @Override
            public void onList(@NonNull List<dto.RecitationDto> list, boolean fromCache) {
                if (root == null || !isAdded()) return;
                dto.RecitationDto r = Chosen.picked(requireContext(), list);
                if (r != null) show(r);
                else if (!picking()) showList(false);
            }

            @Override
            public void onError(boolean offline) {
                // The list says what is wrong, and has "Try again".
                if (root != null && isAdded() && rec == null && !picking()) showList(false);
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
        if (!same) started = false;
        String title = RecitationStore.title(r, new AppPrefs(requireContext()).lang());
        ((TextView) root.findViewById(R.id.tasbih_name)).setText(title);
        root.findViewById(R.id.tasbih_change).setContentDescription(getString(R.string.t_change_cd, title));
        OfflineStore.get(requireContext()).tasbih(r.id, t -> {
            if (root == null || !isAdded() || rec == null || !rec.id.equals(r.id)) return;
            count = t == null ? 0 : t.count;
            round = t == null || t.target <= 0 ? new AppPrefs(requireContext()).tasbihTarget() : t.target;
            khatm = ForKhatm.now(requireContext(), r.id);
            ready = true;
            saving = false;
            render(false);
            decide(title);
        });
    }

    // ── The list, or counting ───────────────────────────────────────────────

    /** The green page is up (white clock and battery; the volume keys count). */
    public boolean counting() { return root != null && !picking(); }

    /** At 0, before Start. */
    private boolean locked() { return count <= 0 && !started; }

    /** The volume keys count now; before Start they change the volume as usual. */
    public boolean takesKeys() { return counting() && !locked(); }

    private boolean picking() { return list != null && list.getVisibility() == View.VISIBLE; }

    @Nullable
    private String chosenId() {
        List<String> recent = Chosen.recent(requireContext());
        return recent.isEmpty() ? null : recent.get(0);
    }

    private void bars() {
        if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).paintBars();
    }

    private void showList(boolean slide) {
        if (root == null) return;
        listAt = System.currentTimeMillis();
        page.setVisibility(View.INVISIBLE);
        list.setVisibility(View.VISIBLE);
        root.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.d_ground));
        picker.reset();
        picker.load(chosenId());
        if (slide) Motion.slideIn(list, 1);
        else Motion.appear(list);
        bars();
    }

    private void showPage(boolean slide) {
        if (root == null || page.getVisibility() == View.VISIBLE) return;
        picker.hideKeyboard();
        list.setVisibility(View.GONE);
        page.setVisibility(View.VISIBLE);
        root.setBackgroundResource(R.drawable.bg_d_tasbih);
        if (slide) Motion.slideIn(page, 1);
        else Motion.appear(page);
        bars();
    }

    /** Tapped in the list. */
    private void choose(@NonNull dto.RecitationDto r) {
        Chosen.set(requireContext(), r.id);
        decided = true;                                  // just chosen: nothing to remind of
        ready = false;
        rec = null;                                      // read its own count, even for the same one
        list.setVisibility(View.GONE);
        reload();
    }

    private void decide(@NonNull String title) {
        if (picking()) return;                           // looking for another one
        Chosen.Open how = decided ? Chosen.Open.COUNT
                : Chosen.open(true, Chosen.gap(requireContext()), count);
        decided = true;
        if (how == Chosen.Open.LIST) {
            showList(false);
            return;
        }
        showPage(false);
        if (how == Chosen.Open.REMIND) remind(title);
    }

    /** "You are going to recite …", after being away for a while. */
    private void remind(@NonNull String title) {
        if (asking != null || !isResumed()) return;
        asking = KasratDialog.with(requireContext()).icon(R.drawable.ic_d_tasbih)
                .title(getString(R.string.t_remind, title))
                .body(count > 0 ? getString(R.string.t_remind_count, Numbers.format(count)) : getString(R.string.t_remind_sub))
                .primary(count > 0 ? R.string.t_go_on : R.string.t_begin, d -> {
                    d.dismiss();
                    if (locked()) start();                   // it said "Start" already
                })
                .secondary(R.string.t_choose_other, this::change)
                .onDismiss(() -> {
                    asking = null;
                    if (isAdded() && !picking()) Chosen.touch(requireContext());
                }).show();
    }

    private void change() {
        if (root == null || !isAdded() || saving) return;
        Haptics.tick(requireContext());
        if (count <= 0 || rec == null) {
            showList(true);
            return;
        }
        KasratDialog.with(requireContext()).title(getString(R.string.t_unsaved, Numbers.format(count)))
                .body(R.string.t_unsaved_change)
                .primary(R.string.t_save_first, d -> {
                    d.dismiss();
                    save(() -> showList(true));
                })
                .secondary(R.string.t_keep, () -> showList(true)).show();
    }

    /** "Back" on this tab. False: nothing to do here, go to Home. */
    public boolean back(@NonNull Runnable home) {
        if (root == null || !isAdded()) return false;
        if (picking()) {
            if (picker.back()) return true;
            if (rec == null || !ready) return false;
            showPage(true);                              // changed their mind
            return true;
        }
        if (count <= 0 || saving || !ready) return false;
        KasratDialog.with(requireContext()).title(getString(R.string.t_unsaved, Numbers.format(count)))
                .body(R.string.t_unsaved_leave)
                .primary(R.string.t_save_now, d -> {
                    d.dismiss();
                    save(null);
                })
                .secondary(R.string.t_keep, home).show();
        return true;
    }

    private void breathe(boolean on) {
        if (breath != null) breath.cancel();
        breath = on && root != null ? Fx.breathe(root.findViewById(R.id.tasbih_glow), 0.3f, 1f) : null;
    }

    // ── Counting ────────────────────────────────────────────────────────────

    private void start() {
        if (root == null || !isAdded() || !ready || saving || !locked()) return;
        started = true;
        startedAt = SystemClock.uptimeMillis();
        Haptics.click(requireContext());
        render(false);
        Motion.appear(hint);
    }

    /** Also from the volume keys, so the phone can stay in a pocket. */
    public void tap() {
        if (root == null || !isAdded() || !counting() || !ready || saving) return;
        if (locked()) {
            Fx.pop(start);                                   // "this one first"
            return;
        }
        // The second half of a double tap on Start is not a count.
        if (count == 0 && SystemClock.uptimeMillis() - startedAt < 450) return;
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
        if (root == null || !isAdded() || !ready || saving || count <= 0) return;
        KasratDialog.with(requireContext()).title(R.string.d_start_again_title)
                .body(getString(R.string.d_start_again_body, Numbers.format(count)))
                .primary(R.string.d_start_again, d -> {
                    d.dismiss();
                    if (root == null || !isAdded()) return;
                    count = 0;
                    started = false;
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
        hint.setText(count == round ? getString(R.string.t_round_done) : count > round ? getString(R.string.d_round_total, Numbers.format(rounds), Numbers.format(count))
                : count > 0 ? getString(R.string.t_of, Numbers.format(round)) : getString(R.string.d_tap_to_count));
        boolean locked = locked();
        start.setVisibility(locked ? View.VISIBLE : View.GONE);
        start.setEnabled(ready && !saving);
        hint.setVisibility(locked ? View.GONE : View.VISIBLE);
        ring.setAlpha(locked ? 0.6f : 1f);
        tapArea.setContentDescription(locked ? getString(R.string.t_locked_cd)
                : getString(R.string.d_tasbih_cd, Numbers.format(shown), Numbers.format(round)));

        boolean can = ready && !saving && count > 0;
        undo.setEnabled(can);
        save.setEnabled(can);
        done.setVisibility(count > 0 ? View.VISIBLE : View.INVISIBLE);
        if (count > 0) {
            save.setText(getString(Chosen.isDarood(rec) ? R.string.d_save_count : R.string.d_save_count_any, Numbers.format(count)));
        }
        root.findViewById(R.id.for_khatm).setVisibility(khatm == null ? View.GONE : View.VISIBLE);
        if (khatm != null) {
            ((TextView) root.findViewById(R.id.for_khatm_text)).setText(getString(R.string.k_for_chip, khatm.title));
        }
    }

    // ── Options ─────────────────────────────────────────────────────────────

    private void options() {
        if (!ready || saving || rec == null) return;
        Haptics.tick(requireContext());
        String id = rec.id;
        ChoiceSheet sheet = ChoiceSheet.with(requireContext()).title(R.string.t_options)
                .option(R.drawable.ic_d_tasbih, getString(R.string.t_round),
                        getString(R.string.t_round_now, Numbers.format(round)), false, this::chooseRound)
                .option(R.drawable.ic_d_book, getString(R.string.t_read), getString(R.string.t_read_sub), false, () -> {
                    if (isAdded()) startActivity(RecitationDetailActivity.intent(requireContext(), id));
                });
        if (count > 0) {
            sheet.option(R.drawable.ic_d_again, getString(R.string.d_start_again),
                    getString(R.string.t_again_sub), false, this::askStartAgain);
        }
        sheet.show();
    }

    private void chooseRound() {
        if (root == null || !isAdded() || !ready || saving) return;
        ChoiceSheet sheet = ChoiceSheet.with(requireContext()).title(R.string.t_round);
        boolean usual = false;
        for (int n : new int[]{33, 100, 1000}) {
            usual |= n == round;
            sheet.option(0, Numbers.format(n), null, n == round, () -> setRound(n));
        }
        sheet.option(0, getString(R.string.t_other_number), usual ? null : Numbers.format(round), !usual, this::askRound);
        sheet.show();
    }

    private void setRound(int n) {
        if (root == null || !isAdded() || !ready || saving) return;
        round = Math.max(1, Math.min(MAX_ROUND, n));
        keep();
        render(false);
    }

    private void askRound() {
        if (root == null || !isAdded() || !ready || saving) return;
        askNumber(this, R.string.t_round, round, this::setRound);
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

    /** {@code then}: instead of the "Saved" page. */
    private void save(@Nullable Runnable then) {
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
            started = false;
            if (root == null || !isAdded()) return;
            render(false);
            if (then != null) {
                Toast.makeText(app, getString(R.string.t_saved, Numbers.format(n)), Toast.LENGTH_SHORT).show();
                then.run();
                return;
            }
            startActivity(SavedActivity.intent(requireContext(), uuid, r.id, title, Chosen.isDarood(r), n, of,
                    k == null ? null : k.title));
        });
    }
}
