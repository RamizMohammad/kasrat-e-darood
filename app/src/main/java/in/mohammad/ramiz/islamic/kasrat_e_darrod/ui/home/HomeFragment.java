package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.TimeDuas;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.NamazDialView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.SunMoon;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.QiblaCompassView;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Cached;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Prefetch;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.RecitationStore;
import android.widget.ImageView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.LogService;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.TasbihBeadsView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Totals;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.aladhan.AlAdhanClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.aladhan.AlAdhanDto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.AuraAvatarView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.ChoiceSheet;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.CountRollTextView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupAvatarView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KRingView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.GroupActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.TasbihActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.LocationHelper;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Skeleton;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Home (Stitch home_teal): date + greeting with streak and avatar, the hero card
 * (today's count, change vs yesterday, daily-intention ring), the verse card, the
 * prayer timeline, "Your circles" and "Continue reciting".
 *
 * Totals come from /dashboard and from {@link Totals}, which every log publishes,
 * so today's number rolls wherever you logged. "vs yesterday" is worked out from
 * your recent submissions, and only shown when they reach back past yesterday.
 * Prayer times come from AlAdhan for the phone's location; today's copy is kept so
 * the timeline shows at once next time. The daily intention is a phone-only goal.
 */
public class HomeFragment extends Fragment implements Totals.Listener, MainActivity.NavSpaceAware {

    private static final String PRAYER_PREFS = "kasrat_prayer";
    private static final String TASBIH_PREFS = "kasrat_tasbih";
    private static final int[] INTENTIONS = {100, 313, 500, 1000, 1500, 3000, 5000};

    private View root;
    private SwipeRefreshLayout refresh;
    private CountRollTextView today;
    private TextView intentionText, trend;
    private long todayCount = -1;
    /** Yesterday's total from recent submissions, or -1 when they don't reach back that far. */
    private long yesterdayCount = -1;
    @Nullable private String continueId;
    private int pending;
    private String lang;

    private final ActivityResultLauncher<String[]> locationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> loadPrayers());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        root = view;
        lang = new AppPrefs(requireContext()).lang();
        refresh = view.findViewById(R.id.home_refresh);
        refresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.amber));
        refresh.setProgressBackgroundColorSchemeColor(ContextCompat.getColor(requireContext(), R.color.surface_raised));
        refresh.setOnRefreshListener(() -> { forceNext = true; loadAll(); });
        in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets.padTop(view.findViewById(R.id.home_header));

        TokenStore store = new TokenStore(requireContext());
        String name = store.userName();
        ((TextView) view.findViewById(R.id.home_name)).setText(getString(R.string.home_greeting,
                name != null && !name.isEmpty() ? firstName(name) : getString(R.string.home_friend)));
        AuraAvatarView avatar = view.findViewById(R.id.home_avatar);
        avatar.setAvatar(store.avatar() != null ? store.avatar() : store.photoUrl());
        avatar.setOnClickListener(v -> openTab(MainActivity.TAB_ME));
        view.findViewById(R.id.home_streak).setOnClickListener(v -> openTab(MainActivity.TAB_ME));

        view.findViewById(R.id.home_totals_retry).setOnClickListener(v -> { pending++; loadDashboard(true); });
        view.findViewById(R.id.home_open_tasbih).setOnClickListener(v -> {
            if (continueId != null) startActivity(TasbihActivity.intent(requireContext(), continueId));
            else openTab(MainActivity.TAB_RECITE);
        });

        today = view.findViewById(R.id.home_today);
        intentionText = view.findViewById(R.id.home_intention);
        trend = view.findViewById(R.id.home_trend);
        view.findViewById(R.id.home_intention_box).setOnClickListener(v -> pickIntention());
        setupCounter(view);
        bindIntention();

        bindDates();
        bindHijri();
        bindDuas();
        setupQibla();
        view.findViewById(R.id.home_rank_header).setOnClickListener(v -> openTab(MainActivity.TAB_RANKS));
        view.findViewById(R.id.home_hijri_card).setOnClickListener(v -> openTab(MainActivity.TAB_CALENDAR));
        bindCachedRanking();
        double[] known = LocationHelper.lastKnown(requireContext());
        if (known != null) onLocation(known);
        else qiblaText(getString(R.string.home_qibla_need_location));

        // Start from what Home showed last time, then roll to anything newer.
        Totals.Snapshot shown = Totals.shown();
        if (shown != null) showTotals(shown, false);
        Totals.Snapshot latest = Totals.latest();
        if (latest != null && latest != shown) view.post(() -> showTotals(latest, true));

        if (getActivity() instanceof MainActivity) onNavSpace(((MainActivity) getActivity()).navSpace());

        bindCachedPrayers();
        loadAll();
        // Tappable cards tick on tap (press-in and ripple come from the K.Card style).
        Fx.decorate(view.findViewById(R.id.home_content));
        if (savedInstanceState == null) Motion.enterStack(view.findViewById(R.id.home_content));
    }

    /** Room for the floating bottom bar under the last card. */
    @Override
    public void onNavSpace(int px) {
        if (root == null) return;
        NestedScrollView sv = root.findViewById(R.id.home_scroll);
        sv.setPadding(0, 0, 0, px);
    }

    /** The hero's glow breathes slowly while Home is on screen. */
    @Nullable private android.animation.ValueAnimator glowPulse;

    @Override
    public void onResume() {
        super.onResume();
        if (root != null) glowPulse = Fx.breathe(root.findViewById(R.id.home_glow), 0.3f, 0.7f);
        if (qiblaSensor != null) qiblaSensor.start();
        skyTick.run();
        if (root != null) {
            bindHijri();                                    // the Hijri adjustment may have changed
            bindDates();
            bindDuas();                                     // time of day moved on; "recited" resets daily
            ((TasbihBeadsView) root.findViewById(R.id.home_beads)).setCount(padToday(), false);
            renderCounter();                                // a new day starts the pad at 0
        }
        if (padUnsent() > 0) padHandler.postDelayed(flushPad, 1500);
        Totals.addListener(this);
        if (root != null) {
            TokenStore store = new TokenStore(requireContext());
            ((AuraAvatarView) root.findViewById(R.id.home_avatar))
                    .setAvatar(store.avatar() != null ? store.avatar() : store.photoUrl());
            bindContinue();                                 // the tasbih count may have moved
        }
    }

    @Override
    public void onPause() {
        if (qiblaSensor != null) qiblaSensor.stop();
        sky.removeCallbacks(skyTick);
        padHandler.removeCallbacks(flushPad);
        flushPad();                                   // don't leave counted darood unsent
        if (glowPulse != null) {
            glowPulse.cancel();
            glowPulse = null;
            if (root != null) root.findViewById(R.id.home_glow).setAlpha(0.45f);
        }
        Totals.removeListener(this);
        super.onPause();
    }

    @Override
    public void onTotals(@NonNull Totals.Snapshot s) {
        if (root != null) showTotals(s, true);
    }

    /** Pull to refresh: skip the "fresh enough" shortcut once. */
    private boolean forceNext;

    private void loadAll() {
        pending = 3;
        boolean force = forceNext;
        forceNext = false;
        loadDashboard(force);
        loadRecent(force);
        loadPrayers();
        loadRanking(force);
    }

    private void doneOne() {
        if (--pending <= 0 && refresh != null) refresh.setRefreshing(false);
    }

    // ── Totals + hero ───────────────────────────────────────────────────────

    /**
     * The saved dashboard paints at once (totals, circles); the server's copy
     * follows unless the saved one is only seconds old (Cached.FRESH_SHORT).
     */
    private void loadDashboard(boolean force) {
        final int[] version = {Totals.version()};
        Cached.load(getViewLifecycleOwner(), requireContext(), Prefetch.DASHBOARD,
                dto.DashboardResponse.class, Cached.FRESH_SHORT, force,
                () -> ApiClient.get(requireContext()).dashboard(null),
                new Cached.Result<dto.DashboardResponse>() {
                    @Override
                    public void onData(@NonNull dto.DashboardResponse d, boolean fromCache) {
                        if (!isAdded()) return;
                        if (fromCache) {
                            // Only fill in when nothing newer is in memory (a log this session).
                            if (Totals.latest() == null) {
                                Totals.publish(d);
                                version[0] = Totals.version();
                                // Not yet a Totals listener (that's onStart): paint directly.
                                Totals.Snapshot s = Totals.latest();
                                if (s != null) showTotals(s, false);
                            }
                        } else {
                            totalsError(false);
                            // A log that finished while this was loading is newer: keep it.
                            if (Totals.version() == version[0]) Totals.publish(d);
                        }
                    }

                    @Override
                    public void onError(boolean hadCache, boolean offline) {
                        if (isAdded()) totalsError(!hadCache && Totals.latest() == null);
                    }

                    @Override
                    public void onDone() {
                        if (isAdded()) doneOne();
                    }
                });
    }

    private void totalsError(boolean show) {
        root.findViewById(R.id.home_totals_error).setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void showTotals(@NonNull Totals.Snapshot s, boolean animate) {
        todayCount = s.today;
        today.setCount(s.today + padUnsent(), animate && today.hasCount());
        showStreak(s.streak);
        bindIntention();
        bindTrend();
        Totals.markShown(s);
    }

    private void showStreak(long streak) {
        TextView pill = root.findViewById(R.id.home_streak);
        pill.setVisibility(streak > 0 ? View.VISIBLE : View.GONE);
        pill.setText(Numbers.format(streak));
        startIcon(pill, R.drawable.ic_ph_flame, 16, ContextCompat.getColor(requireContext(), R.color.amber));
        pill.setContentDescription(getString(R.string.home_streak_cd, (int) streak));
    }

    private void bindIntention() {
        int goal = new AppPrefs(requireContext()).dailyIntention();
        long done = Math.max(0, todayCount) + padUnsent();
        intentionText.setText(getString(R.string.home_counter_intention, Numbers.format(done), Numbers.format(goal)));
        com.google.android.material.progressindicator.LinearProgressIndicator bar =
                root.findViewById(R.id.home_intention_bar);
        bar.setMax(Math.max(1, goal));
        bar.setProgressCompat((int) Math.min(goal, done), true);
        root.findViewById(R.id.home_intention_box).setContentDescription(
                getString(R.string.home_intention_cd, Numbers.format(goal), Numbers.format(done)));
    }

    private void pickIntention() {
        Haptics.tick(requireContext());
        AppPrefs prefs = new AppPrefs(requireContext());
        int current = prefs.dailyIntention();
        ChoiceSheet sheet = ChoiceSheet.with(requireContext())
                .title(R.string.home_intention_title)
                .subtitle(R.string.home_intention_sub);
        for (int n : INTENTIONS) {
            sheet.option(R.drawable.ic_ph_heart, Numbers.format(n), null, n == current, () -> {
                prefs.setDailyIntention(n);
                bindIntention();
            });
        }
        sheet.show();
    }

    /** "+18% vs yesterday" once both days are known (and yesterday wasn't zero). */
    private void bindTrend() {
        if (todayCount < 0 || yesterdayCount <= 0) {
            trend.setVisibility(View.GONE);
            return;
        }
        long pct = Math.round((todayCount - yesterdayCount) * 100.0 / yesterdayCount);
        trend.setVisibility(View.VISIBLE);
        int icon;
        if (pct > 0) {
            trend.setText(getString(R.string.home_vs_yesterday_up, (int) Math.min(999, pct)));
            icon = R.drawable.ic_ph_trend_up;
        } else if (pct < 0) {
            trend.setText(getString(R.string.home_vs_yesterday_down, (int) Math.min(999, -pct)));
            icon = R.drawable.ic_trend_down;
        } else {
            trend.setText(R.string.home_vs_yesterday_same);
            icon = R.drawable.ic_ph_trend_up;
        }
        int color = ContextCompat.getColor(requireContext(), pct < 0 ? R.color.brick : R.color.amber);
        trend.setTextColor(color);
        startIcon(trend, icon, 14, color);
    }

    /** A compound start icon at {@code sizeDp}, tinted (Stitch: 14–16dp Phosphor next to a label). */
    private void startIcon(@NonNull TextView v, int icon, int sizeDp, int color) {
        android.graphics.drawable.Drawable d = ContextCompat.getDrawable(requireContext(), icon);
        if (d == null) return;
        d = d.mutate();
        int px = (int) (sizeDp * getResources().getDisplayMetrics().density);
        d.setBounds(0, 0, px, px);
        d.setTint(color);
        v.setCompoundDrawablesRelative(d, null, null, null);
    }

    /** "Mohammad Ramiz" → "Mohammad" for the greeting. */
    @NonNull
    private static String firstName(@NonNull String name) {
        String t = name.trim();
        int sp = t.indexOf(' ');
        return sp > 0 ? t.substring(0, sp) : t;
    }


    // ── Recent submissions: yesterday's total + what to continue ───────────

    private void loadRecent(boolean force) {
        Cached.load(getViewLifecycleOwner(), requireContext(), Prefetch.RECENT,
                new com.google.gson.reflect.TypeToken<List<dto.MySubmissionDto>>() { }.getType(),
                Cached.FRESH_SHORT, force,
                () -> ApiClient.get(requireContext()).recentSubmissions(100),
                new Cached.Result<List<dto.MySubmissionDto>>() {
            @Override
            public void onDone() {
                if (isAdded()) doneOne();
            }

            @Override
            public void onData(@NonNull List<dto.MySubmissionDto> subs, boolean fromCache) {
                if (!isAdded()) return;
                yesterdayCount = yesterdayTotal(subs);
                bindTrend();
                List<String> top = mostLogged(subs);
                RecitationStore.get(requireContext()).load(new RecitationStore.Callback() {
                    @Override public void onList(@NonNull List<dto.RecitationDto> list, boolean fromCache) {
                        if (!isAdded()) return;
                        if (continueId == null) {
                            continueId = !top.isEmpty() ? top.get(0) : !list.isEmpty() ? list.get(0).id : null;
                        }
                        bindContinue();
                    }

                    @Override public void onError(boolean offline) { }
                });
            }
        });
    }

    /** Sum of yesterday's submissions, or -1 if the list doesn't reach back before yesterday. */
    private static long yesterdayTotal(@NonNull List<dto.MySubmissionDto> subs) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long todayStart = c.getTimeInMillis();
        c.add(Calendar.DAY_OF_MONTH, -1);
        long yStart = c.getTimeInMillis();
        long sum = 0, oldest = Long.MAX_VALUE;
        for (dto.MySubmissionDto s : subs) {
            long t = parseTime(s.createdAt);
            if (t <= 0) continue;
            oldest = Math.min(oldest, t);
            if (t >= yStart && t < todayStart) sum += s.count;
        }
        // Fewer than a full page means we have everything; otherwise we need to see past yesterday.
        boolean complete = subs.size() < 100 || oldest < yStart;
        return complete ? sum : -1;
    }

    private static long parseTime(@Nullable String iso) {
        if (iso == null) return -1;
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSSSS", "yyyy-MM-dd'T'HH:mm:ss"};
        for (String p : patterns) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(p, Locale.US);
                if (!p.endsWith("XXX")) f.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = f.parse(iso);
                if (d != null) return d.getTime();
            } catch (ParseException ignored) {
                // try the next shape
            }
        }
        return -1;
    }

    @NonNull
    private static List<String> mostLogged(@NonNull List<dto.MySubmissionDto> subs) {
        Map<String, Integer> times = new HashMap<>();
        Map<String, Integer> firstSeen = new HashMap<>();
        for (int i = 0; i < subs.size(); i++) {
            String id = subs.get(i).recitationId;
            if (id == null) continue;
            times.merge(id, 1, Integer::sum);
            firstSeen.putIfAbsent(id, i);
        }
        List<String> ids = new ArrayList<>(times.keySet());
        // Most logged first; ties go to the one logged most recently.
        Collections.sort(ids, (a, b) -> {
            int c = Integer.compare(times.get(b), times.get(a));
            return c != 0 ? c : Integer.compare(firstSeen.get(a), firstSeen.get(b));
        });
        return ids;
    }

    /** "Continue reciting": your most-logged recitation and where its tasbih stands. */
    private void bindContinue() {
        View card = root.findViewById(R.id.home_continue);
        dto.RecitationDto r = continueId != null ? RecitationStore.get(requireContext()).byId(continueId) : null;
        if (r == null) {
            card.setVisibility(View.GONE);
            return;
        }
        card.setVisibility(View.VISIBLE);
        Fx.glow(card, R.drawable.bg_k_card,
                Fx.parse(r.color, ContextCompat.getColor(requireContext(), R.color.amber)));
        ((TextView) root.findViewById(R.id.home_continue_title)).setText(RecitationStore.title(r, lang));
        ((TextView) root.findViewById(R.id.home_continue_ar)).setText(r.arabicName);
        SharedPreferences t = requireContext().getSharedPreferences(TASBIH_PREFS, Context.MODE_PRIVATE);
        int count = t.getInt(r.id + ":count", 0);
        int target = t.getInt(r.id + ":target", 33);
        ((TextView) root.findViewById(R.id.home_continue_progress)).setText(getString(
                R.string.home_continue_progress, Numbers.format(count), Numbers.format(target)));
    }

    // ── Dates ───────────────────────────────────────────────────────────────

    private void bindDates() {
        Date now = new Date();
        ((TextView) root.findViewById(R.id.home_date)).setText(Dates.gregorianShort(now));
        TextView ramadan = root.findViewById(R.id.home_ramadan);
        if (Dates.hijriMonth(now) == 9) {
            ramadan.setVisibility(View.VISIBLE);
            ramadan.setText(getString(R.string.home_ramadan_day, Dates.hijriDay(now)));
        } else {
            ramadan.setVisibility(View.GONE);
        }
    }

    // ── Prayer times ────────────────────────────────────────────────────────

    private static final int[] PRAYER_NAMES = {
            R.string.prayer_fajr, R.string.prayer_dhuhr, R.string.prayer_asr,
            R.string.prayer_maghrib, R.string.prayer_isha};

    private SharedPreferences prayerPrefs() {
        return requireContext().getSharedPreferences(PRAYER_PREFS, Context.MODE_PRIVATE);
    }

    /** Today + the chosen method/school: changing either in Settings refetches. */
    private String todayKey() {
        AppPrefs app = new AppPrefs(requireContext());
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date())
                + "|" + app.prayerMethod() + "|" + app.prayerSchool();
    }

    /** Today's saved times, if any, so the card appears at once. */
    private void bindCachedPrayers() {
        SharedPreferences p = prayerPrefs();
        String times = p.getString("times", null);
        if (todayKey().equals(p.getString("day", null)) && times != null) {
            showPrayers(times.split(","), p.getString("zone", null));
        } else {
            Skeleton.shimmer(root.findViewById(R.id.prayer_skeleton));
        }
    }

    private void loadPrayers() {
        if (!isAdded()) return;
        if (!LocationHelper.hasPermission(requireContext())) {
            doneOne();
            if (!hasPrayersToday()) {
                prayerState(R.string.prayer_need_location_title, R.string.prayer_need_location_body,
                        R.string.prayer_allow_location, v -> askLocation());
            }
            return;
        }
        LocationHelper.current(requireContext(), latLon -> {
            if (!isAdded()) return;
            if (latLon == null) {
                doneOne();
                if (!hasPrayersToday()) {
                    prayerState(R.string.prayer_no_fix_title, R.string.prayer_no_fix_body,
                            R.string.action_try_again, v -> {
                                pending = 1;
                                loadPrayers();
                            });
                }
                return;
            }
            onLocation(latLon);                     // Qibla + sun/moon follow the fresh fix
            fetchPrayers(latLon);
        });
    }

    private boolean hasPrayersToday() {
        return todayKey().equals(prayerPrefs().getString("day", null));
    }

    private void askLocation() {
        boolean canAsk = shouldShowRequestPermissionRationale(android.Manifest.permission.ACCESS_FINE_LOCATION)
                || !prayerPrefs().getBoolean("asked", false);
        if (canAsk) {
            prayerPrefs().edit().putBoolean("asked", true).apply();
            locationPermission.launch(new String[]{
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION});
        } else {
            // "Don't ask again" was chosen: only Settings can turn it on now.
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().getPackageName(), null)));
        }
    }

    private void fetchPrayers(@NonNull double[] latLon) {
        String date = new SimpleDateFormat("dd-MM-yyyy", Locale.US).format(new Date());
        AppPrefs app = new AppPrefs(requireContext());
        AlAdhanClient.get().timings(date, latLon[0], latLon[1], app.prayerMethod(), app.prayerSchool())
                .enqueue(new Callback<AlAdhanDto.Response>() {
                    @Override
                    public void onResponse(@NonNull Call<AlAdhanDto.Response> call,
                                           @NonNull Response<AlAdhanDto.Response> r) {
                        if (!isAdded()) return;
                        doneOne();
                        AlAdhanDto.Data d = r.isSuccessful() && r.body() != null ? r.body().data : null;
                        if (d == null || d.timings == null) {
                            prayersFailed();
                            return;
                        }
                        AlAdhanDto.Timings t = d.timings;
                        String[] times = {clean(t.fajr), clean(t.dhuhr), clean(t.asr), clean(t.maghrib), clean(t.isha)};
                        String zone = d.meta != null ? d.meta.timezone : null;
                        prayerPrefs().edit()
                                .putString("day", todayKey())
                                .putString("times", String.join(",", times))
                                .putString("zone", zone)
                                .apply();
                        showPrayers(times, zone);
                    }

                    @Override
                    public void onFailure(@NonNull Call<AlAdhanDto.Response> call, @NonNull Throwable t) {
                        if (!isAdded()) return;
                        doneOne();
                        prayersFailed();
                    }
                });
    }

    private void prayersFailed() {
        if (hasPrayersToday()) return;                     // keep today's saved times
        prayerState(R.string.prayer_failed_title, R.string.prayer_failed_body,
                R.string.action_try_again, v -> {
                    pending = 1;
                    loadPrayers();
                });
    }

    private void prayerState(int title, int body, int action, View.OnClickListener onAction) {
        Skeleton.reveal(root.findViewById(R.id.prayer_skeleton), null);
        root.findViewById(R.id.prayer_card).setVisibility(View.GONE);
        root.findViewById(R.id.home_prayer_strip).setVisibility(View.GONE);
        prayerTimes = null;
        root.findViewById(R.id.prayer_state).setVisibility(View.VISIBLE);
        ((TextView) root.findViewById(R.id.prayer_state_title)).setText(title);
        ((TextView) root.findViewById(R.id.prayer_state_body)).setText(body);
        MaterialButton btn = root.findViewById(R.id.prayer_state_action);
        btn.setText(action);
        btn.setOnClickListener(onAction);
    }

    /** Today's times as fetched ("HH:mm"), kept so the minute tick can move the countdown on. */
    @Nullable private String[] prayerTimes;
    /** Today's times in the user's clock format (12 h / 24 h), for the dial and the strip. */
    @Nullable private String[] prayerShown;
    @Nullable private String autoReloadedFor;

    private void showPrayers(@NonNull String[] times, @Nullable String zone) {
        if (times.length != 5 || root == null || !isAdded()) return;
        prayerTimes = times;
        root.findViewById(R.id.prayer_state).setVisibility(View.GONE);
        View card = root.findViewById(R.id.prayer_card);
        if (card.getVisibility() != View.VISIBLE) {
            Skeleton.reveal(root.findViewById(R.id.prayer_skeleton), card);
        }

        Calendar now = Calendar.getInstance();
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int[] mins = new int[5];
        for (int i = 0; i < 5; i++) mins[i] = minutes(times[i]);
        int next = -1;
        for (int i = 0; i < 5; i++) {
            if (mins[i] >= 0 && mins[i] > nowMin) {
                next = i;
                break;
            }
        }
        boolean tomorrow = next < 0;          // after Isha: next is tomorrow's Fajr
        int nextIdx = tomorrow ? 0 : next;

        int target = mins[nextIdx] + (tomorrow ? 24 * 60 : 0);
        int left = Math.max(0, target - nowMin);
        String leftText = left >= 60
                ? getString(R.string.prayer_in_hm, left / 60, left % 60)
                : getString(R.string.prayer_in_m, left);

        java.text.DateFormat tf = android.text.format.DateFormat.getTimeFormat(requireContext());
        String[] names = new String[5], shown = new String[5];
        for (int i = 0; i < 5; i++) {
            names[i] = getString(PRAYER_NAMES[i]);
            shown[i] = mins[i] >= 0 ? tf.format(new Date(midnight() + mins[i] * 60_000L)) : "--:--";
        }

        ((TextView) root.findViewById(R.id.home_next_label)).setText(
                tomorrow ? R.string.nz_next_prayer_tomorrow : R.string.nz_next_prayer);
        ((TextView) root.findViewById(R.id.home_next_title)).setText(
                getString(R.string.nz_next_title, names[nextIdx], shown[nextIdx]));
        ((TextView) root.findViewById(R.id.home_next_left)).setText(leftText);
        bindPrayerStrip(names, shown, mins, nextIdx, nowMin);

        prayerMinutes = mins;
        prayerNextIdx = nextIdx;
        prayerShown = shown;
        updateSky();
    }

    /** The five prayers in a row: the next one in green, the ones already prayed dimmed. */
    private void bindPrayerStrip(@NonNull String[] names, @NonNull String[] shown, @NonNull int[] mins,
                                 int nextIdx, int nowMin) {
        LinearLayout strip = root.findViewById(R.id.home_prayer_strip);
        strip.setVisibility(View.VISIBLE);
        android.content.Context ctx = requireContext();
        float density = getResources().getDisplayMetrics().density;
        if (strip.getChildCount() != 5) {
            strip.removeAllViews();
            for (int i = 0; i < 5; i++) {
                TextView cell = new TextView(ctx);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i > 0) lp.setMarginStart((int) (6 * density));
                cell.setLayoutParams(lp);
                cell.setGravity(android.view.Gravity.CENTER);
                cell.setTextAppearance(R.style.TextAppearance_K_LabelSm);
                cell.setFontFeatureSettings("tnum");
                cell.setMaxLines(3);
                cell.setLineSpacing(3 * density, 1f);
                int pv = (int) (12 * density), ph = (int) (2 * density);
                cell.setPadding(ph, pv, ph, pv);
                strip.addView(cell);
            }
        }
        int green = ContextCompat.getColor(ctx, R.color.nz_green);
        int text = ContextCompat.getColor(ctx, R.color.text_primary);
        int muted = ContextCompat.getColor(ctx, R.color.text_muted);
        for (int i = 0; i < 5; i++) {
            TextView cell = (TextView) strip.getChildAt(i);
            boolean isNext = i == nextIdx;
            boolean past = !isNext && mins[i] >= 0 && mins[i] <= nowMin;
            // Name small, the time large; a 12-hour clock's AM/PM goes small under it.
            String time = shown[i], mark = "";
            int cut = time.lastIndexOf(' ');
            if (cut > 0 && !Character.isDigit(time.charAt(time.length() - 1))) {
                mark = time.substring(cut + 1);
                time = time.substring(0, cut);
            }
            String body = names[i] + "\n" + time + (mark.isEmpty() ? "" : "\n" + mark);
            android.text.SpannableString sp = new android.text.SpannableString(body);
            int at = names[i].length() + 1, end = at + time.length();
            sp.setSpan(new android.text.style.AbsoluteSizeSpan(12, true), 0, names[i].length(), 0);
            sp.setSpan(new android.text.style.ForegroundColorSpan(isNext ? green : muted), 0, names[i].length(), 0);
            sp.setSpan(new android.text.style.AbsoluteSizeSpan(17, true), at, end, 0);
            sp.setSpan(new android.text.style.ForegroundColorSpan(isNext ? green : text), at, end, 0);
            sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), at, end, 0);
            if (!mark.isEmpty()) {
                sp.setSpan(new android.text.style.AbsoluteSizeSpan(10, true), end + 1, sp.length(), 0);
                sp.setSpan(new android.text.style.ForegroundColorSpan(isNext ? green : muted), end + 1, sp.length(), 0);
            }
            cell.setText(sp);
            cell.setBackgroundResource(isNext ? R.drawable.bg_k_nz_cell_next : R.drawable.bg_k_nz_cell);
            cell.setAlpha(past ? 0.55f : 1f);
            cell.setContentDescription(names[i] + ", " + shown[i]);
        }
    }

    /** Local midnight today, epoch ms. */
    private static long midnight() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** "HH:mm" → minutes after midnight, or -1. */
    private static int minutes(@Nullable String hhmm) {
        if (hhmm == null) return -1;
        String[] p = hhmm.split(":");
        if (p.length < 2) return -1;
        try {
            return Integer.parseInt(p[0].trim()) * 60 + Integer.parseInt(p[1].trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** "06:03 (IST)" → "06:03". */
    @NonNull
    private static String clean(@Nullable String time) {
        if (time == null) return "--:--";
        int space = time.indexOf(' ');
        return space > 0 ? time.substring(0, space) : time;
    }

    private void openTab(int tab) {
        if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).openTab(tab);
    }

    // ── 1 · Islamic date + Qibla ────────────────────────────────────────────

    @Nullable private QiblaSensor qiblaSensor;
    @Nullable private double[] here;            // last known lat/lon
    private float qiblaBearing = Float.NaN;
    private boolean wasFacing, calibrate;
    private long lastQiblaText;

    private void bindHijri() {
        Date now = new Date();
        ((TextView) root.findViewById(R.id.home_hijri_day)).setText(Dates.hijriDayText(now));
        ((TextView) root.findViewById(R.id.home_hijri_month)).setText(Dates.hijriMonthName(now));
        ((TextView) root.findViewById(R.id.home_hijri_year)).setText(
                getString(R.string.home_hijri_year, Dates.hijriYear(now)));
        ((TextView) root.findViewById(R.id.home_gregorian)).setText(Dates.gregorian(now));
    }

    private void setupQibla() {
        QiblaCompassView compass = root.findViewById(R.id.home_qibla);
        qiblaSensor = new QiblaSensor(requireContext(), new QiblaSensor.Listener() {
            @Override
            public void onHeading(float degrees) {
                if (root == null) return;
                compass.setHeading(degrees);
                boolean facing = compass.isFacingQibla(4f);
                if (facing && !wasFacing) Haptics.click(requireContext());   // one buzz when you line up
                wasFacing = facing;
                long t = android.os.SystemClock.uptimeMillis();
                if (t - lastQiblaText > 250) {                                 // text 4×/s, the dial every frame
                    lastQiblaText = t;
                    updateQiblaText(degrees);
                }
            }

            @Override
            public void onAccuracy(boolean unreliable) {
                calibrate = unreliable;
            }
        });
    }

    /** A location fix arrived (last known, or the fresh one prayers use). */
    private void onLocation(@NonNull double[] latLon) {
        here = latLon;
        if (root == null) return;
        qiblaBearing = (float) in.mohammad.ramiz.islamic.kasrat_e_darrod.util.SunMoon.qiblaBearing(latLon[0], latLon[1]);
        ((QiblaCompassView) root.findViewById(R.id.home_qibla)).setQibla(qiblaBearing);
        if (qiblaSensor != null) qiblaSensor.setLocation(latLon[0], latLon[1]);
        double km = in.mohammad.ramiz.islamic.kasrat_e_darrod.util.SunMoon.kaabaDistanceKm(latLon[0], latLon[1]);
        TextView dist = root.findViewById(R.id.home_qibla_distance);
        dist.setText(getString(R.string.home_qibla_distance, Numbers.format(Math.round(km))));
        dist.setVisibility(View.VISIBLE);
        if (qiblaSensor == null || !qiblaSensor.available()) {
            qiblaText(getString(R.string.home_qibla_no_sensor, Math.round(qiblaBearing)));
        } else {
            updateQiblaText(Float.NaN);
        }
        updateSky();
    }

    private void updateQiblaText(float heading) {
        if (Float.isNaN(qiblaBearing)) return;
        if (Float.isNaN(heading)) {
            qiblaText(getString(R.string.home_qibla_bearing, Math.round(qiblaBearing)));
        } else if (calibrate) {
            qiblaText(getString(R.string.home_qibla_calibrate));
        } else {
            float d = QiblaCompassView.delta(qiblaBearing, heading);
            if (Math.abs(d) <= 4f) qiblaText(getString(R.string.home_qibla_facing));
            else if (d > 0) qiblaText(getString(R.string.home_qibla_turn_right, Math.round(d)));
            else qiblaText(getString(R.string.home_qibla_turn_left, Math.round(-d)));
        }
    }

    private void qiblaText(@NonNull String text) {
        if (root == null) return;
        TextView t = root.findViewById(R.id.home_qibla_text);
        t.setText(text);
        root.findViewById(R.id.home_qibla).setContentDescription(getString(R.string.home_qibla_cd, text));
    }

    // ── 2 · Sun and moon, live ──────────────────────────────────────────────

    private final android.os.Handler sky = new android.os.Handler(android.os.Looper.getMainLooper());
    /** Re-draws the sky every minute while Home is on screen. */
    private final Runnable skyTick = new Runnable() {
        @Override public void run() {
            tickPrayers();
            sky.removeCallbacks(this);
            sky.postDelayed(this, 60_000L);
        }
    };

    /** Today's prayer times (minutes after local midnight) and the next one, for the sky dial. */
    @Nullable private int[] prayerMinutes;
    private int prayerNextIdx = -1;

    private static final int[] MOON_PHASES = {
            R.string.moon_new, R.string.moon_waxing_crescent, R.string.moon_first_quarter,
            R.string.moon_waxing_gibbous, R.string.moon_full, R.string.moon_waning_gibbous,
            R.string.moon_last_quarter, R.string.moon_waning_crescent};

    /** Where t is on a loop {from, to, up}: 0–1 while up, 1–2 while down. */
    private static float loopU(@Nullable long[] loop, long t) {
        if (loop == null || loop[1] <= loop[0]) return -1f;
        float f = Math.max(0f, Math.min(1f, (t - loop[0]) / (float) (loop[1] - loop[0])));
        return loop[2] == 1 ? f : 1f + f;
    }

    /** Every minute: countdown, next prayer and dial move on; a new day fetches new times once. */
    private void tickPrayers() {
        if (root == null || !isAdded()) return;
        if (prayerTimes != null && !hasPrayersToday() && here != null
                && LocationHelper.hasPermission(requireContext())) {
            String today = todayKey();
            if (!today.equals(autoReloadedFor)) {
                autoReloadedFor = today;
                pending++;
                fetchPrayers(here);
            }
        }
        if (prayerTimes != null) showPrayers(prayerTimes, null);   // also redraws the sky
        else updateSky();
    }

    private void updateSky() {
        if (root == null || !isAdded()) return;
        android.content.Context ctx = requireContext();
        long now = System.currentTimeMillis();
        long day0 = midnight();
        java.text.DateFormat tf = android.text.format.DateFormat.getTimeFormat(ctx);

        NamazDialView.Data d = new NamazDialView.Data();
        d.nowU = (now - day0) / 86_400_000f;
        double[] ss = SunMoon.subSolarPoint(now), sl = SunMoon.subLunarPoint(now);
        d.sunLat = ss[0];
        d.sunLng = ss[1];
        d.moonLat = sl[0];
        d.moonLng = sl[1];
        double[] illum = SunMoon.moonIllumination(now);
        d.moonLit = (float) illum[0];
        d.waxing = illum[1] < 0.5;
        int phase = (int) Math.floor(illum[1] * 8 + 0.5) % 8;
        ((TextView) root.findViewById(R.id.home_moon_line)).setText(getString(R.string.sky_moon_phase,
                getString(MOON_PHASES[phase]), (int) Math.round(illum[0] * 100)));

        if (prayerMinutes != null) {
            d.prayerU = new float[5];
            d.prayerNames = new String[5];
            for (int i = 0; i < 5; i++) {
                d.prayerNames[i] = getString(PRAYER_NAMES[i]);
                d.prayerU[i] = prayerMinutes[i] < 0 ? -1f : prayerMinutes[i] / 1440f;
            }
            d.prayerTimes = prayerShown;
            d.next = prayerNextIdx;
        }

        String rise = "—", set = "—", mRise = "—", mSet = "—";
        int sunriseMin = -1;
        TextView meta = root.findViewById(R.id.home_sky_meta);
        if (here != null) {
            double lat = here[0], lng = here[1];
            d.hasPlace = true;
            d.lat = lat;
            d.lng = lng;
            double sunAlt = SunMoon.sunAltitude(now, lat, lng);
            double moonAlt = SunMoon.moonAltitudeDeg(now, lat, lng);
            d.sunUp = sunAlt > -0.833;
            d.moonUp = moonAlt > 0;
            meta.setText(d.sunUp
                    ? getString(R.string.nz_alt_sun, signed(sunAlt))
                    : getString(R.string.nz_alt_moon, signed(moonAlt)));

            long[] sun = SunMoon.sunTimes(now, lat, lng);
            if (sun != null) {
                d.sunriseU = Math.max(0f, (sun[0] - day0) / 86_400_000f);
                d.sunsetU = Math.min(1f, (sun[1] - day0) / 86_400_000f);
                sunriseMin = (int) ((sun[0] - day0) / 60_000L);
                rise = tf.format(new Date(sun[0]));
                set = tf.format(new Date(sun[1]));
            }

            long[] moon = SunMoon.moonLoop(now, lat, lng);
            long[] upcoming = SunMoon.nextMoonEvents(now, lat, lng);
            boolean moonUp = moon != null && moon[2] == 1;
            long moonrise = moonUp ? moon[0] : upcoming[0];
            long moonset = moonUp ? moon[1] : upcoming[1];
            if (moonrise > 0) mRise = tf.format(new Date(moonrise));
            if (moonset > 0) mSet = tf.format(new Date(moonset));
        } else {
            meta.setText(R.string.home_moon_unknown);
        }
        // Day = sun above the horizon; without a location, sunrise–sunset falls back to 6 AM–6 PM.
        d.day = d.hasPlace ? d.sunUp : (d.nowU >= 0.25f && d.nowU < 0.75f);
        timeCell(R.id.home_cell_sunrise, R.drawable.ic_k_sunrise, R.string.sky_sunrise, rise, R.color.nz_sun);
        timeCell(R.id.home_cell_sunset, R.drawable.ic_k_sunset, R.string.sky_sunset, set, R.color.nz_sun);
        timeCell(R.id.home_cell_moonrise, R.drawable.ic_k_moonrise, R.string.sky_moonrise, mRise, R.color.text_muted);
        timeCell(R.id.home_cell_moonset, R.drawable.ic_k_moonset, R.string.sky_moonset, mSet, R.color.text_muted);

        // Phase of the day, from the prayer times when we have them.
        int nowMin = (int) ((now - day0) / 60_000L);
        int phaseText = dayPhase(nowMin, sunriseMin);
        boolean night = phaseText == R.string.nz_phase_night || phaseText == R.string.nz_phase_predawn;
        TextView chip = root.findViewById(R.id.home_phase);
        chip.setText(phaseText);
        chip.setBackgroundResource(night ? R.drawable.bg_k_nz_cell : R.drawable.bg_k_nz_pill_sun);
        chip.setTextColor(ContextCompat.getColor(ctx, night ? R.color.text_primary : R.color.nz_on_sun));

        NamazDialView dial = root.findViewById(R.id.home_dial);
        dial.setData(d);
        String up = getString(R.string.nz_up), down = getString(R.string.nz_down);
        String nextName = prayerMinutes != null ? getString(PRAYER_NAMES[prayerNextIdx]) : "—";
        String nextTime = prayerShown != null ? prayerShown[prayerNextIdx] : "—";
        dial.setContentDescription(getString(R.string.nz_dial_desc, getString(phaseText),
                d.day ? getString(R.string.nz_body_sun) : getString(R.string.nz_body_moon),
                (d.day ? d.sunUp : d.moonUp) ? up : down, nextName, nextTime));
    }

    /** "−42" / "18": degrees with a real minus sign. */
    @NonNull
    private static String signed(double deg) {
        long r = Math.round(deg);
        return r < 0 ? "\u2212" + (-r) : String.valueOf(r);
    }

    /** Night, pre-dawn, dawn, morning, midday, afternoon or dusk. */
    private int dayPhase(int nowMin, int sunriseMin) {
        int[] p = prayerMinutes;
        if (p != null && p[0] >= 0 && p[1] >= 0 && p[2] >= 0 && p[3] >= 0 && p[4] >= 0) {
            int sunrise = sunriseMin > p[0] ? sunriseMin : p[0] + 75;
            if (nowMin < p[0]) return nowMin >= p[0] - 90 ? R.string.nz_phase_predawn : R.string.nz_phase_night;
            if (nowMin < sunrise) return R.string.nz_phase_dawn;
            if (nowMin < p[1] - 30) return R.string.nz_phase_morning;
            if (nowMin < p[2]) return R.string.nz_phase_midday;
            if (nowMin < p[3]) return R.string.nz_phase_afternoon;
            if (nowMin < p[4]) return R.string.nz_phase_dusk;
            return R.string.nz_phase_night;
        }
        int h = nowMin / 60;
        if (h < 4) return R.string.nz_phase_night;
        if (h < 5) return R.string.nz_phase_predawn;
        if (h < 6) return R.string.nz_phase_dawn;
        if (h < 11) return R.string.nz_phase_morning;
        if (h < 15) return R.string.nz_phase_midday;
        if (h < 18) return R.string.nz_phase_afternoon;
        if (h < 20) return R.string.nz_phase_dusk;
        return R.string.nz_phase_night;
    }

    /** One sun/moon time: a small tinted icon and label, the time at the end. */
    private void timeCell(int id, int icon, int label, @NonNull String value, int tint) {
        View cell = root.findViewById(id);
        TextView l = cell.findViewById(R.id.nz_time_label);
        l.setText(label);
        android.graphics.drawable.Drawable dr =
                androidx.appcompat.content.res.AppCompatResources.getDrawable(requireContext(), icon);
        if (dr != null) {
            dr = dr.mutate();
            int size = (int) (18 * getResources().getDisplayMetrics().density);
            dr.setBounds(0, 0, size, size);
            dr.setTint(ContextCompat.getColor(requireContext(), tint));
        }
        l.setCompoundDrawablesRelative(dr, null, null, null);
        ((TextView) cell.findViewById(R.id.nz_time_value)).setText(value);
        cell.setContentDescription(getString(label) + ", " + value);
    }

    // ── 3 · Duas for now ────────────────────────────────────────────────────

    private static final String DUA_PREFS = "kasrat_duas";

    private void bindDuas() {
        TimeDuas.Slot slot = TimeDuas.Slot.now();
        LinearLayout row = root.findViewById(R.id.home_duas_row);
        row.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(requireContext());
        int accent = ContextCompat.getColor(requireContext(), R.color.nz_green);
        int slotIcon = slot == TimeDuas.Slot.NIGHT ? R.drawable.ic_ph_moon
                : slot == TimeDuas.Slot.EVENING ? R.drawable.ic_k_sunset : R.drawable.ic_ph_sun;
        for (TimeDuas.Dua d : TimeDuas.forSlot(slot)) {
            View card = inf.inflate(R.layout.item_home_dua, row, false);
            String key = getResources().getResourceEntryName(d.title);
            TextView chip = card.findViewById(R.id.dua_slot);
            chip.setText(slot.label);
            startIcon(chip, slotIcon, 14, ContextCompat.getColor(requireContext(), R.color.nz_sun));
            ((TextView) card.findViewById(R.id.dua_title)).setText(d.title);
            ((TextView) card.findViewById(R.id.dua_arabic)).setText(d.arabic);
            ((TextView) card.findViewById(R.id.dua_translit)).setText(d.transliteration);
            ((TextView) card.findViewById(R.id.dua_meaning)).setText(d.meaning);
            ((TextView) card.findViewById(R.id.dua_ref)).setText(d.reference);

            ImageView mark = card.findViewById(R.id.dua_bookmark);
            bindBookmark(mark, key);
            mark.setOnClickListener(v -> {
                SharedPreferences p = duaPrefs();
                java.util.Set<String> set = new java.util.HashSet<>(p.getStringSet("bookmarks", new java.util.HashSet<>()));
                if (!set.remove(key)) set.add(key);
                p.edit().putStringSet("bookmarks", set).apply();
                Haptics.tick(requireContext());
                Fx.pop(v);
                bindBookmark(mark, key);
            });

            TextView recited = card.findViewById(R.id.dua_recited);
            bindRecited(recited, key);
            recited.setOnClickListener(v -> {
                SharedPreferences p = duaPrefs();
                String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                java.util.Set<String> set = day.equals(p.getString("recited_day", null))
                        ? new java.util.HashSet<>(p.getStringSet("recited", new java.util.HashSet<>()))
                        : new java.util.HashSet<>();
                if (!set.remove(key)) set.add(key);
                p.edit().putString("recited_day", day).putStringSet("recited", set).apply();
                Haptics.click(requireContext());
                Fx.pop(v);
                bindRecited(recited, key);
            });

            card.setOnClickListener(v -> {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText(getString(d.title),
                        d.arabic + "\n" + d.transliteration + "\n" + getString(d.meaning) + "\n— " + d.reference));
                Fx.pop(v);
                com.google.android.material.snackbar.Snackbar.make(requireView(), R.string.home_dua_copied,
                        com.google.android.material.snackbar.Snackbar.LENGTH_SHORT).show();
            });
            Fx.glow(card, R.drawable.bg_k_card, accent);
            Fx.haptics(card);
            row.addView(card);
        }
    }

    private SharedPreferences duaPrefs() {
        return requireContext().getSharedPreferences(DUA_PREFS, Context.MODE_PRIVATE);
    }

    private void bindBookmark(@NonNull ImageView mark, @NonNull String key) {
        boolean on = duaPrefs().getStringSet("bookmarks", java.util.Collections.emptySet()).contains(key);
        mark.setImageResource(on ? R.drawable.ic_k_bookmark_fill : R.drawable.ic_k_bookmark);
        mark.setImageTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(
                requireContext(), on ? R.color.nz_sun : R.color.text_secondary)));
        mark.setContentDescription(getString(on ? R.string.dua_unbookmark_cd : R.string.dua_bookmark_cd));
    }

    /** "Mark recited" for today; tomorrow it's unmarked again. */
    private void bindRecited(@NonNull TextView b, @NonNull String key) {
        SharedPreferences p = duaPrefs();
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        boolean on = day.equals(p.getString("recited_day", null))
                && p.getStringSet("recited", java.util.Collections.emptySet()).contains(key);
        b.setText(on ? R.string.dua_recited : R.string.dua_mark_recited);
        b.setBackgroundResource(on ? R.drawable.bg_k_nz_btn_primary : R.drawable.bg_k_nz_btn);
        int fg = ContextCompat.getColor(requireContext(), on ? R.color.nz_on_green : R.color.text_primary);
        b.setTextColor(fg);
        startIcon(b, R.drawable.ic_ph_check_circle, 16, fg);
        b.setSelected(on);
    }

    // ── 4 · Darood counter (tasbih pad) ─────────────────────────────────────

    private static final String PAD_PREFS = "kasrat_home_tasbih";
    private final android.os.Handler padHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable flushPad = this::flushPad;
    /** The recitation the pad logs to (a darood), once known. */
    @Nullable private String counterId;
    private boolean padSending;

    private SharedPreferences padPrefs() {
        return requireContext().getSharedPreferences(PAD_PREFS, Context.MODE_PRIVATE);
    }

    @NonNull
    private static String padDay() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    /** Beads counted on the pad today (sent or not); a new day starts at 0. */
    private long padToday() {
        SharedPreferences p = padPrefs();
        return padDay().equals(p.getString("day", null)) ? p.getLong("pad", 0) : 0;
    }

    /** Counted here but not yet on the server: waiting taps plus a batch in flight / to retry. */
    private int padUnsent() {
        if (!isAdded()) return 0;
        SharedPreferences p = padPrefs();
        return p.getInt("pending", 0) + p.getInt("batch_count", 0);
    }

    private void setupCounter(@NonNull View v) {
        counterId = padPrefs().getString("rec", null);
        ((TasbihBeadsView) v.findViewById(R.id.home_beads)).setCount(padToday(), false);
        v.findViewById(R.id.home_tap_pad).setOnClickListener(x -> addPad(1));
        v.findViewById(R.id.home_add_1).setOnClickListener(x -> addPad(1));
        v.findViewById(R.id.home_add_33).setOnClickListener(x -> addPad(33));
        v.findViewById(R.id.home_add_100).setOnClickListener(x -> addPad(100));
        v.findViewById(R.id.home_add_1).setContentDescription(getString(R.string.home_counter_add_cd, 1));
        v.findViewById(R.id.home_add_33).setContentDescription(getString(R.string.home_counter_add_cd, 33));
        v.findViewById(R.id.home_add_100).setContentDescription(getString(R.string.home_counter_add_cd, 100));
        v.findViewById(R.id.home_reset_lap).setOnClickListener(x -> resetPadLap());
        renderCounter();
        resolveCounterRecitation();
    }

    /** The darood the pad counts: the one used before, else the first darood/durood/salawat, else your most-logged. */
    private void resolveCounterRecitation() {
        RecitationStore.get(requireContext()).load(new RecitationStore.Callback() {
            @Override public void onList(@NonNull List<dto.RecitationDto> list, boolean fromCache) {
                if (!isAdded() || list.isEmpty()) return;
                dto.RecitationDto pick = null;
                for (dto.RecitationDto r : list) if (r.id.equals(counterId)) { pick = r; break; }
                if (pick == null) {
                    for (dto.RecitationDto r : list) {
                        String hay = ((r.englishName != null ? r.englishName : "") + " "
                                + (r.transliteration != null ? r.transliteration : "") + " "
                                + (r.category != null ? r.category : "") + " "
                                + (r.arabicName != null ? r.arabicName : "")).toLowerCase(Locale.ROOT);
                        if (hay.contains("darood") || hay.contains("durood") || hay.contains("durud")
                                || hay.contains("salawat") || hay.contains("salat") || hay.contains("درود")
                                || hay.contains("صلوات") || hay.contains("صَلِّ") || hay.contains("صل")) {
                            pick = r;
                            break;
                        }
                    }
                }
                if (pick == null && continueId != null) pick = RecitationStore.get(requireContext()).byId(continueId);
                if (pick == null) pick = list.get(0);
                counterId = pick.id;
                padPrefs().edit().putString("rec", counterId).apply();
                ((TextView) root.findViewById(R.id.home_counter_eyebrow)).setText(
                        getString(R.string.home_counter_eyebrow).split(" · ")[0] + " · " + RecitationStore.title(pick, lang));
            }

            @Override public void onError(boolean offline) { }
        });
    }

    private void addPad(int n) {
        if (!isAdded()) return;
        if (counterId == null) {
            com.google.android.material.snackbar.Snackbar.make(requireView(), R.string.home_counter_none,
                    com.google.android.material.snackbar.Snackbar.LENGTH_SHORT).show();
            resolveCounterRecitation();
            return;
        }
        long before = padToday();
        long after = before + n;
        SharedPreferences p = padPrefs();
        p.edit().putString("day", padDay()).putLong("pad", after)
                .putInt("pending", p.getInt("pending", 0) + n).apply();

        View pad = root.findViewById(R.id.home_tap_pad);
        AppPrefs app = new AppPrefs(requireContext());
        boolean lap = before / TasbihBeadsView.BEADS != after / TasbihBeadsView.BEADS;
        if (app.haptics()) pad.performHapticFeedback(lap
                ? android.view.HapticFeedbackConstants.CONFIRM : android.view.HapticFeedbackConstants.CLOCK_TICK);
        if (app.sound()) pad.playSoundEffect(android.view.SoundEffectConstants.CLICK);
        ((TasbihBeadsView) root.findViewById(R.id.home_beads)).setCount(after, true);
        renderCounter();

        padHandler.removeCallbacks(flushPad);
        padHandler.postDelayed(flushPad, 2500);              // send once you pause
    }

    /** Starts the lap in progress again (the beads only; counts already made stay). */
    private void resetPadLap() {
        long pad = padToday();
        long inLap = pad % TasbihBeadsView.BEADS;
        if (inLap == 0) return;
        padPrefs().edit().putString("day", padDay()).putLong("pad", pad - inLap).apply();
        Haptics.tick(requireContext());
        ((TasbihBeadsView) root.findViewById(R.id.home_beads)).setCount(pad - inLap, true);
        renderCounter();
    }

    private void renderCounter() {
        if (root == null || !isAdded()) return;
        long pad = padToday();
        int inLap = (int) (pad % TasbihBeadsView.BEADS);
        long total = Math.max(0, todayCount) + padUnsent();
        today.setCount(total, today.hasCount());
        ((TextView) root.findViewById(R.id.home_bead_step)).setText(getString(R.string.home_counter_bead, inLap));
        TextView laps = root.findViewById(R.id.home_laps);
        laps.setText(getString(R.string.home_counter_laps, Numbers.format(pad / TasbihBeadsView.BEADS)));
        startIcon(laps, R.drawable.ic_ph_sparkle, 14, ContextCompat.getColor(requireContext(), R.color.nz_sun));
        root.findViewById(R.id.home_tap_pad).setContentDescription(
                getString(R.string.home_counter_tap_cd, Numbers.format(total), inLap));
        bindIntention();
    }

    /**
     * Sends what the pad counted. A batch keeps its uuid until the server takes it, so a retry
     * after a dropped connection can't be counted twice; taps made meanwhile go in the next one.
     */
    private void flushPad() {
        if (!isAdded() || padSending || counterId == null) return;
        SharedPreferences p = padPrefs();
        int batch = p.getInt("batch_count", 0);
        String uuid = p.getString("batch_uuid", null);
        if (batch <= 0 || uuid == null) {
            int pending = p.getInt("pending", 0);
            if (pending <= 0) return;
            batch = pending;
            uuid = java.util.UUID.randomUUID().toString();
            p.edit().putInt("pending", 0).putInt("batch_count", batch).putString("batch_uuid", uuid)
                    .putString("batch_rec", counterId).apply();
        }
        String rec = p.getString("batch_rec", counterId);
        padSending = true;
        final android.content.Context app = requireContext().getApplicationContext();
        LogService.logOne(app, rec, batch, uuid, new LogService.Result() {
            @Override
            public void onLogged(@NonNull dto.Totals totals) {
                padSending = false;
                app.getSharedPreferences(PAD_PREFS, Context.MODE_PRIVATE).edit()
                        .remove("batch_count").remove("batch_uuid").remove("batch_rec").apply();
                if (!isAdded()) return;
                todayCount = totals.today;
                renderCounter();
                if (padUnsent() > 0) padHandler.postDelayed(flushPad, 1500);
            }

            @Override
            public void onFailed(@NonNull String message, boolean offline) {
                padSending = false;
                if (!isAdded()) return;
                if (!offline) {
                    com.google.android.material.snackbar.Snackbar.make(requireView(), R.string.home_counter_failed,
                            com.google.android.material.snackbar.Snackbar.LENGTH_SHORT).show();
                }
                padHandler.removeCallbacks(flushPad);
                padHandler.postDelayed(flushPad, 30_000L);
            }
        });
    }

    // ── 4 · Global ranking strip ────────────────────────────────────────────

    private void bindCachedRanking() {
        dto.BoardResponse b = in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.ApiCache.get(requireContext(),
                Prefetch.board("global", "week"), dto.BoardResponse.class);
        if (b != null) bindRanking(b);
    }

    private void loadRanking(boolean force) {
        Cached.load(getViewLifecycleOwner(), requireContext(), Prefetch.board("global", "week"),
                dto.BoardResponse.class, Cached.FRESH_SHORT, force,
                () -> ApiClient.get(requireContext()).globalBoard("week", null,
                        in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.ranks.BoardPane.LIMIT),
                new Cached.Result<dto.BoardResponse>() {
                    @Override
                    public void onData(@NonNull dto.BoardResponse b, boolean fromCache) {
                        if (isAdded()) bindRanking(b);
                    }
                });
    }

    private void bindRanking(@NonNull dto.BoardResponse b) {
        if (root == null) return;
        LinearLayout row = root.findViewById(R.id.home_rank_row);
        row.removeAllViews();
        List<dto.BoardEntry> people = new java.util.ArrayList<>();
        boolean meShown = false;
        if (b.entries != null) {
            for (dto.BoardEntry e : b.entries) {
                if (e.total <= 0) continue;
                people.add(e);
                if (e.isMe) meShown = true;
                if (people.size() >= 20) break;
            }
        }
        if (!meShown && b.me != null && b.me.total > 0) people.add(b.me);     // you, even outside the top 20
        root.findViewById(R.id.home_rank_empty).setVisibility(people.isEmpty() ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.home_rank_scroll).setVisibility(people.isEmpty() ? View.GONE : View.VISIBLE);
        LayoutInflater inf = LayoutInflater.from(requireContext());
        for (dto.BoardEntry e : people) {
            View chip = inf.inflate(R.layout.item_home_rank, row, false);
            String name = in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.ranks.RankRows.name(requireContext(), e);
            String rank = in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.ranks.RankRows.rankText(e);
            ((TextView) chip.findViewById(R.id.rank_pos)).setText(rank);
            ((TextView) chip.findViewById(R.id.rank_name)).setText(e.isMe ? getString(R.string.ranks_you) : name);
            ((TextView) chip.findViewById(R.id.rank_total)).setText(Numbers.format(e.total));
            in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.ranks.RankRows.avatar(chip.findViewById(R.id.rank_avatar), e);
            if (e.isMe) chip.setBackgroundResource(R.drawable.bg_k_pinned);
            chip.setContentDescription(getString(R.string.home_rank_cd, rank, name, Numbers.format(e.total)));
            chip.setOnClickListener(v -> openTab(MainActivity.TAB_RANKS));
            Fx.haptics(chip);
            row.addView(chip);
        }
    }
}
