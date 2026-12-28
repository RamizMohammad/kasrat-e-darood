package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.GroupActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.GroupSettingsActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups.JoinCircleActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.WeekReportActivity;

/**
 * Where an invite link or a tapped notification wants to go. Splash notes it,
 * the usual start-up runs (sign-in and onboarding included), and MainActivity
 * opens it on top of itself.
 */
public final class PendingOpen {
    private static final String PREFS = "kasrat_open";
    private static final String INVITE = "invite";
    private static final long KEEP_MS = 24 * 60 * 60 * 1000L;

    private PendingOpen() { }

    /** Notes what this launch asks for. True when there is something to open. */
    public static boolean capture(@NonNull Context ctx, @Nullable Intent i) {
        // Reopened from Recents: the same old intent comes back; it was handled already.
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false;
        String code = inviteCode(i.getData());
        if (code != null) return save(ctx, INVITE, code);
        // FCM puts a push's data in the launcher intent when the app was in the background.
        String type, id;
        try {
            type = i.getStringExtra("type");
            id = i.getStringExtra("group_id");
        } catch (RuntimeException e) {               // another app sent extras we can't read
            return false;
        }
        if (forPush(ctx, type, id) == null || !new TokenStore(ctx).isLoggedIn()) return false;
        return save(ctx, type, id);
    }

    private static boolean save(@NonNull Context ctx, @NonNull String type, @Nullable String id) {
        prefs(ctx).edit().putString("type", type).putString("id", id)
                .putLong("at", System.currentTimeMillis()).apply();
        return true;
    }

    /** From MainActivity: open it, once. */
    public static void open(@NonNull Activity a) {
        SharedPreferences p = prefs(a);
        String type = p.getString("type", null), id = p.getString("id", null);
        if (type == null) return;
        boolean fresh = Math.abs(System.currentTimeMillis() - p.getLong("at", 0)) < KEEP_MS;
        p.edit().clear().apply();
        if (!fresh) return;
        Intent i = INVITE.equals(type) && id != null ? JoinCircleActivity.fromLink(a, id) : forPush(a, type, id);
        if (i != null) a.startActivity(i);
    }

    /** The screen for a push or inbox row, or null when it has none of its own. */
    @Nullable
    public static Intent forPush(@NonNull Context ctx, @Nullable String type, @Nullable String groupId) {
        if (type == null) return null;
        if (type.equals("week.locked")) return new Intent(ctx, WeekReportActivity.class);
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

    /** https://(API host)/j/CODE */
    @Nullable
    private static String inviteCode(@Nullable Uri u) {
        if (u == null || !u.isHierarchical() || u.getHost() == null) return null;
        if (!u.getHost().equalsIgnoreCase(Uri.parse(ApiClient.BASE_URL).getHost())) return null;
        List<String> path = u.getPathSegments();
        if (path.size() != 2 || !"j".equals(path.get(0)) || !path.get(1).matches("[A-Za-z0-9]{6}")) return null;
        return path.get(1);
    }

    @NonNull
    private static SharedPreferences prefs(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
