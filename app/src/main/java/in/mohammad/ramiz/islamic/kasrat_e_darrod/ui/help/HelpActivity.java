package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.help;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.SignInAsk;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.Restart;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.JoinCircleActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.QiblaActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.AddCountActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings.Languages;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings.SettingsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Links;

/** "What do you want to do?" Each line opens the screen that does it. */
public final class HelpActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_help);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        go(R.id.help_count, () -> startActivity(MainActivity.tab(this, MainActivity.TAB_TASBIH)));
        go(R.id.help_add, () -> startActivity(AddCountActivity.intent(this, null)));
        go(R.id.help_join, () -> {
            if (!SignInAsk.needed(this, R.string.si_groups)) startActivity(new Intent(this, JoinCircleActivity.class));
        });
        go(R.id.help_qibla, () -> startActivity(new Intent(this, QiblaActivity.class)));
        go(R.id.help_prayer, () -> startActivity(MainActivity.tab(this, MainActivity.TAB_PRAYER)));
        go(R.id.help_text, () -> startActivity(new Intent(this, SettingsActivity.class)));
        go(R.id.help_language, () -> Languages.pick(this));
        go(R.id.help_write, () -> Links.write(this));
        if (savedInstanceState != null) return;
        Motion.enterStack(findViewById(R.id.help_column));
        Restart.scrollBack(findViewById(R.id.help_scroll));
    }

    private void go(int id, @NonNull Runnable open) {
        findViewById(id).setOnClickListener(v -> {
            Haptics.tick(this);
            open.run();
        });
    }
}
