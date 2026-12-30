package in.mohammad.ramiz.islamic.kasrat_e_darrod.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

/** App-wide UI settings: language + dark mode, persisted in SharedPreferences. */
public final class AppPrefs {
    private static final String PREFS = "noor_settings";
    private static final String KEY_LANG = "lang";
    private static final String KEY_NIGHT = "night_mode";
    private static final String KEY_LANG_CHOSEN = "lang_chosen";
    private static final String KEY_ONBOARDED = "onboarding_done";
    private static final String KEY_WELCOME = "welcome_seen";
    private static final String KEY_TEXT = "text_size";

    private final SharedPreferences prefs;

    public AppPrefs(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // --- Language (en | hi | ur) ---
    public String lang() { return prefs.getString(KEY_LANG, "en"); }

    public void setLang(String tag) {
        prefs.edit().putString(KEY_LANG, tag).apply();
        applyLanguage(tag);
    }

    /** Apply a language tag as the app's per-app locale (persisted by AppCompat). */
    public static void applyLanguage(String tag) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));
    }

    // --- First run ---
    /** True once the user picked a language on the first-run screen (or upgraded from v2). */
    public boolean languageChosen() { return prefs.getBoolean(KEY_LANG_CHOSEN, false); }
    public void markLanguageChosen() { prefs.edit().putBoolean(KEY_LANG_CHOSEN, true).apply(); }

    /** The three pages before signing in. Who got as far as a daily target before has seen enough. */
    public boolean welcomeSeen() { return prefs.getBoolean(KEY_WELCOME, onboardingDone()); }
    public void markWelcomeSeen() { prefs.edit().putBoolean(KEY_WELCOME, true).apply(); }

    /** True once the daily target was chosen on this phone (up to 3.1.1: onboarding finished). */
    public boolean onboardingDone() { return prefs.getBoolean(KEY_ONBOARDED, false); }
    public void markOnboardingDone() { prefs.edit().putBoolean(KEY_ONBOARDED, true).apply(); }

    private static final String KEY_NOTIF_ASKED = "notifications_asked";
    public boolean notificationsAsked() { return prefs.getBoolean(KEY_NOTIF_ASKED, false); }
    public void markNotificationsAsked() { prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply(); }

    // --- Crashes, use and speed sent to Firebase (monitor/Monitor) ---
    private static final String KEY_SHARE = "share_usage";
    public boolean shareUsage() { return prefs.getBoolean(KEY_SHARE, true); }
    public void setShareUsage(boolean on) { prefs.edit().putBoolean(KEY_SHARE, on).apply(); }

    // --- Text size (util/TextSize): 0 normal, 1 large, 2 largest ---
    public int textSize() { return prefs.getInt(KEY_TEXT, 0); }
    public void setTextSize(int size) { prefs.edit().putInt(KEY_TEXT, size).apply(); }

    // ── Prayer times (also saved on the server; this copy works offline) ──
    private static final String KEY_PRAYER_METHOD = "prayer_method";
    private static final String KEY_PRAYER_SCHOOL = "prayer_school";

    /** AlAdhan calculation method id (1 = Karachi, the default). */
    public int prayerMethod() { return prefs.getInt(KEY_PRAYER_METHOD, 1); }

    /** 0 = Shafi, 1 = Hanafi (affects Asr). */
    public int prayerSchool() { return prefs.getInt(KEY_PRAYER_SCHOOL, 1); }

    public void setPrayer(int method, int school) {
        prefs.edit().putInt(KEY_PRAYER_METHOD, method).putInt(KEY_PRAYER_SCHOOL, school).apply();
    }

    // ── Theme (Phase D): 0 = Light, 1 = Dark, 2 = follow the phone ──────────
    public static final int THEME_LIGHT = 0, THEME_DARK = 1, THEME_SYSTEM = 2;
    private static final String KEY_THEME = "theme_mode";

    public int theme() { return prefs.getInt(KEY_THEME, THEME_LIGHT); }

    public void setTheme(int mode) {
        prefs.edit().putInt(KEY_THEME, mode).apply();
        applyTheme(mode);
    }

    /** Sets AppCompat's night mode. For a screen on show use ui/base/Restart around it. */
    public static void applyTheme(int mode) {
        AppCompatDelegate.setDefaultNightMode(mode == THEME_DARK ? AppCompatDelegate.MODE_NIGHT_YES
                : mode == THEME_SYSTEM ? AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                : AppCompatDelegate.MODE_NIGHT_NO);
    }

    /** True when the screen is showing the dark theme right now. */
    public static boolean isDark(@androidx.annotation.NonNull android.content.Context ctx) {
        int ui = ctx.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return ui == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    // ── Daily intention (Home ring) ───────────────────────────────────────
    private static final String KEY_INTENTION = "daily_intention";

    /** Darood a day the user aims for; only on this phone. */
    public int dailyIntention() { return prefs.getInt(KEY_INTENTION, 1000); }

    public void setDailyIntention(int n) { prefs.edit().putInt(KEY_INTENTION, n).apply(); }

    // ── Ramadan (also on the account: data/PrefsSync) ─────────────────────
    private static final String KEY_R_TARGET = "ramadan_target", KEY_SEHRI = "ramadan_sehri",
            KEY_SEHRI_BEFORE = "ramadan_sehri_before", KEY_IFTAR = "ramadan_iftar";

    /** Darood a day in Ramadan; 0 = as on other days. */
    public int ramadanTarget() { return prefs.getInt(KEY_R_TARGET, 0); }
    public void setRamadanTarget(int n) { prefs.edit().putInt(KEY_R_TARGET, n).apply(); }

    public boolean sehriAlert() { return prefs.getBoolean(KEY_SEHRI, false); }
    public void setSehriAlert(boolean on) { prefs.edit().putBoolean(KEY_SEHRI, on).apply(); }

    /** Minutes before sehri ends. */
    public int sehriBefore() { return prefs.getInt(KEY_SEHRI_BEFORE, 45); }
    public void setSehriBefore(int min) { prefs.edit().putInt(KEY_SEHRI_BEFORE, min).apply(); }

    public boolean iftarAlert() { return prefs.getBoolean(KEY_IFTAR, false); }
    public void setIftarAlert(boolean on) { prefs.edit().putBoolean(KEY_IFTAR, on).apply(); }

    public void setRamadan(int target, boolean sehri, int before, boolean iftar) {
        prefs.edit().putInt(KEY_R_TARGET, target).putBoolean(KEY_SEHRI, sehri)
                .putInt(KEY_SEHRI_BEFORE, before).putBoolean(KEY_IFTAR, iftar).apply();
    }

    private boolean ramadanTargetNow() {
        return ramadanTarget() > 0
                && in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Ramadan.is(java.time.LocalDate.now());
    }

    /** Today's target: Ramadan can have its own. */
    public int targetToday() { return ramadanTargetNow() ? ramadanTarget() : dailyIntention(); }

    /** Changes the target that counts today. True when that is the Ramadan one. */
    public boolean setTargetToday(int n) {
        boolean ramadan = ramadanTargetNow();
        if (ramadan) setRamadanTarget(n);
        else setDailyIntention(n);
        return ramadan;
    }

    private static final String KEY_UNSENT = "extras_unsent", KEY_CHANGE = "extras_change";

    /** {@code setBefore}: a choice was made in a version that couldn't send it. */
    public boolean unsent(boolean setBefore) {
        return prefs.getBoolean(KEY_UNSENT, setBefore || prefs.contains(KEY_NUDGES));
    }
    public void markUnsent() {
        prefs.edit().putBoolean(KEY_UNSENT, true).putInt(KEY_CHANGE, unsentChange() + 1).apply();
    }
    public int unsentChange() { return prefs.getInt(KEY_CHANGE, 0); }
    public void markSent(int change) {
        if (change == unsentChange()) prefs.edit().putBoolean(KEY_UNSENT, false).apply();
    }

    // ── Phase 7c · Settings → Recitation / Reminders (this phone only) ────
    private static final String KEY_TASBIH_TARGET = "tasbih_target";
    private static final String KEY_SOUND = "sound";
    private static final String KEY_HAPTICS = "haptics";
    private static final String KEY_KEEP_ON = "keep_screen_on";
    private static final String KEY_FRIDAY = "friday_reminder";
    private static final String KEY_NUDGES = "prayer_nudges";
    private static final String KEY_NOTIF_SEEN = "notifications_seen";

    /** The lap a new tasbih starts with (each recitation then remembers its own). */
    public int tasbihTarget() { return prefs.getInt(KEY_TASBIH_TARGET, 33); }
    public void setTasbihTarget(int n) { prefs.edit().putInt(KEY_TASBIH_TARGET, n).apply(); }

    /** A click on each tasbih count. Off unless wanted: counting is quiet. */
    public boolean sound() { return prefs.getBoolean(KEY_SOUND, false); }
    public void setSound(boolean on) { prefs.edit().putBoolean(KEY_SOUND, on).apply(); }

    /** Vibration on taps, logs and errors. */
    public boolean haptics() { return prefs.getBoolean(KEY_HAPTICS, true); }
    public void setHaptics(boolean on) { prefs.edit().putBoolean(KEY_HAPTICS, on).apply(); }

    /** Keep the screen awake on the tasbih counter. */
    public boolean keepScreenOn() { return prefs.getBoolean(KEY_KEEP_ON, true); }
    public void setKeepScreenOn(boolean on) { prefs.edit().putBoolean(KEY_KEEP_ON, on).apply(); }

    private static final String KEY_REM_ON = "reminder_on", KEY_REM_TIME = "reminder_time", KEY_REM_DAYS = "reminder_days";

    /** The daily reminder is kept on the server; this copy lets the phone schedule it. */
    public boolean serverPrefsKnown() { return prefs.contains(KEY_REM_ON) && prefs.contains(KEY_N_ACTIVITY); }
    public boolean reminderOn() { return prefs.getBoolean(KEY_REM_ON, false); }
    @androidx.annotation.NonNull
    public String reminderTime() { return prefs.getString(KEY_REM_TIME, "21:00"); }
    /** Digits 0 (Monday) … 6 (Sunday). */
    @androidx.annotation.NonNull
    public String reminderDays() { return prefs.getString(KEY_REM_DAYS, "0123456"); }

    private static final String KEY_N_ACTIVITY = "notify_activity", KEY_N_SYSTEM = "notify_system";

    /** Settings → Notifications. These two are FCM topics, so the phone itself has to know them. */
    public boolean notifyActivity() { return prefs.getBoolean(KEY_N_ACTIVITY, true); }
    public boolean notifySystem() { return prefs.getBoolean(KEY_N_SYSTEM, true); }

    /** Copies what the phone acts on from your settings on the server. */
    public void saveServerPrefs(@androidx.annotation.Nullable in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto.Preferences p) {
        if (p == null) return;
        SharedPreferences.Editor e = prefs.edit();
        in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto.Reminders r = p.reminders;
        if (r != null) {
            StringBuilder days = new StringBuilder();
            if (r.days == null) days.append("0123456");
            else for (Integer d : r.days) if (d != null) days.append(d);
            e.putBoolean(KEY_REM_ON, r.enabled).putString(KEY_REM_TIME, r.time == null ? "21:00" : r.time)
                    .putString(KEY_REM_DAYS, days.toString());
        }
        if (p.notify != null) {
            e.putBoolean(KEY_N_ACTIVITY, p.notify.activity).putBoolean(KEY_N_SYSTEM, p.notify.system);
        }
        e.apply();
    }

    /** Signed out: the next account brings its own. */
    public void clearServerPrefs() {
        prefs.edit().remove(KEY_REM_ON).remove(KEY_REM_TIME).remove(KEY_REM_DAYS)
                .remove(KEY_N_ACTIVITY).remove(KEY_N_SYSTEM).putBoolean(KEY_UNSENT, false).apply();
    }

    public boolean fridayReminder() { return prefs.getBoolean(KEY_FRIDAY, true); }
    public void setFridayReminder(boolean on) { prefs.edit().putBoolean(KEY_FRIDAY, on).apply(); }

    private static final String KEY_NUDGE_SET = "prayer_nudge_set";
    private static final int ALL_FIVE = 0b11111;

    /** One bit per prayer, Fajr first. Up to 3.1.1 it was one switch for all five. */
    public int nudges() { return prefs.getInt(KEY_NUDGE_SET, prefs.getBoolean(KEY_NUDGES, false) ? ALL_FIVE : 0); }
    public boolean prayerNudge(int prayer) { return (nudges() >> prayer & 1) == 1; }
    public void setPrayerNudge(int prayer, boolean on) {
        int bit = 1 << prayer;
        prefs.edit().putInt(KEY_NUDGE_SET, on ? nudges() | bit : nudges() & ~bit).apply();
    }

    /** Settings' one switch: after every prayer, or none. */
    public boolean prayerNudges() { return nudges() != 0; }
    public void setPrayerNudges(boolean on) { prefs.edit().putInt(KEY_NUDGE_SET, on ? ALL_FIVE : 0).apply(); }

    /** created_at of the newest notification you've seen; newer ones show the unread dot. */
    @androidx.annotation.Nullable
    public String notificationsSeen() { return prefs.getString(KEY_NOTIF_SEEN, null); }
    public void setNotificationsSeen(@androidx.annotation.Nullable String iso) {
        prefs.edit().putString(KEY_NOTIF_SEEN, iso).apply();
    }
}
