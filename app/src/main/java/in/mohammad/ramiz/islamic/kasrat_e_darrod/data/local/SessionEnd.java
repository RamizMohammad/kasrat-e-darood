package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Tells the screen in front that the server ended the session, so it can open Login. */
public final class SessionEnd {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    @Nullable private static Runnable listener;        // main thread only

    private SessionEnd() { }

    public static void listen(@NonNull Runnable r) { listener = r; }

    public static void stop(@NonNull Runnable r) { if (listener == r) listener = null; }

    /** From any thread. */
    public static void fire() {
        MAIN.post(() -> { if (listener != null) listener.run(); });
    }
}
