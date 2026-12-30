package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry;

import android.content.Context;
import android.os.Bundle;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.view.View;

import androidx.annotation.Nullable;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.ReminderReceiver;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.databinding.ActivityLanguageBinding;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.Nav;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * First run only: pick English, Hindi or Urdu. The choice is applied straight
 * away and Continue moves on to the welcome pages.
 *
 * Only three texts here depend on the language, so they fade over where they are: no screen is
 * opened or drawn again.
 */
public class LanguageActivity extends BaseActivity {

    private static final String STATE_PICK = "pick";

    private ActivityLanguageBinding b;
    @Nullable private String picked;
    /** The language of the words on the page now. */
    private String shown;
    private boolean dark;

    @Override
    protected boolean requiresSession() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityLanguageBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        EdgeInsets.padSystemBars(b.root, false);

        AppPrefs prefs = new AppPrefs(this);
        picked = savedInstanceState != null ? savedInstanceState.getString(STATE_PICK) : null;
        shown = getResources().getConfiguration().getLocales().get(0).getLanguage();
        dark = AppPrefs.isDark(this);

        b.langEn.setOnClickListener(v -> pick("en"));
        b.langHi.setOnClickListener(v -> pick("hi"));
        b.langUr.setOnClickListener(v -> pick("ur"));
        b.btnContinue.setOnClickListener(v -> {
            if (picked == null) return;
            Haptics.click(this);
            prefs.markLanguageChosen();
            Nav.next(this);
            finish();
        });
        render();
        if (savedInstanceState == null) Motion.enterStack(b.cards);
    }

    private void pick(String tag) {
        Haptics.tick(this);
        picked = tag;
        render();
        new AppPrefs(this).setLang(tag);
        words();
    }

    /** The page's words in the picked language. Quick taps: the last one wins. */
    private void words() {
        if (picked == null || picked.equals(shown)) return;
        if (!Motion.enabled()) {
            write();
            return;
        }
        View[] texts = {b.title, b.titleAll};
        for (View v : texts) v.animate().cancel();
        // Also right after opening, while Motion.enterStack still moves them: no delay, and to their place.
        b.titleAll.animate().alpha(0f).translationY(0f).setStartDelay(0).setDuration(120).withEndAction(null).start();
        b.title.animate().alpha(0f).translationY(0f).setStartDelay(0).setDuration(120).withEndAction(() -> {
            // A title of one line instead of two: the cards glide to their new place.
            TransitionManager.beginDelayedTransition(b.root, new ChangeBounds().setDuration(260));
            write();
            for (View v : texts) v.animate().alpha(1f).setDuration(260).withEndAction(null).start();
        }).start();
    }

    /** From a context of its own: this page's resources may get the new language a moment later. */
    private void write() {
        if (picked == null) return;
        shown = picked;
        Context words = ReminderReceiver.localized(this, picked);
        b.title.setText(words.getString(R.string.lang_title));
        b.titleAll.setText(words.getString(R.string.lang_sub));
        b.btnContinue.setText(words.getString(R.string.action_continue));
    }

    /** The language is already on the page; only a new dark or light needs it drawn again. */
    @Override
    protected void onLook() {
        if (dark != AppPrefs.isDark(this)) super.onLook();
    }

    private void render() {
        select(b.langEn, b.langEnCheck, "en".equals(picked));
        select(b.langHi, b.langHiCheck, "hi".equals(picked));
        select(b.langUr, b.langUrCheck, "ur".equals(picked));
        b.btnContinue.setEnabled(picked != null);
    }

    private static void select(View card, View check, boolean on) {
        card.setSelected(on);
        check.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_PICK, picked);
    }
}
