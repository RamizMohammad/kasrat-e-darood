package in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.google.firebase.perf.FirebasePerformance;
import com.google.firebase.perf.metrics.HttpMetric;

import java.io.IOException;
import java.lang.annotation.Annotation;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.BuildConfig;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;
import retrofit2.Invocation;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;

/**
 * How the app is doing: crashes (Crashlytics), what gets used (Google Analytics) and how fast it
 * is (Performance). Firebase's Release Monitoring page is made from the first two.
 *
 * What may be sent: which screen, that something was done, how it went. What may not: a name, an
 * email, the account's id, which darood, how many, a group's name, an invite code. People can
 * switch all of it off in Settings, and debug builds send nothing (MONITOR_DEBUG).
 *
 * Every call is safe anywhere: a Firebase problem may cost a number here, never the app.
 */
public final class Monitor {

    public static final String GUEST = "guest_start", SIGN_IN_FAILED = "sign_in_failed", COUNT_SAVED = "count_saved",
            GROUP_CREATED = "group_created", KHATM_STARTED = "khatm_started", DUAS_DONE = "duas_done",
            UPDATE = "app_update";
    /** Google's own names for these three, so its ready-made reports know them. */
    public static final String LOGIN = FirebaseAnalytics.Event.LOGIN, SIGN_UP = FirebaseAnalytics.Event.SIGN_UP,
            JOIN_GROUP = FirebaseAnalytics.Event.JOIN_GROUP, METHOD = FirebaseAnalytics.Param.METHOD;

    @Nullable private static volatile Context app;
    private static volatile boolean on;

    private Monitor() { }

    /** First thing in NoorApp, so a crash while starting is reported too. */
    public static void start(@NonNull Context ctx) {
        app = ctx.getApplicationContext();
        apply();
    }

    /** The switch in Settings. */
    public static void share(@NonNull Context ctx, boolean yes) {
        new AppPrefs(ctx).setShareUsage(yes);
        apply();
        if (yes) return;
        try {
            FirebaseAnalytics.getInstance(ctx).resetAnalyticsData();
            FirebaseCrashlytics.getInstance().deleteUnsentReports();
        } catch (RuntimeException e) {
            android.util.Log.e("Monitor", "not cleared", e);
        }
    }

    private static void apply() {
        Context ctx = app;
        if (ctx == null) return;
        try {
            boolean yes = BuildConfig.MONITOR && new AppPrefs(ctx).shareUsage();
            FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(yes);
            FirebaseAnalytics.getInstance(ctx).setAnalyticsCollectionEnabled(yes);
            FirebasePerformance.getInstance().setPerformanceCollectionEnabled(yes);
            on = yes;
            describe();
        } catch (RuntimeException e) {
            on = false;
            android.util.Log.e("Monitor", "off", e);
        }
    }

    /** The kind of use, to compare by: language, text size, with an account or without. */
    public static void describe() {
        Context ctx = app;
        if (!on || ctx == null) return;
        try {
            AppPrefs prefs = new AppPrefs(ctx);
            say(ctx, "app_language", prefs.lang());
            say(ctx, "text_size", String.valueOf(prefs.textSize()));
            say(ctx, "account", new TokenStore(ctx).isLoggedIn() ? "member" : Guest.on(ctx) ? "guest" : "none");
        } catch (RuntimeException e) {
            android.util.Log.e("Monitor", "describe", e);
        }
    }

    private static void say(@NonNull Context ctx, @NonNull String what, @NonNull String value) {
        FirebaseAnalytics.getInstance(ctx).setUserProperty(what, value);
        FirebaseCrashlytics.getInstance().setCustomKey(what, value);
    }

    // ── What was done ───────────────────────────────────────────────────────

    public static void event(@NonNull String name) { log(name, null); }

    /** {@code value}: one of a few fixed words, never something a person wrote. */
    public static void event(@NonNull String name, @NonNull String key, @NonNull String value) {
        Bundle b = new Bundle();
        b.putString(key, value);
        log(name, b);
    }

    /** The tabs. Every other screen is an activity, which Analytics notices by itself. */
    public static void tab(@NonNull String name) {
        event(FirebaseAnalytics.Event.SCREEN_VIEW, FirebaseAnalytics.Param.SCREEN_NAME, name);
    }

    private static void log(@NonNull String name, @Nullable Bundle more) {
        Context ctx = app;
        if (!on || ctx == null) return;
        try {
            FirebaseAnalytics.getInstance(ctx).logEvent(name, more);
        } catch (RuntimeException e) {
            android.util.Log.e("Monitor", name, e);
        }
    }

    /** Went wrong, but the app goes on. */
    public static void problem(@NonNull Throwable t) {
        if (!on) return;
        try {
            FirebaseCrashlytics.getInstance().recordException(t);
        } catch (RuntimeException e) {
            android.util.Log.e("Monitor", "problem", e);
        }
    }

    // ── How fast the server answers ─────────────────────────────────────────

    /** An OkHttp interceptor: how long each kind of request takes, and how it ends. */
    @NonNull
    public static Response time(@NonNull Interceptor.Chain chain) throws IOException {
        Request q = chain.request();
        HttpMetric m = metric(q);
        if (m == null) return chain.proceed(q);
        try {
            Response r = chain.proceed(q);
            m.setHttpResponseCode(r.code());
            long size = r.body() == null ? -1 : r.body().contentLength();
            if (size >= 0) m.setResponsePayloadSize(size);
            return r;
        } finally {
            m.stop();
        }
    }

    @Nullable
    private static HttpMetric metric(@NonNull Request q) {
        if (!on) return null;
        try {
            Invocation call = q.tag(Invocation.class);
            String path = call == null ? "" : pattern(call.method().getAnnotations());
            HttpUrl url = new HttpUrl.Builder().scheme(q.url().scheme()).host(q.url().host()).port(q.url().port())
                    .addPathSegments(path).build();
            HttpMetric m = FirebasePerformance.getInstance().newHttpMetric(url.toString(), q.method());
            m.start();
            return m;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** "api/v1/khatms/{code}/log" → "api/v1/khatms/code/log": the kind of address, never the code in it. */
    @NonNull
    static String pattern(@NonNull Annotation[] on) {
        for (Annotation a : on) {
            String p = a instanceof GET ? ((GET) a).value() : a instanceof POST ? ((POST) a).value()
                    : a instanceof PATCH ? ((PATCH) a).value() : a instanceof PUT ? ((PUT) a).value()
                    : a instanceof DELETE ? ((DELETE) a).value() : null;
            if (p != null) return p.replaceAll("[{}]", "").replaceAll("\\?.*", "");
        }
        return "";
    }
}
