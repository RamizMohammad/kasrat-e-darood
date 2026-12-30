package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base;

import android.app.Activity;

import androidx.annotation.NonNull;

import java.util.Set;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.GoalActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.RulesActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.help.HelpActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.CityActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.DuaActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.QiblaActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.RamadanActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.AddCountActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.ChooseDaroodActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.RecitationDetailActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library.SavedActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.DeveloperInfoActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.HistoryActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.settings.SettingsActivity;

/**
 * The screens that work without signing in. Any other one leads to the sign-in page, so a
 * screen that is new and not listed here is safe by default.
 */
final class GuestScreens {
    private static final Set<Class<? extends Activity>> OPEN = Set.of(MainActivity.class, GoalActivity.class,
            RulesActivity.class, HelpActivity.class, CityActivity.class, QiblaActivity.class, DuaActivity.class, RamadanActivity.class,
            AddCountActivity.class, ChooseDaroodActivity.class, RecitationDetailActivity.class, SavedActivity.class,
            DeveloperInfoActivity.class, HistoryActivity.class, SettingsActivity.class);

    private GuestScreens() { }

    static boolean allow(@NonNull Activity a) {
        return OPEN.contains(a.getClass()) || a instanceof HostActivity && !((HostActivity) a).needsAccount();
    }
}
