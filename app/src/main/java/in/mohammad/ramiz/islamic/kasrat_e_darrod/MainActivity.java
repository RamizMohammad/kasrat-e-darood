package in.mohammad.ramiz.islamic.kasrat_e_darrod;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Chosen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.HiddenPeople;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrefsSync;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Rules;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.databinding.ActivityMainBinding;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.NoorMessagingService;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.PushToken;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.GuestCounts;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.Restart;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.Router;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.DetailsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.GroupsFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.HomeFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.PrayerFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.TasbihFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.PendingOpen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.MeFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.update.AppUpdates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.TextSize;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import java.util.List;

/**
 * Shell: Home · Tasbih · Prayer · Groups · Me. The bar is always there with a word under every
 * picture. Swiping moves between tabs too, except on Tasbih, where a tap that slides a little
 * must still count and never change the page. It opens without signing in too (data/Guest).
 *
 * The Islamic calendar and everyone's board, once tabs, open from Home and Groups (HostActivity).
 */
public class MainActivity extends BaseActivity {

    private static final String STATE_TAB = "tab";
    private static final String EXTRA_TAB = "open_tab";
    public static final int TAB_HOME = 0, TAB_TASBIH = 1, TAB_PRAYER = 2, TAB_GROUPS = 3, TAB_ME = 4;
    private static final int COUNT = 5;

    /** Tabs that need to stay clear of the bar pad themselves by this much. */
    public interface NavSpaceAware {
        void onNavSpace(int px);
    }

    /** Brings the main screen to the front on this tab, closing whatever is above it. */
    @NonNull
    public static Intent tab(@NonNull Context ctx, int tab) {
        return new Intent(ctx, MainActivity.class).putExtra(EXTRA_TAB, tab)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static int lastTab = TAB_HOME;

    /** For ui/base/Restart: opens on the tab that was open. */
    @NonNull
    public static Intent onLastTab(@NonNull Intent main) { return main.putExtra(EXTRA_TAB, lastTab); }

    private ActivityMainBinding b;
    private View[] tabs;
    private ImageView[] icons;
    private TextView[] labels;
    private int navSpace, current = -1;
    private ViewPager2 pager;

    private final ActivityResultLauncher<String> notifPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> { });

    /** Tab names for Analytics, in the order of the tabs. */
    private static final String[] NAMES = {"home", "tasbih", "prayer", "groups", "me"};

