package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.BuildConfig;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Prefetch;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.security.Integrity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.Router;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SplashSkyView;

/**
 * Launcher. The Android 12+ system splash shows the mark on the night colour
 * (Theme.Kasrat.Starting); this activity picks up from there with the animated scene
 * (SplashSkyView: the tasbih counted bead by bead around the mosque, Bismillah, the
 * durood), checks the device and warms the cache meanwhile, then routes on. A tap skips.
 */
@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {

    private static final String PREFS = "kasrat_security";
    private static final String KEY_ROOT_WARNED = "root_warned_version";

    private boolean left;
    private boolean blocked;          // a security dialog is up: no skipping past it

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen splash = SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        // Hand over from the system splash straight away, with no fade: same colour, same mark.
        splash.setOnExitAnimationListener(v -> v.remove());

        getWindow().setBackgroundDrawable(new ColorDrawable(SplashSkyView.NIGHT));
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(false);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightNavigationBars(false);
        setContentView(R.layout.activity_splash);
        placeWords();

        SplashSkyView sky = findViewById(R.id.splash_sky);
        findViewById(R.id.splash_root).setOnClickListener(x -> {
            if (!blocked) sky.finishNow();
        });

        Integrity.Status status = Integrity.check(this);
        if (status == Integrity.Status.TAMPERED) {
            // A modified copy or a hooked process: never keep a session here.
            blocked = true;
            new TokenStore(this).clear();
            KasratDialog.with(this).icon(R.drawable.ic_ph_lock)
                    .title(R.string.security_tampered_title).body(R.string.security_tampered_body)
                    .cancelable(false)
                    .primary(R.string.security_close, d -> {
                        d.dismiss();
                        finishAndRemoveTask();
                    })
                    .show();
            return;
        }

        boolean opens = savedInstanceState == null
                && in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.PendingOpen.capture(this, getIntent());

        // Start the first requests now, in parallel with the splash and routing.
        Prefetch.warm(this);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (status == Integrity.Status.ROOTED
                && prefs.getInt(KEY_ROOT_WARNED, 0) != BuildConfig.VERSION_CODE) {
            // Once per app version: tell them, then carry on.
            blocked = true;
            KasratDialog.with(this).icon(R.drawable.ic_ph_lock)
                    .title(R.string.security_rooted_title).body(R.string.security_rooted_body)
                    .cancelable(false)
                    .primary(R.string.security_rooted_continue, d -> {
                        d.dismiss();
                        prefs.edit().putInt(KEY_ROOT_WARNED, BuildConfig.VERSION_CODE).apply();
                        go();
                    })
                    .show();
            return;
        }

        if (opens) {                       // a link or a notification: skip the scene
            sky.post(this::go);
            return;
        }
        sky.post(() -> {
            sky.play(this::go);
            revealWords();
        });
    }

    /** Bismillah under the status bar; the words just below the tasbih's tassel. */
    private void placeWords() {
        View root = findViewById(R.id.splash_root);
        View bismillah = findViewById(R.id.splash_bismillah);
        View words = findViewById(R.id.splash_words);
        SplashSkyView sky = findViewById(R.id.splash_sky);
        float dp = getResources().getDisplayMetrics().density;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            bismillah.setTranslationY(top + 40 * dp);
            return insets;
        });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            float k = sky.finalScale();
            float tassel = sky.getHeight() * SplashSkyView.MARK_Y + 226 * k;   // bottom of the tassel
            words.setTranslationY(tassel + 28 * dp);
        });
    }

    /** Bismillah first, then the durood, the name and the tagline, each rising a little. */
    private void revealWords() {
        float dp = getResources().getDisplayMetrics().density;
        int[] ids = {R.id.splash_bismillah, R.id.splash_durood, R.id.splash_title, R.id.splash_tagline};
        long[] at = {450, 1050, 1350, 1550};
        for (int i = 0; i < ids.length; i++) {
            View v = findViewById(ids[i]);
            if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                v.setAlpha(1f);
                continue;
            }
            float base = v.getTranslationY();
            v.setTranslationY(base + 14 * dp);
            v.animate().alpha(1f).translationY(base).setStartDelay(at[i]).setDuration(600)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        }
    }

    private void go() {
        if (left || isFinishing()) return;
        left = true;
        startActivity(Router.start(this));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, android.R.anim.fade_out);
        } else {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }
        finish();
    }
}
