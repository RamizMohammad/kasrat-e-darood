package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.SessionEnd;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.LoginActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.TextSize;

/**
 * Every v3 screen extends this: edge-to-edge bars, the screen transitions
 * (from the theme), and a trip to Login when the session has ended.
 */
public abstract class BaseActivity extends AppCompatActivity {

    private final Runnable sessionEnded = this::leaveIfSignedOut;
    private int textSize;
    /** Language and dark or light, as this screen was drawn. */
    @Nullable private String look;

    @Override
    protected void attachBaseContext(@NonNull Context base) {
        textSize = new AppPrefs(base).textSize();
        super.attachBaseContext(TextSize.wrap(base));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeInsets.edgeToEdge(this);
        look = look();
    }

    @NonNull
    private String look() {
        Configuration c = getResources().getConfiguration();
        return c.getLocales().get(0).getLanguage() + (c.uiMode & Configuration.UI_MODE_NIGHT_MASK);
    }

    /**
     * The manifest leaves language and theme to us. Chosen in the app: Restart is already showing
     * the new screen. Changed in the phone's settings: draw this one again, keeping its state.
     */
    @Override
    public void onConfigurationChanged(@NonNull Configuration c) {
        super.onConfigurationChanged(c);
        if (look == null || Restart.now() || Restart.leaving(this) || isFinishing() || look.equals(look())) return;
        look = look();
        onLook();
    }

    /** The phone's language or dark mode is different now. */
    protected void onLook() { recreate(); }

    @Override
    protected void onResume() {
        super.onResume();
        if (textSize != new AppPrefs(this).textSize()) recreate();      // changed in Settings, above this screen
        SessionEnd.listen(sessionEnded);
        leaveIfSignedOut();              // it may have ended while the app was in the background
    }

    @Override
    protected void onPause() {
        SessionEnd.stop(sessionEnded);
        super.onPause();
    }

    /** Screens shown before sign-in (language, login, register, forgot) return false. */
    protected boolean requiresSession() {
        return true;
    }

    private void leaveIfSignedOut() {
        if (!requiresSession() || isFinishing() || new TokenStore(this).isLoggedIn()
                || Guest.on(this) && GuestScreens.allow(this)) return;
        SessionEnd.stop(sessionEnded);
        if (Guest.on(this)) {                                        // a link led here: sign in, or go back
            startActivity(LoginActivity.fromGuest(this));
            finish();
            return;
        }
        Toast.makeText(getApplicationContext(), R.string.session_ended, Toast.LENGTH_LONG).show();
        startActivity(new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
