package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Totals;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;

/**
 * Everything counted on this phone, kept in the Room database (OfflineDb).
 *
 * Saving always works, with or without internet: the count is written here and
 * {@link LogSync} takes it to the server at once, or as soon as there is a
 * connection (SyncWorker, even with the app closed). Screens add
 * {@link #waiting} to the server's totals, so nobody ever sees a count vanish.
 *
 * Rows belong to the account that made them, or to the guest (data/Guest) when there is none. They stay when it signs out and go
 * to the server when it signs in again.
 */
public final class OfflineStore {

    public interface Listener { @MainThread void onWaiting(@NonNull Waiting w); }

    public interface Got<T> { @MainThread void got(T value); }

    /** What the signed-in person counted that the server doesn't have yet. */
    public static final class Waiting {
        static final Waiting NONE = new Waiting(0, 0, 0, 0, LocalDate.now());
        public final int logs;
        public final long total;
        /** Counts the server refused for good; Home says so once. */
        public final int refused;
        private final long today;
        private final LocalDate day;

        Waiting(int logs, long total, long today, int refused, @NonNull LocalDate day) {
            this.logs = logs;
            this.total = total;
            this.today = today;
            this.refused = refused;
            this.day = day;
        }

        /** Recited today (0 once the date has moved on). */
        public long today() { return day.equals(LocalDate.now()) ? today : 0; }
    }

    public enum Undone { YES, OFFLINE, TOO_LATE }

    private static final long KEEP_SENT_MS = 2 * 24 * 60 * 60 * 1000L;
    @Nullable private static volatile OfflineStore instance;

