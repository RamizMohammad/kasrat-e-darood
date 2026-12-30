package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRingView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupLook;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.Nav;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/** Three short pages the first time. They lead into the app without signing in; who has an account can sign in. */
public final class WelcomeActivity extends BaseActivity {

    private static final int[] TITLES = {R.string.w_1, R.string.w_2, R.string.w_3};
    private static final int[] TEXTS = {R.string.w_1_sub, R.string.w_2_sub, R.string.w_3_sub};
    private static final int[] ART = {R.id.art_1, R.id.art_2, R.id.art_3};
    private static final int[] DOTS = {R.id.dot_0, R.id.dot_1, R.id.dot_2};

    private int page;

    @Override protected boolean requiresSession() { return false; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);
        EdgeInsets.padTop(findViewById(R.id.welcome_top));
        EdgeInsets.padBottom(findViewById(R.id.root), false);
        GroupLook.lightBars(this, false);
        ((BeadRingView) findViewById(R.id.art_beads)).setCount(24, 33, false);
        ((BeadRingView) findViewById(R.id.art_family)).setCount(85, 100, false);
        findViewById(R.id.btn_skip).setOnClickListener(v -> done(false));
        findViewById(R.id.btn_have).setOnClickListener(v -> done(true));
        findViewById(R.id.btn_next).setOnClickListener(v -> {
            Haptics.tick(this);
            if (page < TITLES.length - 1) show(page + 1, true);
            else done(false);
        });
        getOnBackPressedDispatcher().addCallback(this, back);
        show(savedInstanceState == null ? 0 : savedInstanceState.getInt("page"), false);
    }

    private final OnBackPressedCallback back = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() { show(page - 1, true); }
    };

    private void show(int to, boolean slide) {
        int dir = Integer.compare(to, page);
        page = to;
        back.setEnabled(page > 0);
        for (int i = 0; i < ART.length; i++) {
            findViewById(ART[i]).setVisibility(i == page ? View.VISIBLE : View.GONE);
            findViewById(DOTS[i]).setSelected(i == page);
        }
        findViewById(R.id.welcome_dots).setContentDescription(getString(R.string.w_page_cd, page + 1));
        TextView title = findViewById(R.id.welcome_title);
        title.setText(TITLES[page]);
        ((TextView) findViewById(R.id.welcome_text)).setText(TEXTS[page]);
        ((TextView) findViewById(R.id.btn_next)).setText(page == TITLES.length - 1 ? R.string.w_start : R.string.action_continue);
        if (!slide) return;
        Motion.slideIn(findViewById(R.id.welcome_words), dir);
        Motion.appear(findViewById(ART[page]));
        title.announceForAccessibility(title.getText());
    }

    private void done(boolean signIn) {
        new AppPrefs(this).markWelcomeSeen();
        if (!signIn) Guest.start(this);
        Nav.next(this);
        finish();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("page", page);
    }
}
