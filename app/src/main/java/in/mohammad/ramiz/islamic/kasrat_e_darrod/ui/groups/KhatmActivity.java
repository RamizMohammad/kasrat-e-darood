package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.snackbar.Snackbar;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.util.Locale;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Chosen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.ForKhatm;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.ApiCache;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Cached;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupLook;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.PopMenu;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.AddCountActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** One shared khatm: how far it is, count for it, send its link, who recited. */
public final class KhatmActivity extends BaseActivity implements OfflineStore.Listener {
    private static final String CODE = "code";

    @NonNull
    public static Intent intent(@NonNull Context ctx, @NonNull String code) {
        return new Intent(ctx, KhatmActivity.class).putExtra(CODE, code.toUpperCase(Locale.ROOT));
    }

    private String code;
    private SwipeRefreshLayout refresh;
    @Nullable private dto.KhatmDetail khatm;
    private long waiting = -1;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        code = getIntent().getStringExtra(CODE);
        if (code == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_khatm);
        GroupLook.hero(findViewById(R.id.khatm_hero), ContextCompat.getColor(this, R.color.d_teal));
        GroupLook.lightBars(this, false);
        EdgeInsets.padTop(findViewById(R.id.bar));
        EdgeInsets.padBottom(findViewById(R.id.khatm_scroll), false);
        ((BeadRowView) findViewById(R.id.khatm_beads)).setColors(ContextCompat.getColor(this, R.color.d_gold),
                ContextCompat.getColor(this, R.color.d_group_bead_off));
        refresh = findViewById(R.id.khatm_refresh);
        refresh.setColorSchemeColors(ContextCompat.getColor(this, R.color.d_accent));
        refresh.setProgressBackgroundColorSchemeColor(ContextCompat.getColor(this, R.color.d_fill));
        refresh.setOnRefreshListener(() -> load(true));
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.khatm_retry).setOnClickListener(v -> load(true));
        findViewById(R.id.khatm_count).setOnClickListener(v -> count());
        findViewById(R.id.khatm_add).setOnClickListener(v -> {
            if (khatm != null) startActivity(AddCountActivity.forKhatm(this, link(khatm)));
        });
        findViewById(R.id.khatm_send).setOnClickListener(v -> {
            if (khatm != null) Khatms.share(this, khatm);
        });
        findViewById(R.id.khatm_more).setOnClickListener(this::menu);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (code == null) return;
        OfflineStore.get(this).addListener(this);
        countWaiting();
        load(false);
    }

    @Override
    protected void onStop() {
        OfflineStore.get(this).removeListener(this);
        super.onStop();
    }

    /** Something was saved, or has reached the server. */
    @Override
    public void onWaiting(@NonNull OfflineStore.Waiting w) { countWaiting(); }

    private void countWaiting() {
        OfflineStore.get(this).waitingFor(code, n -> {
            if (isFinishing()) return;
            boolean arrived = waiting > n;
            waiting = n;
            if (khatm != null) mine(khatm);
            if (arrived) load(true);
            missed();
        });
    }

    private void missed() {
        long n = ForKhatm.takeMissed(this, code);
        if (n <= 0) return;
        TextView notice = findViewById(R.id.khatm_notice);
        notice.setText(getString(R.string.k_missed, Numbers.format(n)));
        Motion.show(notice);
    }

    private void load(boolean force) {
        Cached.load(this, this, Khatms.key(code), dto.KhatmDetail.class, Cached.FRESH_SHORT, force,
                () -> ApiClient.get(this).khatm(code), new Cached.Result<dto.KhatmDetail>() {
                    @Override public void onData(@NonNull dto.KhatmDetail k, boolean fromCache) { show(k); }

                    @Override
                    public void onError(boolean hadCache, boolean offline) {
                        if (!offline) check(hadCache);
                        else if (!hadCache) state(R.string.k_load_failed, true);
                    }

                    @Override public void onDone() { refresh.setRefreshing(false); }
                });
    }

    /** Refused: is it gone for good, or was it only the server? */
    private void check(boolean hadCache) {
        ApiClient.get(this).khatm(code).enqueue(new Callback<dto.KhatmDetail>() {
            @Override
            public void onResponse(@NonNull Call<dto.KhatmDetail> c, @NonNull Response<dto.KhatmDetail> r) {
                if (isFinishing()) return;
                if (r.isSuccessful() && r.body() != null) show(r.body());
                else if (r.code() == 404 || r.code() == 410) gone();
                else if (!hadCache) state(R.string.k_load_failed, true);
            }

            @Override
            public void onFailure(@NonNull Call<dto.KhatmDetail> c, @NonNull Throwable t) {
                if (!isFinishing() && !hadCache) state(R.string.k_load_failed, true);
            }
        });
    }

    private void gone() {
        ApiCache.remove(this, Khatms.key(code));
        state(R.string.k_missing, false);
    }

    private void state(int text, boolean retry) {
        khatm = null;
        findViewById(R.id.khatm_head).setVisibility(View.GONE);
        findViewById(R.id.khatm_body).setVisibility(View.GONE);
        findViewById(R.id.khatm_notice).setVisibility(View.GONE);
        findViewById(R.id.khatm_more).setVisibility(View.INVISIBLE);
        findViewById(R.id.khatm_state).setVisibility(View.VISIBLE);
        text(R.id.khatm_state_title, getString(text));
        findViewById(R.id.khatm_retry).setVisibility(retry ? View.VISIBLE : View.GONE);
    }

    // ── On screen ───────────────────────────────────────────────────────────

    private void show(@NonNull dto.KhatmDetail k) {
        boolean first = khatm == null;
        khatm = k;
        findViewById(R.id.khatm_state).setVisibility(View.GONE);
        findViewById(R.id.khatm_head).setVisibility(View.VISIBLE);
        findViewById(R.id.khatm_body).setVisibility(View.VISIBLE);
        findViewById(R.id.khatm_more).setVisibility(View.VISIBLE);
        text(R.id.khatm_by, k.isOwner ? getString(R.string.k_shared) : getString(R.string.k_by, person(k.ownerName)));
        text(R.id.khatm_title, k.title);
        text(R.id.khatm_rec, Khatms.recitation(this, k));
        text(R.id.khatm_note, k.note);
        findViewById(R.id.khatm_note).setVisibility(k.note == null || k.note.isEmpty() ? View.GONE : View.VISIBLE);
        text(R.id.khatm_total, Numbers.format(k.total));
        text(R.id.khatm_of, getString(R.string.g_of_goal, Numbers.format(k.target)));
        ((BeadRowView) findViewById(R.id.khatm_beads)).setProgress(k.total, k.target);

        boolean open = k.isOpen();
        LocalDate end = Khatms.day(k.endsOn);
        String when = !open ? getString(R.string.k_ended) : Khatms.today().equals(end) ? getString(R.string.k_ends_today)
                : getString(R.string.k_ends, Khatms.dayText(this, end));
        text(R.id.khatm_when, Groups.members(this, k.people) + ". " + when);
        View notice = findViewById(R.id.khatm_notice);
        if (k.completedAt != null && notice.getVisibility() != View.VISIBLE) {       // "came too late" stays
            text(R.id.khatm_notice, getString(open ? R.string.k_complete : R.string.k_complete_over));
            notice.setVisibility(View.VISIBLE);
        }
        findViewById(R.id.khatm_count).setVisibility(open ? View.VISIBLE : View.GONE);
        findViewById(R.id.khatm_add).setVisibility(open ? View.VISIBLE : View.GONE);
        mine(k);

        LinearLayout who = findViewById(R.id.khatm_who);
        who.removeAllViews();
        if (k.who != null) for (dto.KhatmPerson p : k.who) who.addView(row(who, k, p));
        boolean nobody = who.getChildCount() == 0;
        text(R.id.khatm_who_title, getString(nobody ? R.string.k_nobody : R.string.k_who));
        findViewById(R.id.khatm_seen).setVisibility(nobody ? View.GONE : View.VISIBLE);
        if (first) Motion.enterStack(findViewById(R.id.khatm_body));
    }

    private void text(int id, @Nullable CharSequence t) { ((TextView) findViewById(id)).setText(t); }

    /** The server's "A member" is someone who hides their name: say it in this language. */
    @NonNull
    private String person(@Nullable String name) {
        return name == null || "A member".equals(name) ? getString(R.string.ranks_hidden_name) : name;
    }

    private void mine(@NonNull dto.KhatmDetail k) {
        findViewById(R.id.khatm_mine).setVisibility(k.myTotal > 0 || waiting > 0 ? View.VISIBLE : View.GONE);
        text(R.id.khatm_mine, waiting > 0 ? getString(R.string.k_mine_waiting, Numbers.format(k.myTotal), Numbers.format(waiting))
                : getString(R.string.k_mine, Numbers.format(k.myTotal)));
    }

    @NonNull
    private View row(@NonNull ViewGroup parent, @NonNull dto.KhatmDetail k, @NonNull dto.KhatmPerson p) {
        View v = LayoutInflater.from(this).inflate(R.layout.item_khatm_person, parent, false);
        String name = p.isMe ? getString(R.string.k_you) : person(p.name);
        ((TextView) v.findViewById(R.id.kp_name)).setText(name);
        v.findViewById(R.id.kp_sub).setVisibility(p.guest ? View.VISIBLE : View.GONE);
        ((TextView) v.findViewById(R.id.kp_total)).setText(Numbers.format(p.total));
        View more = v.findViewById(R.id.kp_more);
        more.setVisibility(k.isOwner || p.isMe ? View.VISIBLE : View.GONE);
        more.setContentDescription(getString(R.string.g_more_cd, name));
        more.setOnClickListener(x -> PopMenu.at(x).danger(R.drawable.ic_d_trash,
                p.isMe ? R.string.k_remove_mine : R.string.k_remove, () -> askRemove(p, name)).show());
        return v;
    }

    // ── Counting ────────────────────────────────────────────────────────────

    @NonNull
    private static ForKhatm link(@NonNull dto.Khatm k) { return new ForKhatm(k.code, k.title, k.recitationId); }

    private void count() {
        if (khatm == null) return;
        Haptics.click(this);
        Chosen.set(this, khatm.recitationId);
        ForKhatm.set(this, link(khatm), khatm.endsOn);
        startActivity(MainActivity.tab(this, MainActivity.TAB_TASBIH));
    }

    // ── What else ───────────────────────────────────────────────────────────

    private void menu(@NonNull View anchor) {
        dto.KhatmDetail k = khatm;
        if (k == null || busy) return;
        PopMenu m = PopMenu.at(anchor);
        if (!k.isOwner) {
            m.item(R.drawable.ic_d_eye_off, R.string.k_hide,
                            () -> run(ApiClient.get(this).hide(new dto.HideRequest("khatm", k.id)), this::finish))
                    .danger(R.drawable.ic_d_flag, R.string.rp_title,
                            () -> startActivity(ReportActivity.intent(this, "khatm", k.id, k.title)))
                    .show();
            return;
        }
        m.item(R.drawable.ic_d_pencil, R.string.k_edit, () -> startActivity(StartKhatmActivity.change(this, k)));
        if (k.isOpen()) {
            m.item(R.drawable.ic_d_stop, R.string.k_close, () -> KasratDialog.with(this).title(R.string.k_close)
                    .body(R.string.k_close_body).primary(R.string.k_close, d -> {
                        d.dismiss();
                        closed(true);
                    }).secondary(R.string.cancel, null).show());
        } else if ("closed".equals(k.state) && Khatms.daysLeft(k.endsOn) >= 0) {
            m.item(R.drawable.ic_d_again, R.string.k_reopen, () -> closed(false));
        }
        m.danger(R.drawable.ic_d_trash, R.string.k_delete, () -> KasratDialog.with(this).title(R.string.k_delete_title)
                .body(R.string.k_delete_body).danger().primary(R.string.k_delete, d -> {
                    d.dismiss();
                    run(ApiClient.get(this).deleteKhatm(code), () -> {
                        ApiCache.remove(this, Khatms.key(code));
                        finish();
                    });
                }).secondary(R.string.cancel, null).show());
        m.show();
    }

    private void closed(boolean on) {
        JsonObject b = new JsonObject();
        b.addProperty("closed", on);
        run(ApiClient.get(this).updateKhatm(code, b), () -> load(true));
    }

    private void askRemove(@NonNull dto.KhatmPerson p, @NonNull String name) {
        String less = getString(R.string.k_remove_body, Numbers.format(p.total));
        int label = p.isMe ? R.string.k_remove_mine : R.string.k_remove;
        KasratDialog.with(this).title(label).body(p.isMe ? less : getString(R.string.k_remove_title, name) + " " + less)
                .danger().primary(label, d -> {
                    d.dismiss();
                    run(ApiClient.get(this).removeFromKhatm(code, p.entryId), () -> load(true));
                }).secondary(R.string.cancel, null).show();
    }

    private <T> void run(@NonNull Call<T> call, @NonNull Runnable done) {
        if (busy) return;
        busy = true;
        call.enqueue(new Callback<T>() {
            @Override
            public void onResponse(@NonNull Call<T> c, @NonNull Response<T> r) {
                busy = false;
                if (isFinishing()) return;
                if (r.isSuccessful()) {
                    Haptics.click(KhatmActivity.this);
                    done.run();
                } else if (r.code() == 410) {
                    gone();
                } else {
                    Haptics.reject(KhatmActivity.this);
                    say(Khatms.error(KhatmActivity.this, r));
                }
            }

            @Override
            public void onFailure(@NonNull Call<T> c, @NonNull Throwable t) {
                busy = false;
                if (!isFinishing()) say(getString(R.string.error_network));
            }
        });
    }

    private void say(@NonNull String text) { Snackbar.make(findViewById(R.id.root), text, Snackbar.LENGTH_LONG).show(); }
}
