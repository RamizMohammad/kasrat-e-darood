package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.LogPart;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.UserPrefs;

/**
 * Once per account: the counts up to version 3.1.1 kept in settings files move
 * into the database. Nothing is dropped, and what had already been sent keeps
 * its uuid, so the server still counts it once. (The old basket is asked about
 * on Home instead: those were chosen but never saved.)
 */
final class OldCounts {

    private OldCounts() { }

    static void moveIn(@NonNull Context app, @NonNull String userId, @NonNull OfflineDao dao) {
        long now = System.currentTimeMillis();
        List<LocalLog> logs = new ArrayList<>();
        List<TasbihCount> counts = new ArrayList<>();

        // The tasbih screen: "<id>:count", ":target", ":parts" (sent, unconfirmed), ":uuid" (up to 3.0.4).
        SharedPreferences tasbih = UserPrefs.forUser(app, UserPrefs.TASBIH, userId);
        Set<String> ids = new HashSet<>();
        for (String key : tasbih.getAll().keySet()) {
            int colon = key.lastIndexOf(':');
            if (colon > 0) ids.add(key.substring(0, colon));
        }
        SharedPreferences.Editor clearTasbih = tasbih.edit();
        for (String id : ids) {
            int count = Math.max(0, tasbih.getInt(id + ":count", 0));
            List<LogPart> parts = LogPart.fromJson(tasbih.getString(id + ":parts", null));
            String sent = tasbih.getString(id + ":uuid", null);
            if (sent != null && parts.isEmpty() && count > 0) parts.add(new LogPart(sent, count));
            LogPart.trim(parts, count);
            for (LogPart p : parts) logs.add(LocalLog.of(p.uuid, userId, id, p.count, now));
            counts.add(TasbihCount.of(userId, id, count - LogPart.sum(parts), tasbih.getInt(id + ":target", 33)));
            clearTasbih.remove(id + ":count").remove(id + ":target").remove(id + ":parts").remove(id + ":uuid");
        }

        // Home's own counter: a batch on its way, and taps not sent yet. It saved by itself, so these count.
        SharedPreferences pad = UserPrefs.forUser(app, UserPrefs.HOME_PAD, userId);
        int batch = pad.getInt("batch_count", 0), pending = pad.getInt("pending", 0);
        String rec = pad.getString("rec", null), batchRec = pad.getString("batch_rec", rec);
        String batchUuid = pad.getString("batch_uuid", null);
        if (batch > 0 && batchUuid != null && batchRec != null) {
            logs.add(LocalLog.of(batchUuid, userId, batchRec, batch, now));
        }
        if (pending > 0 && rec != null) {
            // The same uuid if this is cut short and runs again.
            String key = "pad|" + userId + "|" + pad.getString("day", "") + "|" + pad.getLong("pad", 0) + "|" + pending;
            logs.add(LocalLog.of(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString(),
                    userId, rec, pending, now));
        }

        if (logs.isEmpty() && counts.isEmpty()) return;
        for (LocalLog l : logs) l.tried = true;      // some of them were: check with the server before an undo
        dao.moveIn(logs, counts);
        clearTasbih.commit();
        pad.edit().remove("batch_count").remove("batch_uuid").remove("batch_rec").remove("pending").commit();
    }
}