    private final AppUpdates updates = new AppUpdates(this, this::counting);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Rules.agreed(this) || DetailsActivity.needed(this)) {      // opened past the splash, before that
            startActivity(Router.start(this));
            finish();
            return;
        }
        b = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        placeBottomBar();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { back(); }
        });

        tabs = new View[]{b.bottomBar.tabHome, b.bottomBar.tabTasbih, b.bottomBar.tabPrayer,
                b.bottomBar.tabGroups, b.bottomBar.tabMe};
        icons = new ImageView[]{b.bottomBar.iconHome, b.bottomBar.iconTasbih, b.bottomBar.iconPrayer,
                b.bottomBar.iconGroups, b.bottomBar.iconMe};
        labels = new TextView[]{b.bottomBar.labelHome, b.bottomBar.labelTasbih, b.bottomBar.labelPrayer,
                b.bottomBar.labelGroups, b.bottomBar.labelMe};
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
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

        int start = savedInstanceState != null ? savedInstanceState.getInt(STATE_TAB, TAB_HOME)
                : getIntent().getIntExtra(EXTRA_TAB, TAB_HOME);
        start = Math.max(0, Math.min(COUNT - 1, start));
        pager.setCurrentItem(start, false);
        select(start);

        PushToken.register(this);
        Reminders.sync(this);
        PrefsSync.push(this);
        Rules.push(this);
        HiddenPeople.refresh(this);
        fetchServerPrefs();
        // An invite link or a tapped notification that started the app.
        if (savedInstanceState == null && !Restart.now()) {
            PendingOpen.open(this);
            GuestCounts.offer(this);
            // One question at a time: about a new version from the second start on.
            if (!askAboutNotifications()) updates.offer();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pager != null) updates.check();
    }

    @Override
    protected void onDestroy() {
        updates.stop();
        super.onDestroy();
    }

    /** Says what for, once, before Android asks. True when it asked. */
    private boolean askAboutNotifications() {
        AppPrefs prefs = new AppPrefs(this);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || prefs.notificationsAsked()
                || ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return false;
        prefs.markNotificationsAsked();
        KasratDialog.with(this).icon(R.drawable.ic_d_bell).title(R.string.na_title).body(R.string.na_body)
                .primary(R.string.na_yes, d -> {
                    d.dismiss();
                    notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);
                })
                .secondary(R.string.si_later, null).show();
        return true;
    }

    /** Signed in before 3.0.5: the reminder and push switches are only on the server. Read them once. */
    private void fetchServerPrefs() {
        Context app = getApplicationContext();
        AppPrefs prefs = new AppPrefs(app);
        if (prefs.serverPrefsKnown() || Guest.on(app)) return;
        ApiClient.get(app).me().enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) {
                if (r.body() == null || r.body().preferences == null) return;
                prefs.saveServerPrefs(r.body().preferences);
                PrefsSync.take(app, r.body().preferences);
                NoorMessagingService.syncTopics(app);
                Reminders.sync(app);
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) { }
        });
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        if (!intent.hasExtra(EXTRA_TAB)) return;
        int tab = intent.getIntExtra(EXTRA_TAB, TAB_HOME);
        if (tab != current) openTab(tab);
    }

    // ── Tabs ────────────────────────────────────────────────────────────────

    /** Paints the bar for the tab on screen (the pager has already moved). */
    private void select(int index) {
        boolean moved = current >= 0 && index != current;
        if (index != current) Monitor.tab(NAMES[index]);
        current = lastTab = index;
        applyNavPadding();
        int on = ContextCompat.getColor(this, R.color.d_accent), off = ContextCompat.getColor(this, R.color.d_text2);
        for (int i = 0; i < tabs.length; i++) {
            boolean sel = i == index;
            tabs[i].setSelected(sel);
            tabs[i].setBackgroundResource(sel ? R.drawable.bg_d_nav_on : 0);
            TextSize.cap(labels[i], 17);                  // five words have to fit beside each other
            icons[i].setImageTintList(ColorStateList.valueOf(sel ? on : off));
            labels[i].setTextColor(sel ? on : off);
        }
        if (moved) Fx.pop(icons[index]);

        boolean tasbih = index == TAB_TASBIH;
        pager.setUserInputEnabled(!tasbih);
        paintBars();
        if (tasbih && new AppPrefs(this).keepScreenOn()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    /** While counting, the Tasbih tab is green up to the top of the screen: light clock and battery there. */
    public void paintBars() {
        boolean green = counting();
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(!green && !AppPrefs.isDark(this));
    }

    /** In the middle of a tasbih: nothing may cover the page. */
    private boolean counting() {
        Fragment f = current == TAB_TASBIH ? shown(TAB_TASBIH) : null;
        return f instanceof TasbihFragment && ((TasbihFragment) f).counting();
    }

    // ── Back ────────────────────────────────────────────────────────────────

    /** Never straight out of the app: first what is open on this tab, then Home, then "Close the app?". */
    private void back() {
        Fragment f = shown(current);
        if (current == TAB_TASBIH && f instanceof TasbihFragment
                && ((TasbihFragment) f).back(() -> openTab(TAB_HOME))) return;
        if (current != TAB_HOME) {
            openTab(TAB_HOME);
            return;
        }
        List<String> recent = Chosen.recent(this);
        if (recent.isEmpty()) askToClose(0);
        else OfflineStore.get(this).tasbih(recent.get(0), t -> askToClose(t == null ? 0 : t.count));
    }

    private void askToClose(int unsaved) {
        if (isFinishing() || isDestroyed()) return;
        KasratDialog.with(this).title(R.string.x_title)
                .body(unsaved > 0 ? getString(R.string.x_unsaved, Numbers.format(unsaved)) : getString(R.string.x_body))
                .primary(R.string.x_stay, KasratDialog::dismiss)
                .secondary(R.string.x_close, this::finish).show();
    }

    /** Volume keys count on the Tasbih tab, so the phone can stay in a pocket. */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (current == TAB_TASBIH && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            Fragment f = shown(TAB_TASBIH);
            if (f instanceof TasbihFragment && ((TasbihFragment) f).takesKeys()) {
                if (event.getRepeatCount() == 0) ((TasbihFragment) f).tap();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    /** Without this the volume panel still appears when the key is let go. */
    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        Fragment f = current == TAB_TASBIH ? shown(TAB_TASBIH) : null;
        if (f instanceof TasbihFragment && ((TasbihFragment) f).takesKeys()
                && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Nullable
    private Fragment shown(int index) {
        return getSupportFragmentManager().findFragmentByTag("f" + index);      // ViewPager2's own tag
    }

    /** Switch tabs from inside a screen (a tile on Home, the prayer card). */
    public void openTab(int index) {
        if (index < 0 || index >= COUNT || pager == null) return;
        if (index == current) {
            // The tab you're on: back to the top of it.
            Fragment f = shown(index);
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
            case TAB_TASBIH: return new TasbihFragment();
            case TAB_PRAYER: return new PrayerFragment();
            case TAB_GROUPS: return new GroupsFragment();
            case TAB_ME: return new MeFragment();
            default: return new HomeFragment();
        }
    }

    // ── Bottom bar ──────────────────────────────────────────────────────────

    /** Full width, padded clear of the gesture / nav bar; navSpace = its whole height. */
    private void placeBottomBar() {
        View bar = b.bottomBar.getRoot();
        int base = bar.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(bar, (v, insets) -> {
            int nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), base + nav);
            return insets;
        });
        bar.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int space = b.main.getHeight() - v.getTop();
            if (space != navSpace && space > 0) {
                navSpace = space;
                v.post(this::applyNavPadding);            // not in the middle of a layout pass
            }
        });
        ViewCompat.requestApplyInsets(bar);
    }

    /** Height from the top of the bar to the bottom of the screen. */
    public int navSpace() { return navSpace; }

    /** Every tab the pager has made pads itself clear of the bar. */
    private void applyNavPadding() {
        for (Fragment f : getSupportFragmentManager().getFragments()) {
            if (f instanceof NavSpaceAware && f.getView() != null) ((NavSpaceAware) f).onNavSpace(navSpace);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_TAB, current);
    }
}
