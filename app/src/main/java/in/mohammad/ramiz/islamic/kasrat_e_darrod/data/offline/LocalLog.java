package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One saved count. It is written here first, with or without internet, and
 * leaves for the server on its own (see {@link LogSync}). The uuid is the
 * server's client_uuid: sending the same row again can never count twice.
 */
@Entity(tableName = "logs", indices = {@Index({"user_id", "state", "recited_at"})})
public class LocalLog {
    public static final int WAITING = 0;
    /** The server has it. Kept a little while so "Undo" can find it. */
    public static final int SENT = 1;
    /** The server will never take it (see {@link #reason}). */
    public static final int REJECTED = 2;

    @PrimaryKey @NonNull public String uuid = "";
    @NonNull @ColumnInfo(name = "user_id") public String userId = "";
    @NonNull @ColumnInfo(name = "recitation_id") public String recitationId = "";
    public int count;
    /** When it was recited, epoch ms: the day it counts for. */
    @ColumnInfo(name = "recited_at") public long recitedAt;
    public int state;
    /** Sent at least once, so the server may have it even though no answer came back. */
    public boolean tried;
    @Nullable @ColumnInfo(name = "server_id") public String serverId;
    @Nullable public String reason;
    /** The shared khatm it was recited for (its code), if any. */
    @Nullable public String khatm;

    @NonNull
    static LocalLog of(@NonNull String uuid, @NonNull String userId, @NonNull String recitationId,
                       int count, long recitedAt) {
        LocalLog l = new LocalLog();
        l.uuid = uuid;
        l.userId = userId;
        l.recitationId = recitationId;
        l.count = count;
        l.recitedAt = recitedAt;
        return l;
    }
}
