package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Rules;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.LoginActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.DetailsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.LanguageActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.GoalActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.RulesActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry.WelcomeActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * Where the app opens. The first time: Language, Welcome, then signing in or going on as a guest
 * (data/Guest), a daily target, Home. After signing in: the rules, once per account, and for a new account
 * "About you". Who is already signed in after an update is only asked about the rules, once.
 */
public final class Router {

    private Router() { }

    @NonNull
    public static Intent start(@NonNull Context ctx) {
        AppPrefs prefs = new AppPrefs(ctx);
        boolean signedIn = new TokenStore(ctx).isLoggedIn();
        if (signedIn && !prefs.languageChosen()) {
            // Upgrading from v2: keep their language, don't re-onboard.
            prefs.markLanguageChosen();
            prefs.markOnboardingDone();
        }
        Intent next;
        if (!prefs.languageChosen()) {
            next = new Intent(ctx, LanguageActivity.class);
        } else if (Guest.on(ctx)) {
            next = new Intent(ctx, prefs.onboardingDone() ? MainActivity.class : GoalActivity.class);
        } else if (!signedIn) {
            next = new Intent(ctx, prefs.welcomeSeen() ? LoginActivity.class : WelcomeActivity.class);
        } else if (!Rules.agreed(ctx)) {
            next = new Intent(ctx, RulesActivity.class);
        } else if (DetailsActivity.needed(ctx)) {
            next = new Intent(ctx, DetailsActivity.class);
        } else if (!prefs.onboardingDone()) {
            next = new Intent(ctx, GoalActivity.class);
        } else {
            next = new Intent(ctx, MainActivity.class);
        }
        return next.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    /** After a successful sign-in or registration. */
    @NonNull
    public static Intent afterSignIn(@NonNull Context ctx) {
        return start(ctx);
    }
}
