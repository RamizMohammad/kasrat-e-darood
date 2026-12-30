package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Cart;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.DuaNow;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.LocalStats;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.NextUp;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrefsSync;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.TimeDuas;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Totals;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.ApiCache;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Cached;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Prefetch;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.SignInAsk;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.HostActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.ChoiceSheet;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.help.HelpActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.AddCountActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.ChooseDaroodActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.notifications.NotificationsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.HistoryActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings.SettingsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Net;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Home: today's darood and the target, "Start tasbih", "Add a count I did by hand", the next
 * prayer, the dua for this time of day, and a tile for every feature.
 *
 * The number is the server's total plus what is still on this phone (OfflineStore), so it is
 * right with or without internet. In Ramadan the prayer card waits for iftar and sehri instead.
 * When there is no internet, or counts are waiting, a note says so.
 */
public class HomeFragment extends Fragment implements Totals.Listener, OfflineStore.Listener,
        MainActivity.NavSpaceAware {

    private static final int[] TARGETS = {100, 313, 500, 1000, 1500, 3000, 5000};
    /** Counts normally leave at once: only mention waiting ones that are taking longer. */
    private static final long PATIENCE_MS = 6_000L;
    private static boolean basketAsked;

    @Nullable private View root;
    private SwipeRefreshLayout refresh;
    private boolean online = true;
    @Nullable private String shownDua;       // on the card now
    private int guestStreak;                 // without an account: from the counts on this phone
    private long waitingSince;

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (root == null || !isAdded()) return;
            bindDate();
            bindPrayer();
            bindDua();
            showCount();                         // past midnight today starts at 0
            ticker.removeCallbacks(this);
            ticker.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50);
        }
    };
    private final Runnable noticeLater = this::showNotice;

    private final ConnectivityManager.NetworkCallback network = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(@NonNull Network n) { ticker.post(() -> onNetwork(true)); }
        @Override public void onLost(@NonNull Network n) { ticker.post(() -> onNetwork(false)); }
    };

    public HomeFragment() { super(R.layout.fragment_today); }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        root = view;
        EdgeInsets.padTop(view.findViewById(R.id.today_header));
        refresh = view.findViewById(R.id.today_refresh);
        refresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.d_teal));
        refresh.setProgressBackgroundColorSchemeColor(ContextCompat.getColor(requireContext(), R.color.d_ground));
        refresh.setOnRefreshListener(() -> {
            OfflineStore.get(requireContext()).sync();
            loadTotals(true);
            loadPrayer();
            loadBell();
        });

        click(R.id.today_bell, () -> {
            if (!SignInAsk.needed(requireContext(), R.string.si_news)) {
                startActivity(new Intent(requireContext(), NotificationsActivity.class));
            }
        });
        click(R.id.today_help, () -> startActivity(new Intent(requireContext(), HelpActivity.class)));
        click(R.id.today_box, this::pickTarget);
        click(R.id.today_start, () -> openTab(MainActivity.TAB_TASBIH));
        click(R.id.today_add, () -> startActivity(AddCountActivity.intent(requireContext(), null)));
        click(R.id.today_prayer, () -> {
            NextUp next = NextUp.get(requireContext());
            if (next == null || next.kind == NextUp.Kind.PRAYER) openTab(MainActivity.TAB_PRAYER);
            else startActivity(new Intent(requireContext(), RamadanActivity.class));
        });
        click(R.id.today_dua, () -> startActivity(new Intent(requireContext(), DuaActivity.class)));
        view.findViewById(R.id.today_dua_recited).setOnClickListener(v -> {
            DuaNow duas = DuaNow.get(requireContext());
            TimeDuas.Dua d = duas.now();
            // The evening began while the card still showed the afternoon's: show it, tick nothing off.
            if (d != null && d.id.equals(shownDua)) {
                Haptics.click(requireContext());
                duas.recite(d);
            }
            bindDua();
            Motion.slideIn(view.findViewById(R.id.today_dua_words), 1);
        });
        click(R.id.tile_qibla, () -> startActivity(new Intent(requireContext(), QiblaActivity.class)));
        click(R.id.tile_calendar, () -> startActivity(HostActivity.intent(requireContext(), HostActivity.CALENDAR)));
        click(R.id.tile_darood, () -> startActivity(ChooseDaroodActivity.open(requireContext())));
        click(R.id.tile_groups, () -> openTab(MainActivity.TAB_GROUPS));
        click(R.id.tile_history, () -> startActivity(new Intent(requireContext(), HistoryActivity.class)));
        click(R.id.tile_reminders, () -> startActivity(SettingsActivity.reminders(requireContext())));

        if (getActivity() instanceof MainActivity) onNavSpace(((MainActivity) getActivity()).navSpace());
        if (savedInstanceState == null) Motion.enterStack(view.findViewById(R.id.today_column));
    }

    private void click(int id, @NonNull Runnable go) {
        if (root == null) return;
        root.findViewById(id).setOnClickListener(v -> {
            Haptics.tick(requireContext());
            go.run();
        });
    }

    private void openTab(int tab) {
        if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).openTab(tab);
    }

    @Override
    public void onNavSpace(int px) {
        if (root != null) root.findViewById(R.id.today_scroll).setPadding(0, 0, 0, px);
    }

    @Override
    public void onDestroyView() {
        root = null;
        super.onDestroyView();
    }

    @Override
    public void onResume() {
        super.onResume();
        Totals.addListener(this);
        OfflineStore store = OfflineStore.get(requireContext());
        store.addListener(this);
        online = Net.online(requireContext());
        ConnectivityManager cm = requireContext().getSystemService(ConnectivityManager.class);
        if (cm != null) cm.registerDefaultNetworkCallback(network);
        tick.run();
        onWaiting(store.waiting());
        // Again once the screen is really up: a dialog about refused counts can show then.
        if (root != null) root.post(() -> { if (isResumed()) onWaiting(store.waiting()); });
        store.sync();                            // "as soon as the app opens"
        loadTotals(false);
        loadPrayer();
        loadBell();
        askAboutBasket();
    }

    @Override
    public void onPause() {
        ConnectivityManager cm = requireContext().getSystemService(ConnectivityManager.class);
        if (cm != null) cm.unregisterNetworkCallback(network);
        ticker.removeCallbacksAndMessages(null);
        Totals.removeListener(this);
        OfflineStore.get(requireContext()).removeListener(this);
        super.onPause();
    }

    private void onNetwork(boolean on) {
        if (!isResumed()) return;
        boolean back = on && !online;
        online = on || Net.online(requireContext());
        if (back) {
            OfflineStore.get(requireContext()).sync();
            loadTotals(true);
            loadPrayer();
        }
        showNotice();
    }

    // ── Today ───────────────────────────────────────────────────────────────

    @Override public void onTotals(@NonNull Totals.Snapshot s) { showCount(); }

    @Override
    public void onWaiting(@NonNull OfflineStore.Waiting w) {
        if (w.logs == 0) waitingSince = 0;
        else if (waitingSince == 0) waitingSince = android.os.SystemClock.uptimeMillis();
        showCount();
        showNotice();
        countGuestStreak();
        if (w.refused > 0) tellRefused(w.refused);
    }

    private void showCount() {
        if (root == null || !isAdded()) return;
        long done = OfflineStore.get(requireContext()).today();
        int goal = new AppPrefs(requireContext()).targetToday();
        ((TextView) root.findViewById(R.id.today_count)).setText(Numbers.format(done));
        ((TextView) root.findViewById(R.id.today_target)).setText(
                getString(R.string.d_of_target, Numbers.format(goal)));
        ((BeadRowView) root.findViewById(R.id.today_beads)).setProgress(done, goal);
        root.findViewById(R.id.today_box).setContentDescription(
                getString(R.string.d_today_cd, Numbers.format(done), Numbers.format(goal)));

        Totals.Snapshot s = Totals.latest();
        long days = Guest.on(requireContext()) ? guestStreak : s == null ? 0 : s.streak(OfflineStore.get(requireContext()).waiting().today());
        root.findViewById(R.id.today_streak).setVisibility(days > 1 ? View.VISIBLE : View.GONE);
        ((TextView) root.findViewById(R.id.today_streak_text)).setText(
                getResources().getQuantityString(R.plurals.d_days_row, (int) days, Numbers.format(days)));
    }

    private void countGuestStreak() {
        if (!isAdded() || !Guest.on(requireContext())) return;
        OfflineStore.get(requireContext()).logs(logs -> {
            guestStreak = LocalStats.of(logs, null, LocalDate.now(), ZoneId.systemDefault()).currentStreak;
            showCount();
        });
    }

    private void loadTotals(boolean force) {
        if (Guest.on(requireContext())) {
            if (refresh != null) refresh.setRefreshing(false);
            return;
        }
        int[] version = {Totals.version()};
        android.content.Context app = requireContext().getApplicationContext();
        Cached.load(getViewLifecycleOwner(), app, Prefetch.DASHBOARD, dto.DashboardResponse.class,
                Cached.FRESH_SHORT, force, () -> ApiClient.get(app).dashboard(null),
                new Cached.Result<dto.DashboardResponse>() {
                    @Override
                    public void onData(@NonNull dto.DashboardResponse d, boolean fromCache) {
                        if (fromCache) {
                            if (Totals.latest() != null) return;          // something newer is in memory
                            Totals.publish(d, ApiCache.savedAt(app, Prefetch.DASHBOARD));
                            version[0] = Totals.version();
                            showCount();
                        } else if (Totals.version() == version[0]) {      // a count saved meanwhile is newer
                            Totals.publish(d);
                        }
                    }

                    @Override
                    public void onDone() {
                        if (refresh != null) refresh.setRefreshing(false);
                    }
                });
    }

    private void pickTarget() {
        AppPrefs prefs = new AppPrefs(requireContext());
        int current = prefs.targetToday();
        ChoiceSheet sheet = ChoiceSheet.with(requireContext())
                .title(R.string.d_target_title).subtitle(R.string.d_target_sub);
        for (int n : TARGETS) {
            sheet.option(R.drawable.ic_d_tasbih, Numbers.format(n), null, n == current, () -> {
                android.content.Context app = requireContext().getApplicationContext();
                if (prefs.setTargetToday(n)) PrefsSync.changed(app);      // Ramadan's own target
                TodayWidget.refresh(app);
                showCount();
            });
        }
        sheet.show();
    }

    // ── Notes ───────────────────────────────────────────────────────────────

    private void showNotice() {
        if (root == null || !isAdded()) return;
        OfflineStore.Waiting w = OfflineStore.get(requireContext()).waiting();
        ticker.removeCallbacks(noticeLater);
        long waited = waitingSince == 0 ? 0 : android.os.SystemClock.uptimeMillis() - waitingSince;
        boolean show = !online || (w.logs > 0 && waited >= PATIENCE_MS);
        if (online && w.logs > 0 && !show) ticker.postDelayed(noticeLater, PATIENCE_MS - waited + 50);
        View box = root.findViewById(R.id.today_notice);
        if (!show || Guest.on(requireContext())) {               // nothing waits to be sent then
            box.setVisibility(View.GONE);
            return;
        }
        ((TextView) root.findViewById(R.id.today_notice_title)).setText(
                online ? R.string.d_waiting_title : R.string.d_offline_title);
        ((TextView) root.findViewById(R.id.today_notice_text)).setText(w.logs > 0
                ? getString(R.string.d_offline_waiting, Numbers.format(w.total)) : getString(R.string.d_offline_none));
        Motion.show(box);
    }

    private void tellRefused(int n) {
        if (!isResumed()) return;
        OfflineStore.get(requireContext()).forgetRefused();
        KasratDialog.with(requireContext()).title(R.string.d_refused_title)
                .body(getString(R.string.d_refused_body, Numbers.format(n)))
                .primary(R.string.d_ok, KasratDialog::dismiss).show();
    }

    /** Up to 3.1.1 darood were put in a basket and saved later. If it isn't empty, ask once per start. */
    private void askAboutBasket() {
        Cart cart = Cart.get();
        if (basketAsked || cart.isEmpty()) return;
        basketAsked = true;
        KasratDialog.with(requireContext()).title(R.string.d_basket_title)
                .body(getString(R.string.d_basket_body, Numbers.format(cart.totalCount())))
                .cancelable(false)
                .primary(R.string.d_basket_save, d -> {
                    List<dto.BulkItem> items = cart.beginSend();
                    OfflineStore.get(requireContext()).saveAll(items, ok -> cart.removeLogged(items));
                    d.dismiss();
                })
                .secondary(R.string.d_basket_remove, () -> {
                    for (Cart.Line l : cart.lines()) cart.remove(l.id);
                })
                .show();
    }

    // ── Date, prayer, bell ──────────────────────────────────────────────────

    /** "Wednesday, 21 Rajab" */
    private void bindDate() {
        if (root == null) return;
        Date now = new Date();
        String day = new SimpleDateFormat("EEEE", Locale.getDefault()).format(now);
        ((TextView) root.findViewById(R.id.today_date)).setText(
                getString(R.string.d_date, day, Dates.hijriDayText(now) + " " + Dates.hijriMonthName(now)));
    }

    private void bindPrayer() {
        if (root == null) return;
        NextUp next = NextUp.get(requireContext());
        ((TextView) root.findViewById(R.id.today_prayer_label)).setText(
                next == null ? getString(R.string.d_prayer_setup) : next.label(requireContext()));
        ((TextView) root.findViewById(R.id.today_prayer_title)).setText(
                next == null ? getString(R.string.d_prayer_title) : next.title(requireContext()));
    }

    private void bindDua() {
        if (root == null) return;
        DuaNow duas = DuaNow.get(requireContext());
        int at = duas.next(0);
        boolean done = at < 0;
        shownDua = done ? null : duas.duas.get(at).id;
        ((TextView) root.findViewById(R.id.today_dua_label)).setText(done
                ? getString(R.string.du_next_when, getString(duas.slot.next().label))
                : getString(R.string.du_card, Numbers.format(at + 1), Numbers.format(duas.duas.size())));
        ((TextView) root.findViewById(R.id.today_dua_title)).setText(done ? R.string.du_done : duas.duas.get(at).title);
        ((ImageView) root.findViewById(R.id.today_dua_icon)).setImageResource(done ? R.drawable.ic_d_check : R.drawable.ic_d_book);
        root.findViewById(R.id.today_dua_recited).setVisibility(done ? View.GONE : View.VISIBLE);
    }

    private void loadPrayer() {
        PrayerTimes.refresh(requireContext(), ok -> {
            if (root != null && isAdded()) bindPrayer();
        });
    }

    /** A dot on the bell when something new is waiting for you. */
    private void loadBell() {
        if (Guest.on(requireContext())) return;
        ApiClient.get(requireContext()).inbox(20).enqueue(new Callback<List<dto.InboxItem>>() {
            @Override
            public void onResponse(@NonNull Call<List<dto.InboxItem>> c, @NonNull Response<List<dto.InboxItem>> r) {
                if (root == null || !isAdded() || r.body() == null) return;
                boolean fresh = false;
                for (dto.InboxItem i : r.body()) if (!i.read) fresh = true;
                root.findViewById(R.id.today_bell_dot).setVisibility(fresh ? View.VISIBLE : View.GONE);
                root.findViewById(R.id.today_bell).setContentDescription(
                        getString(fresh ? R.string.d_bell_new_cd : R.string.tab_notifications));
            }

            @Override
            public void onFailure(@NonNull Call<List<dto.InboxItem>> c, @NonNull Throwable t) { }
        });
    }
}
