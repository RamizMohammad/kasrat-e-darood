package in.mohammad.ramiz.islamic.kasrat_e_darrod.util;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import androidx.annotation.NonNull;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.BuildConfig;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;

/** Ways out of the app: the pages about it, and writing to us. */
public final class Links {

    public static final String MAIL = "ramizanas6@gmail.com";

    private Links() { }

    /** The server's own pages (app/api/links/about.py); {@code page} is "rules", "privacy" or "delete-account". */
    public static void page(@NonNull Activity a, @NonNull String page) {
        open(a, new Intent(Intent.ACTION_VIEW,
                Uri.parse(ApiClient.BASE_URL + page + "?lang=" + new AppPrefs(a).lang())));
    }

    /** An email that already says which version this is. */
    public static void write(@NonNull Activity a) {
        open(a, new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + MAIL))
                .putExtra(Intent.EXTRA_SUBJECT, a.getString(R.string.brand_title) + " " + BuildConfig.VERSION_NAME)
                .putExtra(Intent.EXTRA_TEXT, "\n\n—\n" + a.getString(R.string.hp_mail_body) + "\nAndroid "
                        + Build.VERSION.RELEASE + ", " + Build.MANUFACTURER + " " + Build.MODEL));
    }

    public static void open(@NonNull Activity a, @NonNull Intent i) {
        try {
            a.startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, R.string.st_no_browser, Toast.LENGTH_LONG).show();
        }
    }
}
