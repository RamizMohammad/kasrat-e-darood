package in.mohammad.ramiz.islamic.kasrat_e_darrod.update;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.Lifecycle;

import com.google.android.play.core.appupdate.AppUpdateInfo;
import com.google.android.play.core.appupdate.AppUpdateManager;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.appupdate.AppUpdateOptions;
import com.google.android.play.core.install.InstallStateUpdatedListener;
import com.google.android.play.core.install.model.AppUpdateType;
import com.google.android.play.core.install.model.InstallStatus;
import com.google.android.play.core.install.model.UpdateAvailability;

import java.util.function.BooleanSupplier;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;

/**
 * A newer version, without leaving the app. Google Play asks "Update?" once; after a yes it
 * downloads while the app is used, then the app asks to open the new one. After a no, the same
 * version is offered again three days later.
 *
 * Two cases use Play's full page instead, where people wait for it: a release marked important
 * (inAppUpdatePriority 4 or 5, set through the Play Developer API) and one ignored for a month.
 * That page can be closed too.
 *
 * Only an app installed from Google Play gets updates; in any other nothing happens.
 */
public final class AppUpdates {

    static final int NONE = -1;
    private static final String FILE = "kasrat_update", VERSION = "version", AT = "at", WHOLE = "whole_page";
    private static final long AGAIN_MS = 3 * 24 * 60 * 60_000L;
    private static final int STALE_DAYS = 30, IMPORTANT = 4;

    /** "Later" holds until the app is next opened. */
    private static boolean later;

    private final ComponentActivity a;
    private final BooleanSupplier busy;
    private final ActivityResultLauncher<IntentSenderRequest> page;
    private final InstallStateUpdatedListener listener = s -> {
        if (s.installStatus() == InstallStatus.DOWNLOADED) ready();
    };
    @Nullable private AppUpdateManager play;
    private boolean offer, look = true, listening, asking;

    /** As a field of the activity (it registers for a result). {@code busy}: not a good moment to ask. */
    public AppUpdates(@NonNull ComponentActivity activity, @NonNull BooleanSupplier busy) {
        a = activity;
        this.busy = busy;
        page = activity.registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(), r -> {
            boolean yes = r.getResultCode() == Activity.RESULT_OK;
            Monitor.event(Monitor.UPDATE, "answer", yes ? "yes" : r.getResultCode() == Activity.RESULT_CANCELED ? "no" : "failed");
            if (!yes) file().edit().putBoolean(WHOLE, false).apply();
        });
    }

    /** This start of the app may show Google's question. */
    public void offer() { offer = true; }

    /** From onResume. */
    public void check() {
        if (later || !look && !offer) return;
        try {
            play().getAppUpdateInfo().addOnSuccessListener(this::found);       // not from Play: fails, nothing to do
        } catch (RuntimeException e) {
            android.util.Log.e("AppUpdates", "no answer", e);
        }
    }

    /** From onDestroy. */
    public void stop() {
        if (listening && play != null) play.unregisterListener(listener);
        listening = false;
    }

    private void found(@NonNull AppUpdateInfo info) {
        if (!onScreen()) return;                                    // the next onResume looks again
        if (info.installStatus() == InstallStatus.DOWNLOADED) {
            ready();
            return;
        }
        int state = info.updateAvailability();
        if (state == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
            // Left the full page while it was working: back to it. (A download in the background says the same.)
            if (file().getBoolean(WHOLE, false)) open(info, AppUpdateType.IMMEDIATE);
            else listen();
            return;
        }
        look = false;
        boolean may = offer && !busy.getAsBoolean();
        offer = false;
        if (!may || state != UpdateAvailability.UPDATE_AVAILABLE) return;
        SharedPreferences p = file();
        boolean lately = p.getInt(VERSION, 0) == info.availableVersionCode()
                && Math.abs(System.currentTimeMillis() - p.getLong(AT, 0)) < AGAIN_MS;
        int kind = kind(info.updatePriority(), info.clientVersionStalenessDays(),
                info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE), info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE), lately);
        if (kind == NONE) return;
        p.edit().putInt(VERSION, info.availableVersionCode()).putLong(AT, System.currentTimeMillis()).apply();
        open(info, kind);
    }

    /** Which of Play's two ways, or {@link #NONE}. {@code stale}: days since Play first knew of it here. */
    static int kind(int priority, @Nullable Integer stale, boolean wholePage, boolean background, boolean lately) {
        if (priority >= IMPORTANT && wholePage) return AppUpdateType.IMMEDIATE;          // at every start
        if (lately) return NONE;
        if (stale != null && stale >= STALE_DAYS && wholePage) return AppUpdateType.IMMEDIATE;
        return background ? AppUpdateType.FLEXIBLE : NONE;
    }

    private void open(@NonNull AppUpdateInfo info, int kind) {
        boolean whole = kind == AppUpdateType.IMMEDIATE;
        file().edit().putBoolean(WHOLE, whole).apply();
        look = true;
        if (!whole) listen();
        try {
            play().startUpdateFlowForResult(info, page, AppUpdateOptions.newBuilder(kind).build());
        } catch (RuntimeException e) {
            Monitor.problem(e);
        }
    }

    private void listen() {
        if (listening) return;
        listening = true;
        play().registerListener(listener);
    }

    /** Downloaded. Opening it closes the app for a moment, so that is never done without asking. */
    private void ready() {
        if (later || asking || !onScreen() || busy.getAsBoolean()) return;       // else at the next onResume
        asking = true;
        KasratDialog.with(a).icon(R.drawable.ic_d_check).title(R.string.up_title).body(R.string.up_body)
                .primary(R.string.up_now, d -> {
                    d.dismiss();
                    play().completeUpdate();
                })
                .secondary(R.string.si_later, () -> later = true)
                .onDismiss(() -> asking = false).show();
    }

    private boolean onScreen() {
        return !a.isFinishing() && a.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED);
    }

    @NonNull
    private AppUpdateManager play() {
        if (play == null) play = AppUpdateManagerFactory.create(a.getApplicationContext());
        return play;
    }

    @NonNull
    private SharedPreferences file() { return a.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
}
