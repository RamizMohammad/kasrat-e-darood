package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Chosen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.RecitationStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.SimpleTextWatcher;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Favourites;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Darood and duas: one line each, tap to choose.
 *
 * The library holds a few hundred recitations (all surahs, azkar…), so the first page keeps it
 * short: the ones used lately, every darood, then a line per group ("Surah 114"). A group opens
 * on its own page; searching looks through everything.
 */
public final class ChooseDaroodActivity extends BaseActivity implements RecitationStore.Callback {
    private static final String EXTRA_PICK = "pick", EXTRA_NOW = "now", RESULT_ID = "id";
    private static final String FAVOURITES = "\u0000favourites";
    private static final Set<String> MANAGERS = Set.of("super_member", "super_admin");
    @Nullable private static Boolean canAdd;            // for this run of the app, once /auth/me answers

    /** From Home: the choice opens the tasbih. */
    @NonNull
    public static Intent open(@NonNull Context ctx) {
        return new Intent(ctx, ChooseDaroodActivity.class);
    }

    /** For a result: read it with {@link #picked}. */
    @NonNull
    public static Intent pick(@NonNull Context ctx, @Nullable String now) {
        return open(ctx).putExtra(EXTRA_PICK, true).putExtra(EXTRA_NOW, now);
    }

    @Nullable
    public static String picked(@NonNull ActivityResult r) {
        return r.getResultCode() == Activity.RESULT_OK && r.getData() != null
                ? r.getData().getStringExtra(RESULT_ID) : null;
    }

    private static final class Row {
        static final int HEAD = 0, ITEM = 1, GROUP = 2, ADD = 3;
        final int type;
        @NonNull final String text;
        @Nullable dto.RecitationDto rec;
        @Nullable String group;
        int size;

        Row(int type, @NonNull String text) {
            this.type = type;
            this.text = text;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private List<dto.RecitationDto> all = new ArrayList<>();
    private RecyclerView list;
    private EditText search;
    private View progress, state;
    private String lang;
    @Nullable private String now, group;

    private final OnBackPressedCallback leaveGroup = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() { openGroup(null); }
    };

