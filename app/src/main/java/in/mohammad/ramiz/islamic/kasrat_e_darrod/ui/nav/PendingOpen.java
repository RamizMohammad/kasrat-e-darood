package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.SignInAsk;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.SplashActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.GroupActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.GroupSettingsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.JoinCircleActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.KhatmActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.RamadanActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.WeekReportActivity;

/**
 * Where an invite link or a tapped notification wants to go. Splash notes it,
 * the usual start-up runs (sign-in and onboarding included), and MainActivity
 * opens it on top of itself.
 */
public final class PendingOpen {
    private static final String PREFS = "kasrat_open";
    private static final String INVITE = "invite", KHATM = "khatm.link";
    /** Screens that a reminder or the widget opens. */
    public static final String TASBIH = "open.tasbih", PRAYER = "open.prayer", RAMADAN = "open.ramadan";
    private static final String ASKED = "asked";
    private static final long KEEP_MS = 24 * 60 * 60 * 1000L;

    private PendingOpen() { }

    /** For a notification or the widget: through the usual start (sign-in included) to this screen. */
    @NonNull
    public static PendingIntent tap(@NonNull Context ctx, int requestCode, @NonNull String screen) {
        return PendingIntent.getActivity(ctx, requestCode, new Intent(ctx, SplashActivity.class)
                        .putExtra("type", screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Notes what this launch asks for. True when there is something to open. */
    public static boolean capture(@NonNull Context ctx, @Nullable Intent i) {
        // Reopened from Recents: the same old intent comes back; it was handled already.
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false;
        String code = inviteCode(i.getData());
        if (code != null) return save(ctx, INVITE, code);
        code = khatmCode(i.getData());
        if (code != null) return save(ctx, KHATM, code);
        // FCM puts a push's data in the launcher intent when the app was in the background.
        String type, id;
        try {
            type = i.getStringExtra("type");
            id = i.getStringExtra(idKey(type));
        } catch (RuntimeException e) {               // another app sent extras we can't read
            return false;
        }
        if (forPush(ctx, type, id) == null || !(isLocal(type) ? Guest.owner(ctx) != null
                : new TokenStore(ctx).isLoggedIn())) return false;
        return save(ctx, type, id);
    }

    private static boolean save(@NonNull Context ctx, @NonNull String type, @Nullable String id) {
        prefs(ctx).edit().remove(ASKED).putString("type", type).putString("id", id)
                .putLong("at", System.currentTimeMillis()).apply();
        return true;
    }

    /** From MainActivity: open it, once. */
    public static void open(@NonNull Activity a) {
        SharedPreferences p = prefs(a);
        String type = p.getString("type", null), id = p.getString("id", null);
        if (type == null) return;
        boolean fresh = Math.abs(System.currentTimeMillis() - p.getLong("at", 0)) < KEEP_MS;
        if (fresh && !isLocal(type) && Guest.on(a)) {                // kept: it opens right after the sign-in
            if (!p.getBoolean(ASKED, false)) SignInAsk.needed(a, R.string.si_invite);
            p.edit().putBoolean(ASKED, true).apply();
            return;
        }
        p.edit().clear().apply();
        if (!fresh) return;
        Intent i = INVITE.equals(type) && id != null ? JoinCircleActivity.fromLink(a, id) : forPush(a, type, id);
        if (i != null) a.startActivity(i);
    }

    /** Needs nothing but this phone. */
    private static boolean isLocal(@Nullable String type) {
        return TASBIH.equals(type) || PRAYER.equals(type) || RAMADAN.equals(type);
    }

    /** Which field of a push says what it is about. */
    @NonNull
    public static String idKey(@Nullable String type) {
        return type != null && type.startsWith("khatm.") ? "khatm_code" : "group_id";
    }

    /** The screen for a push or inbox row, or null when it has none of its own. {@code groupId}: see {@link #idKey}. */
    @Nullable
    public static Intent forPush(@NonNull Context ctx, @Nullable String type, @Nullable String groupId) {
        if (type == null) return null;
        if (type.equals("week.locked")) return new Intent(ctx, WeekReportActivity.class);
        if (type.equals(TASBIH)) return MainActivity.tab(ctx, MainActivity.TAB_TASBIH);
        if (type.equals(PRAYER)) return MainActivity.tab(ctx, MainActivity.TAB_PRAYER);
        if (type.equals(RAMADAN)) return new Intent(ctx, RamadanActivity.class);
        if (type.startsWith("khatm.")) {
            return groupId != null && groupId.matches("[A-Za-z0-9]{4,16}") ? KhatmActivity.intent(ctx, groupId) : null;
        }
        if (groupId == null || !groupId.matches("[0-9a-fA-F-]{36}")) return null;
        switch (type) {
            case "group.request":
                return GroupSettingsActivity.intent(ctx, groupId);           // where requests are answered
            case "group.announcement":
            case "group.goal_reached":
            case "group.role":
            case "group.request.approved":
            case "week.winners":
                return GroupActivity.intent(ctx, groupId);
            default:
                return null;                                                 // deleted, declined
        }
    }

    /** https://(API host)/j/CODE: a group's invite. */
    @Nullable
    private static String inviteCode(@Nullable Uri u) { return code(u, "j", "[A-Za-z0-9]{6}"); }

    /** https://(API host)/k/CODE: a shared khatm. */
    @Nullable
    private static String khatmCode(@Nullable Uri u) { return code(u, "k", "[A-Za-z0-9]{8}"); }

    @Nullable
    private static String code(@Nullable Uri u, @NonNull String page, @NonNull String shape) {
        if (u == null || !u.isHierarchical() || u.getHost() == null) return null;
        if (!u.getHost().equalsIgnoreCase(Uri.parse(ApiClient.BASE_URL).getHost())) return null;
        List<String> path = u.getPathSegments();
        if (path.size() != 2 || !page.equals(path.get(0)) || !path.get(1).matches(shape)) return null;
        return path.get(1);
    }

    @NonNull
    private static SharedPreferences prefs(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
