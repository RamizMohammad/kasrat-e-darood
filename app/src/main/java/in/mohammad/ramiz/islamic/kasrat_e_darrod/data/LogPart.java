package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Part of a count that has been sent at least once and isn't confirmed yet.
 *
 * When a log times out the server may or may not have saved it. So what was
 * sent keeps its client_uuid (the server counts a uuid once), and anything
 * counted afterwards becomes a new part with a uuid of its own. A counter then
 * keeps "total" and its parts: total − sum(parts) is what was never sent.
 */
public final class LogPart {
    public final String uuid;
    public int count;

    public LogPart(@NonNull String uuid, int count) {
        this.uuid = uuid;
        this.count = count;
    }

    public static int sum(@NonNull List<LogPart> parts) {
        int n = 0;
        for (LogPart p : parts) n += p.count;
        return n;
    }

    /** Before sending: whatever isn't in a part yet becomes one. */
    public static void seal(@NonNull List<LogPart> parts, int total) {
        int fresh = total - sum(parts);
        if (fresh > 0) parts.add(new LogPart(UUID.randomUUID().toString(), fresh));
    }

    /** The user counted down below what was sent: shrink the newest parts, keeping their uuids. */
    public static void trim(@NonNull List<LogPart> parts, int total) {
        int over = sum(parts) - Math.max(0, total);
        for (int i = parts.size() - 1; i >= 0 && over > 0; i--) {
            LogPart p = parts.get(i);
            int cut = Math.min(over, p.count);
            p.count -= cut;
            over -= cut;
            if (p.count == 0) parts.remove(i);
        }
    }

    @NonNull
    public static List<LogPart> copy(@Nullable List<LogPart> parts) {
        List<LogPart> out = new ArrayList<>();
        if (parts != null) {
            for (LogPart p : parts) if (p != null && p.uuid != null && p.count > 0) out.add(new LogPart(p.uuid, p.count));
        }
        return out;
    }

    @NonNull
    public static String toJson(@NonNull List<LogPart> parts) {
        return new Gson().toJson(parts.toArray(new LogPart[0]));
    }

    @NonNull
    public static List<LogPart> fromJson(@Nullable String json) {
        if (json == null) return new ArrayList<>();
        try {
            LogPart[] saved = new Gson().fromJson(json, LogPart[].class);
            return copy(saved == null ? null : java.util.Arrays.asList(saved));
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }
}