    private final ActivityResultLauncher<Intent> add = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() == RESULT_OK) RecitationStore.get(this).refresh(this);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_choose_darood);
        EdgeInsets.padTop(findViewById(R.id.bar));
        lang = new AppPrefs(this).lang();
        now = getIntent().getStringExtra(EXTRA_NOW);
        if (now == null && !getIntent().getBooleanExtra(EXTRA_PICK, false)) {
            List<String> recent = Chosen.recent(this);
            now = recent.isEmpty() ? null : recent.get(0);
        }
        if (savedInstanceState != null) group = savedInstanceState.getString("group");

        findViewById(R.id.btn_back).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        getOnBackPressedDispatcher().addCallback(this, leaveGroup);
        list = findViewById(R.id.choose_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        EdgeInsets.padBottom(list, true);
        progress = findViewById(R.id.choose_progress);
        state = findViewById(R.id.choose_state);
        search = findViewById(R.id.choose_search);
        search.addTextChangedListener(new SimpleTextWatcher(t -> build()));
        findViewById(R.id.choose_state_action).setOnClickListener(v -> {
            state.setVisibility(View.GONE);
            progress.setVisibility(View.VISIBLE);
            RecitationStore.get(this).refresh(this);
        });
        title();
        progress.setVisibility(View.VISIBLE);
        RecitationStore.get(this).load(this);
        checkRole();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("group", group);
    }

    // ── The library ─────────────────────────────────────────────────────────

    @Override
    public void onList(@NonNull List<dto.RecitationDto> fresh, boolean fromCache) {
        if (isFinishing()) return;
        boolean first = all.isEmpty();
        all = new ArrayList<>(fresh);
        progress.setVisibility(View.GONE);
        build();
        if (first && !rows.isEmpty()) Motion.enterList(list);
    }

    @Override
    public void onError(boolean offline) {
        if (isFinishing()) return;
        progress.setVisibility(View.GONE);
        if (!all.isEmpty()) return;                      // the saved list stays
        show(offline ? R.string.recite_offline_title : R.string.recite_error_title, R.string.recite_error_hint, true);
    }

    private void show(int title, int text, boolean retry) {
        ((TextView) findViewById(R.id.choose_state_title)).setText(title);
        ((TextView) findViewById(R.id.choose_state_text)).setText(text);
        ((MaterialButton) findViewById(R.id.choose_state_action)).setVisibility(retry ? View.VISIBLE : View.GONE);
        state.setVisibility(View.VISIBLE);
    }

    // ── What the list shows ─────────────────────────────────────────────────

    private void build() {
        rows.clear();
        String q = String.valueOf(search.getText()).trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            for (dto.RecitationDto r : all) if (matches(r, q)) item(r);
        } else if (group != null) {
            Set<String> favourites = FAVOURITES.equals(group) ? new Favourites(this).all() : null;
            for (dto.RecitationDto r : all) {
                if (favourites != null ? favourites.contains(r.id) : group.equals(r.category)) item(r);
            }
        } else {
            firstPage();
        }
        adapter.notifyDataSetChanged();
        if (all.isEmpty()) return;
        if (rows.isEmpty()) show(R.string.d_nothing, R.string.d_nothing_sub, false);
        else state.setVisibility(View.GONE);
    }

    private void firstPage() {
        Set<String> shown = new HashSet<>();
        List<dto.RecitationDto> recent = new ArrayList<>();
        for (String id : Chosen.recent(this)) {
            for (dto.RecitationDto r : all) if (id.equals(r.id)) recent.add(r);
        }
        if (!recent.isEmpty()) {
            rows.add(new Row(Row.HEAD, getString(R.string.d_recent)));
            for (dto.RecitationDto r : recent) {
                item(r);
                shown.add(r.id);
            }
        }

        Map<String, Integer> groups = new LinkedHashMap<>();
        String daroodGroup = null;
        for (dto.RecitationDto r : all) {
            if (r.category == null || r.category.isEmpty()) continue;
            groups.merge(r.category, 1, Integer::sum);
            if (r.category.toLowerCase(Locale.ROOT).contains("darood")) daroodGroup = r.category;
        }
        if (daroodGroup != null) {
            groups.remove(daroodGroup);
            int head = rows.size();
            for (dto.RecitationDto r : all) {
                if (daroodGroup.equals(r.category) && !shown.contains(r.id)) item(r);
            }
            if (rows.size() > head) rows.add(head, new Row(Row.HEAD, daroodGroup));
        }

        int liked = 0;
        Set<String> favourites = new Favourites(this).all();
        for (dto.RecitationDto r : all) if (favourites.contains(r.id)) liked++;
        if (liked > 0 || !groups.isEmpty()) rows.add(new Row(Row.HEAD, getString(R.string.d_more)));
        if (liked > 0) group(getString(R.string.d_favourites), FAVOURITES, liked);
        for (Map.Entry<String, Integer> g : groups.entrySet()) group(g.getKey(), g.getKey(), g.getValue());
        // Anything without a group would otherwise be found only by searching.
        for (dto.RecitationDto r : all) {
            if ((r.category == null || r.category.isEmpty()) && !shown.contains(r.id)) item(r);
        }
        if (Boolean.TRUE.equals(canAdd)) rows.add(new Row(Row.ADD, getString(R.string.d_add_new)));
    }

    private void item(@NonNull dto.RecitationDto r) {
        Row row = new Row(Row.ITEM, RecitationStore.title(r, lang));
        row.rec = r;
        rows.add(row);
    }

    private void group(@NonNull String title, @NonNull String value, int size) {
        Row row = new Row(Row.GROUP, title);
        row.group = value;
        row.size = size;
        rows.add(row);
    }

    private static boolean matches(@NonNull dto.RecitationDto r, @NonNull String q) {
        return has(r.englishName, q) || has(r.urduName, q) || has(r.arabicName, q)
                || has(r.transliteration, q) || has(r.translation, q) || has(r.category, q);
    }

    private static boolean has(@Nullable String field, @NonNull String q) {
        return field != null && field.toLowerCase(Locale.ROOT).contains(q);
    }

    private void openGroup(@Nullable String value) {
        group = value;
        if (search.length() > 0) search.setText("");     // builds the list too
        else build();
        title();
        list.scrollToPosition(0);
        Motion.slideIn(list, value == null ? -1 : 1);
    }

    private void title() {
        leaveGroup.setEnabled(group != null);
        ((TextView) findViewById(R.id.choose_title)).setText(group == null ? getString(R.string.d_tile_darood)
                : FAVOURITES.equals(group) ? getString(R.string.d_favourites) : group);
    }

    // ── Choosing ────────────────────────────────────────────────────────────

    private void choose(@NonNull dto.RecitationDto r) {
        Haptics.tick(this);
        if (getIntent().getBooleanExtra(EXTRA_PICK, false)) {
            setResult(RESULT_OK, new Intent().putExtra(RESULT_ID, r.id));
        } else {
            Chosen.set(this, r.id);
            startActivity(MainActivity.tab(this, MainActivity.TAB_TASBIH));
        }
        finish();
    }

    /** Adding to the library is for its managers (the server checks too). */
    private void checkRole() {
        if (canAdd != null) return;
        ApiClient.get(this).me().enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> call, @NonNull Response<dto.UserDto> r) {
                if (!r.isSuccessful() || r.body() == null) return;
                canAdd = r.body().role != null && MANAGERS.contains(r.body().role);
                if (canAdd && !isFinishing()) build();
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> call, @NonNull Throwable t) { }
        });
    }

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return rows.size(); }

        @Override public int getItemViewType(int position) { return rows.get(position).type == Row.HEAD ? 0 : 1; }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecyclerView.ViewHolder(LayoutInflater.from(parent.getContext()).inflate(
                    type == 0 ? R.layout.item_d_head : R.layout.item_d_row, parent, false)) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int position) {
            Row row = rows.get(position);
            if (row.type == Row.HEAD) {
                ((TextView) h.itemView).setText(row.text);
                return;
            }
            boolean chosen = row.rec != null && row.rec.id.equals(now);
            ((TextView) h.itemView.findViewById(R.id.row_name)).setText(row.text);
            TextView size = h.itemView.findViewById(R.id.row_count);
            size.setVisibility(row.type == Row.GROUP ? View.VISIBLE : View.GONE);
            size.setText(Numbers.format(row.size));
            ((ImageView) h.itemView.findViewById(R.id.row_icon)).setImageResource(chosen ? R.drawable.ic_d_check
                    : row.type == Row.ADD ? R.drawable.ic_d_plus : R.drawable.ic_d_next);
            h.itemView.setBackgroundResource(chosen ? R.drawable.bg_d_soft_row : R.drawable.bg_d_row);
            h.itemView.setContentDescription(chosen ? getString(R.string.d_now_cd, row.text) : null);
            h.itemView.setOnClickListener(v -> {
                if (row.rec != null) {
                    choose(row.rec);
                } else if (row.type == Row.GROUP) {
                    Haptics.tick(ChooseDaroodActivity.this);
                    openGroup(row.group);
                } else {
                    add.launch(new Intent(ChooseDaroodActivity.this, AddRecitationActivity.class));
                }
            });
        }
    }
}
