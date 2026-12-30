package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Chosen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.RecitationStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.SimpleTextWatcher;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Favourites;

/**
 * The darood list (view_darood_picker): search, filters, one line each, tap to choose.
 *
 * The library holds a few hundred recitations (all surahs, azkar…), so the first filter keeps it
 * short: the ones used lately and every darood. The others are Favourites and a filter per group
 * of the library. Searching looks through everything.
 */
final class DaroodPicker implements RecitationStore.Callback {
    private static final String FIRST = "", FAVOURITES = "\u0000favourites";

    private static final class Row {
        @NonNull final String text;
        @Nullable final dto.RecitationDto rec;
        final boolean add;

        Row(@NonNull String text, @Nullable dto.RecitationDto rec, boolean add) {
            this.text = text;
            this.rec = rec;
            this.add = add;
        }

        boolean head() { return rec == null && !add; }
    }

    private final View root;
    private final Context ctx;
    private final Consumer<dto.RecitationDto> picked;
    private final List<Row> rows = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private final RecyclerView list;
    private final EditText search;
    private final LinearLayout filters;
    private final View top, line, progress, state;
    /** Group (its English name) → its name in the app's language. */
    private final Map<String, String> groupNames = new HashMap<>();
    private final String lang;
    private List<dto.RecitationDto> all = new ArrayList<>();
    @NonNull private String filter = FIRST;
    @Nullable private String now;
    @Nullable private Runnable addNew;
    private boolean closed, lifted;

