package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.snackbar.Snackbar;
import com.google.gson.reflect.TypeToken;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.LocalStats;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Cached;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Prefetch;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.SignInAsk;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.avatar.AvatarStudioActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.Restart;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.AuraAvatarView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.ChoiceSheet;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SettingRows;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.help.HelpActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.ChooseDaroodActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings.Languages;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings.SettingsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Me: my name and picture, days in a row with this week, three numbers, and the way to
 * everything that isn't a tab. The saved copy shows at once; counts still waiting on this
 * phone are added, as on Home.
 */
public class MeFragment extends Fragment implements MainActivity.NavSpaceAware {

    static final String PREFS = "kasrat_me";
    private static final String SINCE = "since:";

    @Nullable private View root;
    private SwipeRefreshLayout refresh;
    @Nullable private dto.MyStats stats;
    private int loading;

    private final ActivityResultLauncher<Intent> studio = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                String spec = result.getResultCode() != Activity.RESULT_OK || result.getData() == null ? null
                        : result.getData().getStringExtra(AvatarStudioActivity.EXTRA_SPEC);
                if (spec != null) EditMe.picture(requireContext(), spec, ok -> {
                    if (root == null) return;
                    if (ok) identity();
                    else Snackbar.make(root, R.string.onb_avatar_failed, Snackbar.LENGTH_LONG)
                            .setAnchorView(requireActivity().findViewById(R.id.bottom_bar)).show();
                });
            });

    public MeFragment() { super(R.layout.fragment_me); }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        root = view;
        EdgeInsets.padTop(view.findViewById(R.id.me_column));
        refresh = view.findViewById(R.id.me_refresh);
        refresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.d_accent));
        refresh.setProgressBackgroundColorSchemeColor(ContextCompat.getColor(requireContext(), R.color.d_fill));
        refresh.setOnRefreshListener(() -> load(true));
        view.findViewById(R.id.me_retry).setOnClickListener(v -> load(true));
        view.findViewById(R.id.me_hero).setOnClickListener(v -> editMe());
        if (getActivity() instanceof MainActivity) onNavSpace(((MainActivity) getActivity()).navSpace());
        week(null);
        if (savedInstanceState == null) Motion.enterStack(view.findViewById(R.id.me_column));
        Restart.scrollBack(view.findViewById(R.id.me_scroll));
    }

    @Override
    public void onNavSpace(int px) {
        if (root != null) root.findViewById(R.id.me_scroll).setPadding(0, 0, 0, px);
    }

    @Override
    public void onDestroyView() {
        root = null;
        super.onDestroyView();
    }

    @Override
    public void onResume() {
        super.onResume();
        identity();
        menu();                                      // the reminder's time and the language may have changed
        load(false);
    }

    // ── Loading ─────────────────────────────────────────────────────────────

    private void load(boolean force) {
        Context app = requireContext().getApplicationContext();
        if (Guest.on(app)) {
            OfflineStore.get(app).logs(logs -> {
                stats = LocalStats.of(logs, null, LocalDate.now(), ZoneId.systemDefault());
                numbers();
                if (root != null) refresh.setRefreshing(false);
            });
            return;
        }
        loading = 2;
        Cached.load(getViewLifecycleOwner(), app, Prefetch.MY_STATS, dto.MyStats.class, Cached.FRESH_SHORT, force,
                () -> ApiClient.get(app).myStats(), new Cached.Result<dto.MyStats>() {
                    @Override
                    public void onData(@NonNull dto.MyStats data, boolean fromCache) {
                        stats = data;
                        numbers();
                    }

                    @Override
                    public void onError(boolean hadCache, boolean offline) {
                        if (root != null && stats == null) Motion.show(root.findViewById(R.id.me_error));
                    }

                    @Override public void onDone() { done(); }
                });
        Cached.load(getViewLifecycleOwner(), app, Prefetch.MY_GROUPS, new TypeToken<List<dto.MyGroup>>() { }.getType(),
                Cached.FRESH_SHORT, force, () -> ApiClient.get(app).myGroups(), new Cached.Result<List<dto.MyGroup>>() {
                    @Override
                    public void onData(@NonNull List<dto.MyGroup> data, boolean fromCache) {
                        int n = 0;
                        for (dto.MyGroup g : data) if (!g.isGlobal) n++;
                        put(R.id.me_circles, Numbers.format(n));
                    }

                    @Override public void onDone() { done(); }
                });
        since(app);
    }

    private void done() {
        if (--loading <= 0 && root != null) refresh.setRefreshing(false);
    }

    /** When the account was made: asked once, it never changes. */
    private void since(@NonNull Context app) {
        String user = new TokenStore(app).userId();
        if (user == null || prefs(app).contains(SINCE + user)) return;
        ApiClient.get(app).me().enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) {
                if (r.body() == null || r.body().createdAt == null) return;
                prefs(app).edit().putString(SINCE + user, r.body().createdAt).apply();
                if (root != null) identity();
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) { }
        });
    }

    // ── What is on the screen ───────────────────────────────────────────────

    private void put(int id, @NonNull String text) {
        if (root != null) ((TextView) root.findViewById(id)).setText(text);
    }

    private void numbers() {
        dto.MyStats s = stats;
        if (root == null || s == null) return;
        root.findViewById(R.id.me_error).setVisibility(View.GONE);
        OfflineStore.Waiting w = OfflineStore.get(requireContext()).waiting();
        boolean guest = Guest.on(requireContext());                  // its counts are all in the numbers already
        long waiting = guest ? 0 : w.total, waitingToday = guest ? 0 : w.today();
        boolean today = s.today > 0 || waitingToday > 0;
        // The server doesn't know yet about a day that is only on this phone.
        int row = s.today == 0 && waitingToday > 0 ? s.currentStreak + 1 : s.currentStreak;
        put(R.id.me_streak, Numbers.format(row));
        put(R.id.me_streak_label, getResources().getQuantityString(R.plurals.m_in_a_row, row));
        int best = Math.max(s.bestStreak, row);
        put(R.id.me_best, best == 0 ? getString(R.string.me_k_log_to_start)
                : getString(R.string.m_best, getResources().getQuantityString(R.plurals.me_k_days, best, best)));
        put(R.id.me_week_total, Numbers.format(s.week + waiting));
        put(R.id.me_lifetime, Numbers.format(s.lifetime + waiting));
        Set<LocalDate> days = new HashSet<>();
        if (s.days != null) {
            for (dto.DayTotal d : s.days) {
                try {
                    if (d.total > 0) days.add(LocalDate.parse(d.date));
                } catch (RuntimeException ignored) { }
            }
        }
        if (today) days.add(LocalDate.now());
        week(days);
    }

    /** Monday to Sunday: gold with a tick where you recited. */
    private void week(@Nullable Set<LocalDate> done) {
        if (root == null) return;
        LinearLayout box = root.findViewById(R.id.me_week);
        box.removeAllViews();
        Context ctx = requireContext();
        LocalDate today = LocalDate.now(), monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Locale loc = getResources().getConfiguration().getLocales().get(0);
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < 7; i++) {
            LocalDate day = monday.plusDays(i);
            boolean isToday = day.equals(today), did = done != null && done.contains(day);
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView dot = new ImageView(ctx);
            dot.setBackgroundResource(R.drawable.bg_d_day);
            dot.setSelected(did);
            int pad = Math.round(8 * dp);
            dot.setPadding(pad, pad, pad, pad);
            if (did) {
                dot.setImageResource(R.drawable.ic_d_check);
                dot.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.d_on_gold)));
            }
            int size = Math.round(36 * dp);
            col.addView(dot, new LinearLayout.LayoutParams(size, size));
            TextView t = new TextView(ctx);
            t.setTextAppearance(R.style.TextAppearance_D_Nav);
            t.setTextColor(ContextCompat.getColor(ctx, isToday ? R.color.d_text : R.color.d_text2));
            t.setText(day.getDayOfWeek().getDisplayName(TextStyle.NARROW, loc));
            t.setPadding(0, Math.round(6 * dp), 0, 0);
            col.addView(t);
            String full = day.getDayOfWeek().getDisplayName(TextStyle.FULL, loc);
            col.setContentDescription(getString(isToday ? (did ? R.string.me_k_day_today_done : R.string.me_k_day_today)
                    : did ? R.string.me_k_day_done : day.isAfter(today) ? R.string.me_k_day_upcoming : R.string.me_k_day_missed, full));
            box.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private void identity() {
        if (root == null) return;
        if (Guest.on(requireContext())) {
            root.findViewById(R.id.me_hero).setVisibility(View.GONE);
            root.findViewById(R.id.me_circles_box).setVisibility(View.GONE);
            SignInAsk.card(root.findViewById(R.id.me_sign_in), R.string.si_me_title, R.string.si_me);
            return;
        }
        TokenStore store = new TokenStore(requireContext());
        String name = TextUtils.isEmpty(store.userName()) ? getString(R.string.home_friend) : store.userName();
        put(R.id.me_name, name);
        root.findViewById(R.id.me_hero).setContentDescription(getString(R.string.m_change_cd, name));
        ((AuraAvatarView) root.findViewById(R.id.me_avatar))
                .setAvatar(store.avatar() != null ? store.avatar() : store.photoUrl());
        TextView since = root.findViewById(R.id.me_since);
        String iso = prefs(requireContext()).getString(SINCE + store.userId(), null);
        since.setVisibility(View.GONE);
        if (iso == null) return;
        try {
            Locale loc = getResources().getConfiguration().getLocales().get(0);
            since.setText(getString(R.string.me_k_since,
                    OffsetDateTime.parse(iso).format(DateTimeFormatter.ofPattern("MMMM yyyy", loc))));
            since.setVisibility(View.VISIBLE);
        } catch (RuntimeException ignored) { }
    }

    private void menu() {
        if (root == null) return;
        LinearLayout box = root.findViewById(R.id.me_menu);
        box.removeAllViews();
        Context ctx = requireContext();
        AppPrefs prefs = new AppPrefs(ctx);
        String reminder = getString(R.string.set_k_off);
        if (prefs.reminderOn()) {
            try {
                reminder = LocalTime.parse(prefs.reminderTime()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
            } catch (RuntimeException ignored) { }
        }
        line(box, R.drawable.ic_d_history, R.string.d_tile_history, null, () -> new Intent(ctx, HistoryActivity.class));
        if (!Guest.on(ctx)) line(box, R.drawable.ic_d_report, R.string.m_report, null, () -> new Intent(ctx, WeekReportActivity.class));
        line(box, R.drawable.ic_d_heart, R.string.m_favourites, null, () -> ChooseDaroodActivity.open(ctx));
        line(box, R.drawable.ic_d_bell, R.string.d_tile_reminders, reminder, () -> SettingsActivity.reminders(ctx));
        SettingRows.line(box, R.drawable.ic_d_globe, getString(R.string.set_k_language), null,
                getString(Languages.name(ctx)), v -> Languages.pick(ctx));
        line(box, R.drawable.ic_d_settings, R.string.m_settings, null, () -> new Intent(ctx, SettingsActivity.class));
        line(box, R.drawable.ic_d_help, R.string.m_help, null, () -> new Intent(ctx, HelpActivity.class));
    }

    private void line(@NonNull LinearLayout box, @DrawableRes int icon, @StringRes int label, @Nullable String value,
                      @NonNull Supplier<Intent> to) {
        SettingRows.line(box, icon, getString(label), null, value, v -> startActivity(to.get()));
    }

    private void editMe() {
        Context ctx = requireContext();
        Haptics.tick(ctx);
        ChoiceSheet.with(ctx).title(R.string.m_change)
                .option(R.drawable.ic_d_user, getString(R.string.m_picture), null, false, () -> studio.launch(
                        AvatarStudioActivity.intent(ctx, new TokenStore(ctx).avatar(), false)))
                .option(R.drawable.ic_d_pencil, getString(R.string.m_name), null, false,
                        () -> EditMe.name(requireActivity(), this::identity))
                .show();
    }

    @NonNull
    private static SharedPreferences prefs(@NonNull Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
