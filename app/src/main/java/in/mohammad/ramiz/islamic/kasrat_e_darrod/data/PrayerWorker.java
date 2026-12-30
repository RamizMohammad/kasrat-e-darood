package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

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

/** Fetches the coming month's prayer times when there is internet, so reminders go on for people who rarely open the app. */
public final class PrayerWorker extends Worker {
    private static final String NAME = "kasrat_prayer_months";
    private static final int TRIES = 6;

    public PrayerWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        if (PrayerTimes.loadNow(getApplicationContext())) return Result.success();
        return getRunAttemptCount() < TRIES ? Result.retry() : Result.failure();   // tomorrow's check asks again
    }

    /** Safe to call often. */
    public static void enqueue(@NonNull Context ctx) {
        OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(PrayerWorker.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(ctx.getApplicationContext()).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, work);
    }
}