    DaroodPicker(@NonNull View root, @NonNull Consumer<dto.RecitationDto> picked) {
        this.root = root;
        this.picked = picked;
        ctx = root.getContext();
        lang = new AppPrefs(ctx).lang();
        list = root.findViewById(R.id.choose_list);
        list.setLayoutManager(new LinearLayoutManager(ctx));
        list.setAdapter(adapter);
        top = root.findViewById(R.id.choose_top);
        line = root.findViewById(R.id.choose_line);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView v, int dx, int dy) { lift(); }
        });
        search = root.findViewById(R.id.choose_search);
        search.addTextChangedListener(new SimpleTextWatcher(t -> build()));
        filters = root.findViewById(R.id.choose_filters);
        progress = root.findViewById(R.id.choose_progress);
        state = root.findViewById(R.id.choose_state);
        root.findViewById(R.id.choose_state_action).setOnClickListener(v -> {
            state.setVisibility(View.GONE);
            progress.setVisibility(View.VISIBLE);
            RecitationStore.get(ctx).refresh(this);
        });
    }

    /** {@code now}: gets a tick. */
    void load(@Nullable String now) {
        this.now = now;
        if (all.isEmpty()) progress.setVisibility(View.VISIBLE);
        RecitationStore.get(ctx).load(this);
    }

    void refresh() { RecitationStore.get(ctx).refresh(this); }

    /** The screen is gone: a late answer draws nothing. */
    void close() { closed = true; }

    /** A last line that adds to the library, for its managers. */
    void canAdd(@NonNull Runnable open) {
        addNew = open;
        build();
    }

    @NonNull String filter() { return filter; }

    void filter(@NonNull String to) {
        filter = to;
        build();
    }

    /** "Back": out of the search, then to the first filter. False when there is nothing to undo here. */
    boolean back() {
        if (search.length() > 0) {
            search.setText("");
            hideKeyboard();
            return true;
        }
        if (filter.equals(FIRST)) return false;
        choose(FIRST);
        return true;
    }

    /** The search and the filters stand above the list: a line and a shadow once rows go under them. */
    private void lift() {
        boolean under = list.canScrollVertically(-1);
        if (lifted == under) return;
        lifted = under;
        top.animate().translationZ(under ? 6 * root.getResources().getDisplayMetrics().density : 0).setDuration(160).start();
        line.animate().alpha(under ? 1f : 0f).setDuration(160).start();
    }

    /** Empty search, first filter, from the top. */
    void reset() {
        filter = FIRST;
        if (search.length() > 0) search.setText("");
        else build();
        list.scrollToPosition(0);
    }

    void hideKeyboard() {
        InputMethodManager imm = ctx.getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
    }

    // ── The library ─────────────────────────────────────────────────────────

    @Override
    public void onList(@NonNull List<dto.RecitationDto> fresh, boolean fromCache) {
        if (closed) return;
        boolean first = all.isEmpty();
        all = new ArrayList<>(fresh);
        progress.setVisibility(View.GONE);
        build();
        if (first && !rows.isEmpty()) Motion.enterList(list);
    }

    @Override
    public void onError(boolean offline) {
        if (closed) return;
        progress.setVisibility(View.GONE);
        if (!all.isEmpty()) return;                      // the saved list stays
        show(offline ? R.string.recite_offline_title : R.string.recite_error_title, R.string.recite_error_hint, true);
    }

    private void show(int title, int text, boolean retry) {
        ((TextView) root.findViewById(R.id.choose_state_title)).setText(title);
        ((TextView) root.findViewById(R.id.choose_state_text)).setText(text);
        root.findViewById(R.id.choose_state_action).setVisibility(retry ? View.VISIBLE : View.GONE);
        state.setVisibility(View.VISIBLE);
    }

    // ── What the list shows ─────────────────────────────────────────────────

    private void build() {
        Map<String, Integer> groups = new LinkedHashMap<>();
        for (dto.RecitationDto r : all) {
            if (r.category == null || r.category.isEmpty()) continue;
            groups.merge(r.category, 1, Integer::sum);
            groupNames.put(r.category, RecitationStore.category(r, lang));
        }
        Set<String> liked = new Favourites(ctx).all();
        boolean anyLiked = false;
        for (dto.RecitationDto r : all) anyLiked |= liked.contains(r.id);
        if (!all.isEmpty() && (filter.equals(FAVOURITES) ? !anyLiked : !filter.equals(FIRST) && !groups.containsKey(filter))) {
            filter = FIRST;
        }

        rows.clear();
        String q = String.valueOf(search.getText()).trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            for (dto.RecitationDto r : all) if (matches(r, q)) item(r);
        } else if (filter.equals(FAVOURITES)) {
            for (dto.RecitationDto r : all) if (liked.contains(r.id)) item(r);
        } else if (!filter.equals(FIRST)) {
            for (dto.RecitationDto r : all) if (filter.equals(r.category)) item(r);
        } else {
            firstPage();
        }
        adapter.notifyDataSetChanged();
        list.post(this::lift);
        bar(groups, anyLiked, q.isEmpty());
        if (all.isEmpty()) return;
        if (rows.isEmpty()) show(R.string.d_nothing, R.string.d_nothing_sub, false);
        else state.setVisibility(View.GONE);
    }

    private void firstPage() {
        Set<String> shown = new HashSet<>();
        for (String id : Chosen.recent(ctx)) {
            for (dto.RecitationDto r : all) {
                if (!id.equals(r.id)) continue;
                if (shown.isEmpty()) head(ctx.getString(R.string.d_recent));
                item(r);
                shown.add(id);
            }
        }
        boolean headed = false;
        for (dto.RecitationDto r : all) {
            // Without a group it would otherwise be found only by searching.
            boolean here = isDaroodGroup(r.category) || r.category == null || r.category.isEmpty();
            if (!here || shown.contains(r.id)) continue;
            if (!headed) head(ctx.getString(R.string.f_all_darood));
            headed = true;
            item(r);
        }
        if (addNew != null) rows.add(new Row(ctx.getString(R.string.d_add_new), null, true));
    }

    private static boolean isDaroodGroup(@Nullable String category) {
        return category != null && category.toLowerCase(Locale.ROOT).contains("darood");
    }

    private void head(@NonNull String text) { rows.add(new Row(text, null, false)); }

    private void item(@NonNull dto.RecitationDto r) { rows.add(new Row(RecitationStore.title(r, lang), r, false)); }

    private static boolean matches(@NonNull dto.RecitationDto r, @NonNull String q) {
        return has(r.englishName, q) || has(r.hindiName, q) || has(r.urduName, q) || has(r.arabicName, q)
                || has(r.transliteration, q) || has(r.translation, q) || has(r.category, q)
                || has(r.categoryHindi, q) || has(r.categoryUrdu, q);
    }

    private static boolean has(@Nullable String field, @NonNull String q) {
        return field != null && field.toLowerCase(Locale.ROOT).contains(q);
    }

    // ── Filters ─────────────────────────────────────────────────────────────

    /** Hidden while searching: a search looks through everything. */
    private void bar(@NonNull Map<String, Integer> groups, boolean favourites, boolean visible) {
        View scroll = root.findViewById(R.id.choose_filters_scroll);
        scroll.setVisibility(visible && !all.isEmpty() ? View.VISIBLE : View.GONE);
        List<String[]> want = new ArrayList<>();
        want.add(new String[]{FIRST, ctx.getString(R.string.f_darood)});
        if (favourites) want.add(new String[]{FAVOURITES, ctx.getString(R.string.d_favourites)});
        for (String g : groups.keySet()) if (!isDaroodGroup(g)) want.add(new String[]{g, groupNames.get(g)});
        if (filters.getChildCount() != want.size()) {
            filters.removeAllViews();
            for (int i = 0; i < want.size(); i++) {
                LayoutInflater.from(ctx).inflate(R.layout.item_d_filter, filters, true);
            }
        }
        for (int i = 0; i < want.size(); i++) {
            String key = want.get(i)[0], label = want.get(i)[1];
            TextView t = (TextView) filters.getChildAt(i);
            t.setText(label);
            t.setSelected(key.equals(filter));
            Integer size = groups.get(key);
            t.setContentDescription(size == null ? label : label + ", " + Numbers.format(size));
            t.setOnClickListener(v -> {
                if (key.equals(filter)) return;
                Haptics.tick(ctx);
                choose(key);
            });
        }
    }

    private void choose(@NonNull String key) {
        filter = key;
        build();
        list.scrollToPosition(0);
        Motion.swap(list);
        for (int i = 0; i < filters.getChildCount(); i++) {
            View t = filters.getChildAt(i);
            if (t.isSelected()) {
                HorizontalScrollView scroll = root.findViewById(R.id.choose_filters_scroll);
                scroll.smoothScrollTo(Math.max(0, t.getLeft() - (scroll.getWidth() - t.getWidth()) / 2), 0);
            }
        }
    }

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return rows.size(); }

        @Override public int getItemViewType(int position) { return rows.get(position).head() ? 0 : 1; }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecyclerView.ViewHolder(LayoutInflater.from(parent.getContext()).inflate(
                    type == 0 ? R.layout.item_d_head : R.layout.item_d_row, parent, false)) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int position) {
            Row row = rows.get(position);
            if (row.head()) {
                ((TextView) h.itemView).setText(row.text);
                return;
            }
            boolean chosen = row.rec != null && Objects.equals(row.rec.id, now);
            ((TextView) h.itemView.findViewById(R.id.row_name)).setText(row.text);
            ((ImageView) h.itemView.findViewById(R.id.row_icon)).setImageResource(chosen ? R.drawable.ic_d_check
                    : row.add ? R.drawable.ic_d_plus : R.drawable.ic_d_next);
            h.itemView.setBackgroundResource(chosen ? R.drawable.bg_d_soft_row : R.drawable.bg_d_row);
            h.itemView.setContentDescription(chosen ? ctx.getString(R.string.d_now_cd, row.text) : null);
            h.itemView.setOnClickListener(v -> {
                Haptics.tick(ctx);
                hideKeyboard();
                if (row.rec != null) picked.accept(row.rec);
                else if (addNew != null) addNew.run();
            });
        }
    }
}
