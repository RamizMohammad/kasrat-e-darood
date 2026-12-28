package in.mohammad.ramiz.islamic.kasrat_e_darrod;

import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.databinding.ActivityMainBinding;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.HomeFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.LibraryFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.MeFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.GroupsFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.ranks.RanksFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.calendar.IslamicCalendarFragment;

import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

/**
 * Shell: Home · Recite · Circles · Calendar · Ranks · Me on the Stitch floating bottom bar.
 * The tabs sit side by side in a ViewPager2: tap a tab or swipe left / right between them.
 * The bar floats over the tab; every tab draws its own Stitch header and pads its scroll by
 * {@link #navSpace()} (NavSpaceAware). The old shared app header is gone (Phase 8).
 * Other screens can open a tab with {@link #EXTRA_TAB} (e.g. "Go to Recite").
 */
public class MainActivity extends BaseActivity {

    private static final String STATE_TAB = "tab";
    /** Start on (or switch to) this tab, e.g. TAB_RECITE. */
    public static final String EXTRA_TAB = "open_tab";
    private static final int HOME = 0, RECITE = 1, GROUPS = 2, CALENDAR = 3, RANKS = 4, ME = 5, COUNT = 6;
    public static final int TAB_HOME = HOME, TAB_RECITE = RECITE, TAB_GROUPS = GROUPS,
            TAB_CALENDAR = CALENDAR, TAB_RANKS = RANKS, TAB_ME = ME;

    private ActivityMainBinding b;
    private View[] dots;
    private int navSpace;
    private View[] tabs;
    private ImageView[] icons;
    private TextView[] labels;
    private int current = -1;
    private ViewPager2 pager;

