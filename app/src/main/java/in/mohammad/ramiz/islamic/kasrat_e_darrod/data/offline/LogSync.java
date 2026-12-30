package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.ForKhatm;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiErrors;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.AuthInterceptor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Net;
import retrofit2.Response;

/**
 * Takes the waiting counts to the server (POST /submissions/sync).
 *
 * Only one run at a time, whoever starts it (the app or SyncWorker). A row
 * leaves the queue only when the server has answered for that row: counted now,
 * counted before, or refused for good. Anything else (no internet, a busy or
 * restarting server, a session being renewed) leaves it waiting.
 */
final class LogSync {
    private static final Object LOCK = new Object();
    private static final int BATCH = 100;

    private LogSync() { }

    /** Blocking. True when nothing is left to send, false to try again later. */
    static boolean run(@NonNull Context app) {
        synchronized (LOCK) {
            TokenStore store = new TokenStore(app);
            OfflineDao dao = OfflineDb.get(app).dao();
            int size = BATCH;
            while (true) {
                String userId = store.userId();
                if (userId == null || !store.isLoggedIn()) return true;      // waits for the next sign-in
                List<LocalLog> batch = dao.waiting(userId, size);
                if (batch.isEmpty()) return true;
                if (!Net.online(app)) return false;

                List<dto.SyncItem> items = new ArrayList<>();
                List<String> firstTime = new ArrayList<>();
                for (LocalLog l : batch) {
                    items.add(new dto.SyncItem(l.uuid, l.recitationId, l.count,
                            Instant.ofEpochMilli(l.recitedAt).toString(), l.khatm));
                    if (!l.tried) firstTime.add(l.uuid);
                }
                dao.markTried(firstTime);

                Response<dto.SyncResult> r;
                try {
                    r = ApiClient.get(app).syncLogs(new dto.SyncRequest(items),
                            new AuthInterceptor.Owner(userId)).execute();
                } catch (IOException | RuntimeException e) {
                    if (neverLeft(e)) dao.markNotTried(firstTime);
                    return false;
                }
                dto.SyncResult body = r.body();
                if (r.isSuccessful() && body != null && body.results != null) {
                    int settled = 0;
                    for (dto.SyncItemResult x : body.results) {
                        if (x == null || x.clientUuid == null || x.status == null) continue;
                        if (x.status.equals("saved") || x.status.equals("duplicate")) {
                            dao.markSent(x.clientUuid, x.submissionId);
                            if ("not_added".equals(x.khatm)) tooLate(app, batch, x.clientUuid);
                            settled++;
                        } else if (x.status.equals("rejected")) {
                            dao.markRejected(x.clientUuid, x.message);
                            settled++;
                        }
                    }
                    OfflineStore.get(app).synced(userId, body.totals);
                    if (settled == 0) return false;                           // never spin on the same rows
                } else if (r.code() == 400 || r.code() == 413 || r.code() == 422) {
                    // The request itself was refused: find the row that's wrong by sending them singly.
                    if (batch.size() > 1) {
                        size = 1;
                        continue;
                    }
                    dao.markRejected(batch.get(0).uuid, ApiErrors.of(r).message);
                    OfflineStore.get(app).synced(userId, null);
                } else {
                    return false;
                }
            }
        }
    }

    /** The count is saved, but its khatm was over: that khatm's page tells them. */
    private static void tooLate(@NonNull Context app, @NonNull List<LocalLog> batch, @NonNull String uuid) {
        for (LocalLog l : batch) {
            if (l.uuid.equals(uuid) && l.khatm != null) ForKhatm.missed(app, l.khatm, l.count);
        }
    }

    /** No connection was made, so the server can't have these counts: "Undo" works without internet. */
    private static boolean neverLeft(@NonNull Exception e) {
        return e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException
                || e instanceof java.net.NoRouteToHostException || e instanceof javax.net.ssl.SSLHandshakeException
                || e instanceof javax.net.ssl.SSLPeerUnverifiedException;
    }

    /** Blocking. Takes one saved count back, wherever it has got to. */
    @NonNull
    static OfflineStore.Undone undo(@NonNull Context app, @NonNull String uuid) {
        synchronized (LOCK) {
            OfflineDao dao = OfflineDb.get(app).dao();
            LocalLog l = dao.log(uuid);
            if (l != null && l.state == LocalLog.WAITING && l.tried) {
                // It may have reached the server with the answer lost on the way: find out first.
                run(app);
                l = dao.log(uuid);
                if (l != null && l.state == LocalLog.WAITING) return OfflineStore.Undone.OFFLINE;
            }
            if (l == null || l.state != LocalLog.SENT) {
                dao.delete(uuid);
                return OfflineStore.Undone.YES;
            }
            return undoOnServer(app, dao, l);
        }
    }

    @NonNull
    private static OfflineStore.Undone undoOnServer(@NonNull Context app, @NonNull OfflineDao dao, @NonNull LocalLog l) {
        @Nullable String id = l.serverId;
        if (id == null) return OfflineStore.Undone.TOO_LATE;
        try {
            Response<dto.Totals> r = ApiClient.get(app).undoSubmission(id).execute();
            if (r.isSuccessful() || r.code() == 404) {                         // 404: already undone
                dao.delete(l.uuid);
                OfflineStore.get(app).synced(l.userId, r.body());
                return OfflineStore.Undone.YES;
            }
            return r.code() == 409 ? OfflineStore.Undone.TOO_LATE : OfflineStore.Undone.OFFLINE;
        } catch (IOException | RuntimeException e) {
            return OfflineStore.Undone.OFFLINE;
        }
    }
}
