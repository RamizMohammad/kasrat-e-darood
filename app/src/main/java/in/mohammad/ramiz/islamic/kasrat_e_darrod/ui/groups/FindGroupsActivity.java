package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupAvatarView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.PopMenu;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.SimpleTextWatcher;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Groups that anyone can join: search by name or place, look, join; hide or report one. */
public final class FindGroupsActivity extends BaseActivity {
    private static final int PAGE = 20, TYPE_WAIT_MS = 350;

    private final List<dto.GroupDetail> groups = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private final Handler main = new Handler(Looper.getMainLooper());
    private String query = "";
    @Nullable private String next;
    @Nullable private Call<List<dto.GroupDetail>> running;
    private int hidden;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_find_groups);
        EdgeInsets.padTop(findViewById(R.id.bar));
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        RecyclerView list = findViewById(R.id.find_list);
        LinearLayoutManager lm = new LinearLayoutManager(this);
        list.setLayoutManager(lm);
        list.setAdapter(adapter);
        EdgeInsets.padBottom(list, true);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy > 0 && next != null && running == null && lm.findLastVisibleItemPosition() >= groups.size() - 4) load(next);
            }
        });
        findViewById(R.id.find_retry).setOnClickListener(v -> load(null));
        EditText search = findViewById(R.id.find_search);
        search.addTextChangedListener(new SimpleTextWatcher(t -> {
            String q = Groups.clean(t);
            if (q.equals(query)) return;
            query = q;
            main.removeCallbacksAndMessages(null);
            main.postDelayed(() -> load(null), TYPE_WAIT_MS);
        }));
        search.setOnEditorActionListener((v, id, e) -> {
            main.removeCallbacksAndMessages(null);
            load(null);
            v.clearFocus();
            WindowCompat.getInsetsController(getWindow(), v).hide(WindowInsetsCompat.Type.ime());
            return true;
        });
    }

    /** Also after coming back from a group: it may be joined, reported or hidden now. */
    @Override
    protected void onStart() {
        super.onStart();
        load(null);
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (running != null) running.cancel();
        super.onDestroy();
    }

    private void load(@Nullable String cursor) {
        if (running != null) running.cancel();
        Call<List<dto.GroupDetail>> call = ApiClient.get(this).findGroups(query.isEmpty() ? null : query, "active", cursor, PAGE);
        running = call;
        call.enqueue(new Callback<List<dto.GroupDetail>>() {
            @Override
            public void onResponse(@NonNull Call<List<dto.GroupDetail>> c, @NonNull Response<List<dto.GroupDetail>> r) {
                if (c != running || isFinishing()) return;
                running = null;
                if (!r.isSuccessful() || r.body() == null) {
                    failed(cursor, R.string.g_find_error);
                    return;
                }
                if (cursor == null) groups.clear();
                groups.addAll(r.body());
                next = r.headers().get("X-Next-Cursor");
                String h = r.headers().get("X-Hidden-Count");
                hidden = h != null && h.matches("[0-9]{1,6}") ? Integer.parseInt(h) : 0;
                refresh();
            }

            @Override
            public void onFailure(@NonNull Call<List<dto.GroupDetail>> c, @NonNull Throwable t) {
                if (c != running || isFinishing()) return;
                running = null;
                failed(cursor, R.string.g_find_offline);
            }
        });
    }

    private void refresh() {
        adapter.notifyDataSetChanged();
        state(groups.isEmpty() ? R.string.g_find_none : 0, true);
    }

    private void failed(@Nullable String cursor, int title) {
        if (groups.isEmpty()) state(title, false);
        else Snackbar.make(findViewById(R.id.root), title, Snackbar.LENGTH_LONG)
                .setAction(R.string.action_try_again, v -> load(cursor)).show();
    }

    private void state(int title, boolean none) {
        // With hidden groups the list still has its "Show the groups I hid" line on top of it.
        findViewById(R.id.find_state).setTranslationY(adapter.getItemCount() > 0 ? 64 * getResources().getDisplayMetrics().density : 0);
        findViewById(R.id.find_state).setVisibility(title == 0 ? View.GONE : View.VISIBLE);
        if (title == 0) return;
        ((TextView) findViewById(R.id.find_state_title)).setText(title);
        findViewById(R.id.find_state_text).setVisibility(none ? View.VISIBLE : View.GONE);
        findViewById(R.id.find_retry).setVisibility(none ? View.GONE : View.VISIBLE);
    }

    private void say(@NonNull CharSequence text) { Snackbar.make(findViewById(R.id.root), text, Snackbar.LENGTH_LONG).show(); }

    // ── One group ───────────────────────────────────────────────────────────

    private void open(@NonNull dto.GroupDetail g) {
        startActivity("member".equals(g.viewerStatus) ? GroupActivity.intent(this, g.id) : JoinPreviewActivity.intentPublic(this, g));
    }

    private void join(@NonNull dto.GroupDetail g, @NonNull View button) {
        button.setEnabled(false);
        ApiClient.get(this).joinPublicGroup(g.id).enqueue(new Callback<dto.JoinResult>() {
            @Override
            public void onResponse(@NonNull Call<dto.JoinResult> c, @NonNull Response<dto.JoinResult> r) {
                if (isFinishing()) return;
                if (r.isSuccessful() && r.body() != null) {
                    Haptics.click(FindGroupsActivity.this);
                    boolean asked = "requested".equals(r.body().status);
                    g.viewerStatus = asked ? "requested" : "member";
                    if (!asked) startActivity(GroupActivity.intent(FindGroupsActivity.this, g.id));
                } else {
                    Haptics.reject(FindGroupsActivity.this);
                    say(Groups.error(FindGroupsActivity.this, r));
                }
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onFailure(@NonNull Call<dto.JoinResult> c, @NonNull Throwable t) {
                if (isFinishing()) return;
                adapter.notifyDataSetChanged();
                say(getString(R.string.error_network));
            }
        });
    }

    private void change(@NonNull Call<dto.OkResponse> call, @NonNull Runnable done) {
        call.enqueue(new Callback<dto.OkResponse>() {
            @Override
            public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) {
                if (isFinishing()) return;
                if (r.isSuccessful()) done.run();
                else say(getString(R.string.g_find_error));
            }

            @Override
            public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) {
                if (!isFinishing()) say(getString(R.string.error_network));
            }
        });
    }

    private void hide(@NonNull dto.GroupDetail g) {
        change(ApiClient.get(this).hide(new dto.HideRequest("group", g.id)), () -> {
            if (groups.remove(g)) hidden++;
            refresh();
            say(getString(R.string.g_hidden, g.name));
        });
    }

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int GROUP = 0, HIDDEN = 1;

        /** The way back to hidden groups comes last, once everything is shown. */
        @Override public int getItemCount() { return groups.size() + (hidden > 0 && next == null && query.isEmpty() ? 1 : 0); }

        @Override public int getItemViewType(int p) { return p < groups.size() ? GROUP : HIDDEN; }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecyclerView.ViewHolder(LayoutInflater.from(parent.getContext()).inflate(
                    type == GROUP ? R.layout.item_find_group : R.layout.item_d_row, parent, false)) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {
            View v = h.itemView;
            FindGroupsActivity a = FindGroupsActivity.this;
            if (getItemViewType(p) == HIDDEN) {
                ((TextView) v.findViewById(R.id.row_name)).setText(R.string.g_show_hidden);
                v.setOnClickListener(x -> change(ApiClient.get(a).showAgain("group"), () -> load(null)));
                return;
            }
            dto.GroupDetail g = groups.get(p);
            ((GroupAvatarView) v.findViewById(R.id.fg_badge)).setGroup(g.avatar, g.id, g.name);
            ((TextView) v.findViewById(R.id.fg_name)).setText(g.name);
            String people = Groups.members(a, g.memberCount);
            ((TextView) v.findViewById(R.id.fg_meta)).setText(g.description == null || g.description.isEmpty()
                    ? people : people + " · " + g.description);
            v.setOnClickListener(x -> open(g));

            MaterialButton b = v.findViewById(R.id.fg_join);
            boolean in = "member".equals(g.viewerStatus), asked = "requested".equals(g.viewerStatus);
            boolean can = !in && !asked && !g.full;
            b.setText(in ? R.string.g_joined : asked ? R.string.g_asked : g.full ? R.string.g_full : R.string.g_join);
            b.setEnabled(can);
            b.setTextColor(ContextCompat.getColor(a, can ? R.color.d_on_teal : R.color.d_text2));
            b.setBackgroundTintList(ColorStateList.valueOf(can ? ContextCompat.getColor(a, R.color.d_teal) : Color.TRANSPARENT));
            b.setContentDescription(can ? getString(R.string.g_join_cd, g.name) : b.getText());
            b.setOnClickListener(x -> join(g, x));
            View more = v.findViewById(R.id.fg_more);
            more.setVisibility(in ? View.INVISIBLE : View.VISIBLE);
            more.setContentDescription(getString(R.string.g_more_cd, g.name));
            more.setOnClickListener(x -> PopMenu.at(x)
                    .item(R.drawable.ic_d_eye_off, R.string.g_hide, () -> hide(g))
                    .danger(R.drawable.ic_d_flag, R.string.rp_title, () -> startActivity(ReportActivity.intent(a, "group", g.id, g.name)))
                    .show());
        }
    }
}