    @NonNull
    public static OfflineStore get(@NonNull Context ctx) {
        OfflineStore s = instance;
        if (s != null) return s;
        synchronized (OfflineStore.class) {
            if (instance == null) instance = new OfflineStore(ctx.getApplicationContext());
            return instance;
        }
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** Database work, in order. */
    private final ExecutorService disk = Executors.newSingleThreadExecutor(r -> new Thread(r, "kasrat-offline"));
    /** Talking to the server, one thing at a time. */
    private final ExecutorService net = Executors.newSingleThreadExecutor(r -> new Thread(r, "kasrat-sync"));
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    @NonNull private volatile Waiting waiting = Waiting.NONE;

    private OfflineStore(@NonNull Context app) { this.app = app; }

    @NonNull
    private OfflineDao dao() { return OfflineDb.get(app).dao(); }

    @Nullable
    private String user() { return Guest.owner(app); }

    // ── Accounts ────────────────────────────────────────────────────────────

    /** App start, and after every sign-in: this account's counts, and send what waits. */
    public void attach() {
        String userId = user();
        if (userId == null) return;
        disk.execute(() -> {
            OldCounts.moveIn(app, userId, dao());
            dao().deleteSentBefore(System.currentTimeMillis() - KEEP_SENT_MS);
            Waiting w = read(userId);
            main.post(() -> set(userId, w));
            if (w.logs > 0) SyncWorker.enqueue(app);
            sync();
        });
    }

    /** Signed out: nothing on screen, but the rows stay for that account. */
    public void detach() { main.post(() -> show(Waiting.NONE)); }

    /** Counted without signing in, for {@link #give}. */
    public static final class Earlier {
        public final long total;
        public final boolean anything;

        Earlier(long total, boolean anything) {
            this.total = total;
            this.anything = anything;
        }
    }

    public void earlier(@NonNull Got<Earlier> cb) {
        disk.execute(() -> {
            long total = dao().waitingSince(Guest.ID, 0);
            boolean tasbih = false;
            for (TasbihCount t : dao().tasbihs(Guest.ID)) tasbih |= t.count > 0;
            Earlier e = new Earlier(total, total > 0 || tasbih);
            main.post(() -> cb.got(e));
        });
    }

    /** What was counted without signing in goes to this account, and on to the server. */
    public void give(@NonNull String userId, @NonNull Runnable done) {
        disk.execute(() -> {
            dao().give(Guest.ID, userId);
            Waiting w = read(userId);
            main.post(() -> {
                set(userId, w);
                done.run();
            });
            SyncWorker.enqueue(app);
            sync();
        });
    }

    /** Every count kept here for whoever is using the phone. Complete only without an account. */
    public void logs(@NonNull Got<List<LocalLog>> cb) {
        String userId = user();
        disk.execute(() -> {
            List<LocalLog> all = userId == null ? Collections.emptyList() : dao().logs(userId);
            main.post(() -> cb.got(all));
        });
    }

    /** The account was deleted. */
    public void erase(@NonNull String userId) {
        disk.execute(() -> {
            dao().eraseLogs(userId);
            dao().eraseTasbih(userId);
        });
    }

    // ── Tasbih ──────────────────────────────────────────────────────────────

    /** Where this recitation's tasbih stands; null when it was never used. */
    public void tasbih(@NonNull String recitationId, @NonNull Got<TasbihCount> cb) {
        String userId = user();
        disk.execute(() -> {
            TasbihCount t = userId == null ? null : dao().tasbih(userId, recitationId);
            main.post(() -> cb.got(t));
        });
    }

    /** After every tap. */
    public void keepTasbih(@NonNull String recitationId, int count, int target) {
        String userId = user();
        if (userId == null) return;
        TasbihCount t = TasbihCount.of(userId, recitationId, count, target);
        disk.execute(() -> dao().keep(t));
    }

    // ── Saving ──────────────────────────────────────────────────────────────

    /** Saves the tasbih's count and sets it back to 0. {@code cb} gets the uuid, for "Undo". */
    public void saveTasbih(@NonNull String recitationId, int count, int target, @Nullable String khatm,
                           @NonNull Got<String> cb) {
        save(recitationId, count, target, khatm, cb);
    }

    /** Saves a count recited elsewhere (on a real tasbih, after prayer). */
    public void saveCount(@NonNull String recitationId, int count, @Nullable String khatm, @NonNull Got<String> cb) {
        save(recitationId, count, 0, khatm, cb);
    }

    /** {@code khatm}: the code of the shared khatm it is for, if any. */
    private void save(@NonNull String recitationId, int count, int target, @Nullable String khatm,
                      @NonNull Got<String> cb) {
        String userId = user();
        if (userId == null || count <= 0) return;
        LocalLog log = LocalLog.of(UUID.randomUUID().toString(), userId, recitationId, count,
                System.currentTimeMillis());
        log.khatm = khatm;
        disk.execute(() -> {
            List<LocalLog> one = Collections.singletonList(log);
            if (target > 0) dao().saveTasbih(one, TasbihCount.of(userId, recitationId, 0, target));
            else dao().insert(one);
            Waiting w = read(userId);
            main.post(() -> {
                set(userId, w);
                Monitor.event(Monitor.COUNT_SAVED, "from", khatm != null ? "khatm" : target > 0 ? "tasbih" : "by_hand");
                cb.got(log.uuid);
            });
            SyncWorker.enqueue(app);                 // sends it even if the app is closed now
            sync();
        });
    }

    /** Counts that already have a uuid (left over from the old basket). */
    public void saveAll(@NonNull List<dto.BulkItem> items, @NonNull Got<Boolean> cb) {
        String userId = user();
        if (userId == null) return;
        long now = System.currentTimeMillis();
        disk.execute(() -> {
            List<LocalLog> logs = new java.util.ArrayList<>();
            for (dto.BulkItem i : items) logs.add(LocalLog.of(i.clientUuid, userId, i.recitationId, i.count, now));
            dao().insert(logs);
            Waiting w = read(userId);
            main.post(() -> {
                set(userId, w);
                cb.got(true);
            });
            SyncWorker.enqueue(app);
            sync();
        });
    }

    // ── Sending ─────────────────────────────────────────────────────────────

    /** Sends what waits, now. Quietly does nothing without internet; SyncWorker follows up. */
    public void sync() {
        net.execute(() -> {
            if (!LogSync.run(app)) SyncWorker.enqueue(app);
        });
    }

    /** From LogSync (any thread): the server answered with fresh totals. */
    void synced(@NonNull String userId, @Nullable dto.Totals totals) {
        Waiting w = read(userId);
        main.post(() -> {
            if (!userId.equals(user())) return;
            waiting = w;                             // both numbers change in one step on screen
            if (totals != null) Totals.publish(totals);
            show(w);
        });
    }

    /** "Made a mistake? Undo", for a few minutes after saving. */
    public void undo(@NonNull String uuid, @NonNull Got<Undone> cb) {
        net.execute(() -> {
            Undone u = LogSync.undo(app, uuid);
            String userId = user();
            Waiting w = userId == null ? Waiting.NONE : read(userId);
            main.post(() -> {
                if (userId != null) set(userId, w);
                cb.got(u);
            });
        });
    }

    // ── What screens show ───────────────────────────────────────────────────

    @NonNull
    public Waiting waiting() { return waiting; }

    /** Counted for this khatm and still on this phone. */
    public void waitingFor(@NonNull String khatm, @NonNull Got<Long> cb) {
        String userId = user();
        disk.execute(() -> {
            long n = userId == null ? 0 : dao().waitingForKhatm(userId, khatm);
            main.post(() -> cb.got(n));
        });
    }

    /** Today's darood: what the server has plus what is still here. */
    public long today() {
        Totals.Snapshot s = Totals.latest();
        return (s == null ? 0 : s.today()) + waiting.today();
    }

    public void addListener(@NonNull Listener l) { if (!listeners.contains(l)) listeners.add(l); }

    public void removeListener(@NonNull Listener l) { listeners.remove(l); }

    /** Home told them; don't say it again. */
    public void forgetRefused() {
        String userId = user();
        if (userId == null) return;
        disk.execute(() -> {
            dao().deleteRejected(userId);
            Waiting w = read(userId);
            main.post(() -> set(userId, w));
        });
    }

    /** Not on the main thread. */
    @NonNull
    private Waiting read(@NonNull String userId) {
        LocalDate day = LocalDate.now();
        long start = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        OfflineDao d = dao();
        return new Waiting(d.waitingLogs(userId), d.waitingSince(userId, 0), d.waitingSince(userId, start),
                d.rejected(userId).size(), day);
    }

    @MainThread
    private void set(@NonNull String userId, @NonNull Waiting w) {
        if (userId.equals(user())) show(w);          // someone else may have signed in meanwhile
    }

    @MainThread
    private void show(@NonNull Waiting w) {
        waiting = w;
        for (Listener l : listeners) l.onWaiting(w);
    }
}
