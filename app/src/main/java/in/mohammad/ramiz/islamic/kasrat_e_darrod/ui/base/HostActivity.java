package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.calendar.IslamicCalendarFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.ranks.RanksFragment;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;

/** Shows a screen that used to be a tab, with "Back" above it: the Islamic calendar, everyone's board. */
public final class HostActivity extends BaseActivity {
    public static final String CALENDAR = "calendar", EVERYONE = "everyone";
    private static final String EXTRA = "screen";

    @NonNull
    public static Intent intent(@NonNull Context ctx, @NonNull String screen) {
        return new Intent(ctx, HostActivity.class).putExtra(EXTRA, screen);
    }

    /** The calendar is only this phone's; everyone's board is not. */
    boolean needsAccount() { return EVERYONE.equals(getIntent().getStringExtra(EXTRA)); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_host);
        EdgeInsets.padTop(findViewById(R.id.bar));
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        if (savedInstanceState == null) {
            Fragment f = needsAccount()
                    ? new RanksFragment() : new IslamicCalendarFragment();
            getSupportFragmentManager().beginTransaction().replace(R.id.host, f).commitNow();
        }
        // The bar above already clears the status bar; the screen only has the gesture bar to clear.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.host), (v, in) -> {
            Fragment f = getSupportFragmentManager().findFragmentById(R.id.host);
            int bottom = in.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            if (f instanceof MainActivity.NavSpaceAware && f.getView() != null) {
                ((MainActivity.NavSpaceAware) f).onNavSpace(bottom);
            }
            return new WindowInsetsCompat.Builder(in)
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.NONE)
                    .setInsets(WindowInsetsCompat.Type.captionBar(), Insets.NONE)
                    .build();
        });
    }
}