    private final ActivityResultLauncher<String> notifPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> { });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        placeBottomBar();

        // Android 13+: pushes need permission. (P8 adds an explainer screen first.)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);
        }

        tabs = new View[]{b.bottomBar.tabHome, b.bottomBar.tabRecite, b.bottomBar.tabGroups,
                b.bottomBar.tabCalendar, b.bottomBar.tabRanks, b.bottomBar.tabMe};
        icons = new ImageView[]{b.bottomBar.iconHome, b.bottomBar.iconRecite, b.bottomBar.iconGroups,
                b.bottomBar.iconCalendar, b.bottomBar.iconRanks, b.bottomBar.iconMe};
        labels = new TextView[]{b.bottomBar.labelHome, b.bottomBar.labelRecite, b.bottomBar.labelGroups,
                b.bottomBar.labelCalendar, b.bottomBar.labelRanks, b.bottomBar.labelMe};
        dots = new View[]{b.bottomBar.dotHome, b.bottomBar.dotRecite, b.bottomBar.dotGroups,
                b.bottomBar.dotCalendar, b.bottomBar.dotRanks, b.bottomBar.dotMe};
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            tabs[i].setOnClickListener(v -> openTab(index));
        }

        pager = b.navPager;
        pager.setAdapter(new FragmentStateAdapter(this) {
            @NonNull @Override public Fragment createFragment(int position) { return fragmentFor(position); }
            @Override public int getItemCount() { return COUNT; }
        });
        // Keep the neighbours ready so a swipe never shows a blank page.
        pager.setOffscreenPageLimit(1);
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageSelected(int position) {
                if (current >= 0 && position != current) Haptics.tick(MainActivity.this);
                select(position);
            }
        });

        int start = savedInstanceState != null ? savedInstanceState.getInt(STATE_TAB, HOME)
                : getIntent().getIntExtra(EXTRA_TAB, HOME);
        start = Math.max(0, Math.min(COUNT - 1, start));
        pager.setCurrentItem(start, false);
        select(start);

        in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.PushToken.register(this);
        in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders.sync(this);
        fetchServerPrefs();
        // An invite link or a tapped notification that started the app.
        if (savedInstanceState == null) in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.PendingOpen.open(this);
    }

    /** Signed in before 3.0.5: the reminder and push switches are only on the server. Read them once. */
    private void fetchServerPrefs() {
        android.content.Context app = getApplicationContext();
        in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs prefs =
                new in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs(app);
        if (prefs.serverPrefsKnown()) return;
        ApiClient.get(app).me().enqueue(new retrofit2.Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull retrofit2.Call<dto.UserDto> c, @NonNull retrofit2.Response<dto.UserDto> r) {
                if (r.body() == null || r.body().preferences == null) return;
                prefs.saveServerPrefs(r.body().preferences);
                in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.NoorMessagingService.syncTopics(app);
                in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders.sync(app);
            }

            @Override
            public void onFailure(@NonNull retrofit2.Call<dto.UserDto> c, @NonNull Throwable t) { }
        });
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasExtra(EXTRA_TAB)) openTab(intent.getIntExtra(EXTRA_TAB, HOME));
    }

    /** Paints the bar for the tab on screen (the pager has already moved). */
    private void select(int index) {
        if (current >= 0 && index != current) animateBar(index);
        current = index;
        applyNavPadding();

        // Stitch: current tab = deep-teal icon + label + 4dp dot (py-1 px-3);
        // others = warm-grey icon only (p-2.5).
        int on = ContextCompat.getColor(this, R.color.amber);
        int off = ContextCompat.getColor(this, R.color.text_muted);
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < tabs.length; i++) {
            boolean selected = i == index;
            // Home, Recite and Circles have two-tone icons: their own colours when selected.
            boolean twoTone = i == HOME || i == RECITE || i == GROUPS || i == CALENDAR;
            icons[i].setImageTintList(selected && twoTone ? null : ColorStateList.valueOf(selected ? on : off));
            labels[i].setVisibility(selected ? View.VISIBLE : View.GONE);
            dots[i].setVisibility(selected ? View.VISIBLE : View.GONE);
            if (selected) tabs[i].setPadding((int) (12 * dp), (int) (4 * dp), (int) (12 * dp), (int) (4 * dp));
            else tabs[i].setPadding((int) (10 * dp), (int) (10 * dp), (int) (10 * dp), (int) (10 * dp));
            tabs[i].setSelected(selected);
        }
    }

    /** The icons glide to their new places, the label fades in and the chosen icon pops. */
    private void animateBar(int index) {
        android.view.ViewGroup bar = b.bottomBar.getRoot();
        if (!Motion.enabled() || !bar.isLaidOut()) return;
        android.transition.TransitionSet set = new android.transition.TransitionSet()
                .addTransition(new android.transition.ChangeBounds())
                .addTransition(new android.transition.Fade(android.transition.Fade.IN));
        set.setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
        set.setDuration(240);
        set.setInterpolator(new androidx.interpolator.view.animation.FastOutSlowInInterpolator());
        set.excludeTarget(bar, true);                  // the bar itself stays put
        android.transition.TransitionManager.beginDelayedTransition(bar, set);
        Fx.pop(icons[index]);
    }

    // ── Floating bottom bar ───────────────────────────────────────────────

    /** 20dp above the gesture / nav bar; navSpace = everything the bar covers. */
    private void placeBottomBar() {
        View bar = b.bottomBar.getRoot();
        final int base = ((android.view.ViewGroup.MarginLayoutParams) bar.getLayoutParams()).bottomMargin;
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(bar, (v, insets) -> {
            int nav = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom;
            android.view.ViewGroup.MarginLayoutParams lp =
                    (android.view.ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = base + nav;
            v.setLayoutParams(lp);
            return insets;
        });
        bar.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int space = b.main.getHeight() - v.getTop();
            if (space != navSpace && space > 0) {
                navSpace = space;
                applyNavPadding();
            }
        });
        androidx.core.view.ViewCompat.requestApplyInsets(bar);
    }

    /** Height from the top of the floating bar to the bottom of the screen. */
    public int navSpace() { return navSpace; }

    /** Every tab the pager has made pads itself clear of the bar. */
    private void applyNavPadding() {
        for (Fragment f : getSupportFragmentManager().getFragments()) {
            if (f instanceof NavSpaceAware && f.getView() != null) ((NavSpaceAware) f).onNavSpace(navSpace);
        }
    }

    /** Ported tabs implement this to pad their scroll so the last card clears the bar. */
    public interface NavSpaceAware {
        void onNavSpace(int px);
    }

    /** Switch tabs from inside a screen (Home's group card → Ranks, avatar → Me). */
    public void openTab(int index) {
        if (index < 0 || index >= COUNT || pager == null) return;
        if (index == current) {
            // The tab you're on: back to the top of it.
            Fragment f = getSupportFragmentManager().findFragmentByTag("f" + index);   // ViewPager2's own tag
            if (f != null && Motion.toTop(f.getView())) Haptics.tick(this);
            return;
        }
        // Next door: slide. Further away: fade across, so it doesn't fly past every tab in between.
        boolean nextDoor = Math.abs(index - current) == 1;
        pager.setCurrentItem(index, nextDoor);
        if (!nextDoor) Motion.appear(pager);
    }

    @NonNull
    private static Fragment fragmentFor(int index) {
        switch (index) {
            case RECITE: return new LibraryFragment();
            case GROUPS: return new GroupsFragment();
            case RANKS: return new RanksFragment();
            case CALENDAR: return new IslamicCalendarFragment();
            case ME: return new MeFragment();
            default: return new HomeFragment();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_TAB, current);
    }
}
