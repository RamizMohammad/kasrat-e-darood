package in.mohammad.ramiz.islamic.kasrat_e_darrod.util;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;

/** Is there internet right now? Only for what the screen says: counts are saved either way. */
public final class Net {

    private Net() { }

    public static boolean online(@NonNull Context ctx) {
        ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
        NetworkCapabilities c = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
