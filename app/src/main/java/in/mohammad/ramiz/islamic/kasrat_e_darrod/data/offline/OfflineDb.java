package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * The counts kept on this phone. When a column or table changes, raise the
 * version and add a Migration: this can hold darood the server doesn't have yet,
 * so it must never be rebuilt from scratch.
 */
@Database(entities = {LocalLog.class, TasbihCount.class}, version = 2, exportSchema = false)
public abstract class OfflineDb extends RoomDatabase {
    static final String FILE = "kasrat_offline.db";

    /** 2: a count can be for a shared khatm. */
    static final Migration TO_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE logs ADD COLUMN khatm TEXT");
        }
    };

    private static volatile OfflineDb instance;

    @NonNull
    public abstract OfflineDao dao();

    @NonNull
    static OfflineDb get(@NonNull Context ctx) {
        OfflineDb db = instance;
        if (db != null) return db;
        synchronized (OfflineDb.class) {
            if (instance == null) {
                instance = Room.databaseBuilder(ctx.getApplicationContext(), OfflineDb.class, FILE)
                        .addMigrations(TO_2).build();
            }
            return instance;
        }
    }
}
