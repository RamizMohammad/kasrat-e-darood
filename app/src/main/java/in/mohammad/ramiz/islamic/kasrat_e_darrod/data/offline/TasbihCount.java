package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;

/** Where one person's tasbih for one recitation stands: counted, not saved yet. */
@Entity(tableName = "tasbih", primaryKeys = {"user_id", "recitation_id"})
public class TasbihCount {
    @NonNull @ColumnInfo(name = "user_id") public String userId = "";
    @NonNull @ColumnInfo(name = "recitation_id") public String recitationId = "";
    public int count;
    /** One round: 33, 100, 1,000 or their own number. */
    public int target;
    @ColumnInfo(name = "updated_at") public long updatedAt;

    @NonNull
    static TasbihCount of(@NonNull String userId, @NonNull String recitationId, int count, int target) {
        TasbihCount t = new TasbihCount();
        t.userId = userId;
        t.recitationId = recitationId;
        t.count = count;
        t.target = target;
        t.updatedAt = System.currentTimeMillis();
        return t;
    }
}
