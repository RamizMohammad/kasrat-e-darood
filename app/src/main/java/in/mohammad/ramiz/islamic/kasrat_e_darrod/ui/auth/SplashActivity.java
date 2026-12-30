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
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SplashLogoView;

/**
 * Launcher. The Android 12+ system splash shows the mark on teal (Theme.Kasrat.Starting);
 * this activity picks up from there (SplashLogoView: the tasbih arriving bead by bead
 * around the mosque; then the name, the tagline and the durood), checks the device and warms the cache meanwhile, then routes on. A tap skips.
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

        getWindow().setBackgroundDrawable(new ColorDrawable(SplashLogoView.GROUND));
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(false);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightNavigationBars(false);
        setContentView(R.layout.activity_splash);
        placeWords();

        SplashLogoView logo = findViewById(R.id.splash_logo);
        findViewById(R.id.splash_root).setOnClickListener(x -> {
            if (!blocked) logo.finishNow();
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
            logo.post(this::go);
            return;
        }
        logo.post(() -> {
            logo.play(this::go);
            revealWords();
        });
    }

    /** The name and tagline just below the tassel; the durood near the bottom. */
    private void placeWords() {
        View root = findViewById(R.id.splash_root);
        View words = findViewById(R.id.splash_words);
        View durood = findViewById(R.id.splash_durood);
        SplashLogoView logo = findViewById(R.id.splash_logo);
        float dp = getResources().getDisplayMetrics().density;
        int space = durood.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            int bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            durood.setPadding(durood.getPaddingLeft(), 0, durood.getPaddingRight(), space + bottom);
            return insets;
        });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            float tassel = logo.getHeight() * SplashLogoView.MARK_Y + 226 * logo.finalScale();
            words.setTranslationY(tassel + 28 * dp);
        });
    }

    /** The name, the tagline, then the durood, each rising a little. */
    private void revealWords() {
        float dp = getResources().getDisplayMetrics().density;
        int[] ids = {R.id.splash_title, R.id.splash_tagline, R.id.splash_durood};
        long[] at = {1200, 1320, 1480};
        for (int i = 0; i < ids.length; i++) {
            View v = findViewById(ids[i]);
            if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                v.setAlpha(1f);
                continue;
            }
            v.setTranslationY(14 * dp);
            v.animate().alpha(1f).translationY(0f).setStartDelay(at[i]).setDuration(500)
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
