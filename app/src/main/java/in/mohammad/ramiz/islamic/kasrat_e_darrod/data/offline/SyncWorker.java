package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/** Sends waiting counts when the phone is online again, even with the app closed or after a restart. */
public final class SyncWorker extends Worker {
    private static final String NAME = "kasrat_log_sync";

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        return LogSync.run(getApplicationContext()) ? Result.success() : Result.retry();
    }

    /** Safe to call often: one is enough, and an empty queue ends it at once. */
    static void enqueue(@NonNull Context app) {
        OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();
        WorkManager.getInstance(app).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, work);
    }
}
