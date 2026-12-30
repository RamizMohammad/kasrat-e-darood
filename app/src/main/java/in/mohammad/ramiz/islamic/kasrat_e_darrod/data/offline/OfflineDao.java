package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.List;

/** All SQL of the offline database. Never called on the main thread. */
@Dao
public interface OfflineDao {

    // ── Saved counts ────────────────────────────────────────────────────────

    /** A uuid that is already here is left alone. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insert(@NonNull List<LocalLog> logs);

    /** Oldest first, so days arrive in order. */
    @NonNull
    @Query("SELECT * FROM logs WHERE user_id = :userId AND state = 0 ORDER BY recited_at, uuid LIMIT :limit")
    List<LocalLog> waiting(@NonNull String userId, int limit);

    @Query("SELECT COUNT(*) FROM logs WHERE user_id = :userId AND state = 0")
    int waitingLogs(@NonNull String userId);

    @Query("SELECT COALESCE(SUM(count), 0) FROM logs WHERE user_id = :userId AND state = 0 AND recited_at >= :since")
    long waitingSince(@NonNull String userId, long since);

    @Query("SELECT COALESCE(SUM(count), 0) FROM logs WHERE user_id = :userId AND state = 0 AND khatm = :khatm")
    long waitingForKhatm(@NonNull String userId, @NonNull String khatm);

    @NonNull
    @Query("SELECT * FROM logs WHERE user_id = :userId AND state = 2 ORDER BY recited_at")
    List<LocalLog> rejected(@NonNull String userId);

    @Nullable
    @Query("SELECT * FROM logs WHERE uuid = :uuid")
    LocalLog log(@NonNull String uuid);

    @Query("UPDATE logs SET tried = 1 WHERE uuid IN (:uuids)")
    void markTried(@NonNull List<String> uuids);

    /** It turned out the request never left the phone. */
    @Query("UPDATE logs SET tried = 0 WHERE uuid IN (:uuids)")
    void markNotTried(@NonNull List<String> uuids);

    @Query("UPDATE logs SET state = 1, server_id = :serverId, reason = NULL WHERE uuid = :uuid")
    void markSent(@NonNull String uuid, @Nullable String serverId);

    @Query("UPDATE logs SET state = 2, reason = :reason WHERE uuid = :uuid")
    void markRejected(@NonNull String uuid, @Nullable String reason);

    /** Everything that counts, waiting or sent. */
    @NonNull
    @Query("SELECT * FROM logs WHERE user_id = :userId AND state != 2 ORDER BY recited_at")
    List<LocalLog> logs(@NonNull String userId);

    @Query("DELETE FROM logs WHERE uuid = :uuid")
    void delete(@NonNull String uuid);

    @Query("DELETE FROM logs WHERE user_id = :userId AND state = 2")
    void deleteRejected(@NonNull String userId);

    @Query("DELETE FROM logs WHERE state = 1 AND recited_at < :before")
    void deleteSentBefore(long before);

    // ── Tasbih ──────────────────────────────────────────────────────────────

    @Nullable
    @Query("SELECT * FROM tasbih WHERE user_id = :userId AND recitation_id = :recitationId")
    TasbihCount tasbih(@NonNull String userId, @NonNull String recitationId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void keep(@NonNull TasbihCount t);

    /** "Save my 21 darood": the count moves from the tasbih to the saved ones, both or neither. */
    @Transaction
    default void saveTasbih(@NonNull List<LocalLog> logs, @NonNull TasbihCount after) {
        insert(logs);
        keep(after);
    }

    /** What an older version of the app kept in its settings files. */
    @Transaction
    default void moveIn(@NonNull List<LocalLog> logs, @NonNull List<TasbihCount> counts) {
        insert(logs);
        for (TasbihCount t : counts) {
            if (tasbih(t.userId, t.recitationId) == null) keep(t);
        }
    }

    // ── Counted before signing in ───────────────────────────────────────────

    @NonNull
    @Query("SELECT * FROM tasbih WHERE user_id = :userId")
    List<TasbihCount> tasbihs(@NonNull String userId);

    @Query("UPDATE logs SET user_id = :to WHERE user_id = :from")
    void giveLogs(@NonNull String from, @NonNull String to);

    /** Both kinds or neither. A tasbih the account is already counting on is not touched. */
    @Transaction
    default void give(@NonNull String from, @NonNull String to) {
        giveLogs(from, to);
        for (TasbihCount t : tasbihs(from)) {
            TasbihCount mine = tasbih(to, t.recitationId);
            if (t.count > 0 && (mine == null || mine.count == 0)) {
                keep(TasbihCount.of(to, t.recitationId, t.count, t.target));
            }
        }
        eraseTasbih(from);
    }

    // ── The account was deleted ─────────────────────────────────────────────

    @Query("DELETE FROM logs WHERE user_id = :userId")
    void eraseLogs(@NonNull String userId);

    @Query("DELETE FROM tasbih WHERE user_id = :userId")
    void eraseTasbih(@NonNull String userId);
}
