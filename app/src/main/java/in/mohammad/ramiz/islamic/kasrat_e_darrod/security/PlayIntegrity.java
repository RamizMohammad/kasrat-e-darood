package in.mohammad.ramiz.islamic.kasrat_e_darrod.security;

import android.content.Context;
import android.os.SystemClock;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.play.core.integrity.IntegrityManagerFactory;
import com.google.android.play.core.integrity.StandardIntegrityManager.PrepareIntegrityTokenRequest;
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityTokenProvider;
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityTokenRequest;
import com.google.android.play.core.integrity.model.StandardIntegrityErrorCode;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;
import okio.Buffer;

/**
 * Google Play's word that a sign-in comes from this app on a real phone. The app can't read the
 * token and decides nothing: the server asks Google what it says (app/security/play_integrity.py).
 *
 * Only signing in and making an account carry one. It is tied to that one request by a hash of
 * its body; the salt keeps a password from being guessed out of the hash Google sees.
 *
 * Without Google Play, or when Google is slow, the request goes without one and says why.
 */
public final class PlayIntegrity {

    private static final Set<String> GUARDED = new HashSet<>(Arrays.asList("login", "register", "google", "firebase"));
    private static final long OLD_MS = 6 * 60 * 60_000L, WAIT_MS = 8_000L;

    @Nullable private static Task<StandardIntegrityTokenProvider> provider;
    private static long since;

    private PlayIntegrity() { }

    /** On the sign-in pages: getting ready takes a few seconds, so before the button is touched. */
    public static void warm(@NonNull Context ctx) {
        try {
            provider(ctx.getApplicationContext(), false);
        } catch (RuntimeException e) {
            android.util.Log.e("PlayIntegrity", "not ready", e);
        }
    }

    @NonNull
    private static synchronized Task<StandardIntegrityTokenProvider> provider(@NonNull Context app, boolean fresh) {
        Task<StandardIntegrityTokenProvider> now = provider;
        long at = SystemClock.elapsedRealtime();
        boolean over = now != null && now.isComplete() && (fresh || !now.isSuccessful() || at - since > OLD_MS);
        if (now == null || over) {
            // The Firebase project's number: the project Play Console is linked to.
            long project = Long.parseLong(app.getString(R.string.gcm_defaultSenderId));
            now = IntegrityManagerFactory.createStandard(app).prepareIntegrityToken(
                    PrepareIntegrityTokenRequest.builder().setCloudProjectNumber(project).build());
            provider = now;
            since = at;
        }
        return now;
    }

    /** An OkHttp interceptor (runs off the main thread). */
    @NonNull
    public static Response attach(@NonNull Context app, @NonNull Interceptor.Chain chain) throws IOException {
        Request q = chain.request();
        if (!guarded(q)) return chain.proceed(q);
        Request.Builder b = q.newBuilder();
        try {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            Buffer body = new Buffer();
            if (q.body() != null) q.body().writeTo(body);
            String word = text(salt);
            String token = token(app, hash(word, body.readByteArray()));
            b.header("X-Integrity-Token", token).header("X-Integrity-Salt", word);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("cancelled", e);
        } catch (Exception e) {
            String why = reason(e);
            android.util.Log.e("PlayIntegrity", "no token: " + why);
            b.header("X-Integrity-Error", why);
        }
        return chain.proceed(b.build());
    }

    private static boolean guarded(@NonNull Request q) {
        int n = q.url().pathSize();
        return "POST".equals(q.method()) && n >= 2 && "auth".equals(q.url().pathSegments().get(n - 2))
                && GUARDED.contains(q.url().pathSegments().get(n - 1));
    }

    @NonNull
    private static String token(@NonNull Context app, @NonNull String hash)
            throws ExecutionException, InterruptedException, TimeoutException {
        long end = SystemClock.elapsedRealtime() + WAIT_MS;
        try {
            return ask(app, hash, false, end);
        } catch (ExecutionException e) {
            if (code(e) != StandardIntegrityErrorCode.INTEGRITY_TOKEN_PROVIDER_INVALID) throw e;
            return ask(app, hash, true, end);            // it had expired: get ready again, once
        }
    }

    @NonNull
    private static String ask(@NonNull Context app, @NonNull String hash, boolean fresh, long end)
            throws ExecutionException, InterruptedException, TimeoutException {
        StandardIntegrityTokenProvider p = Tasks.await(provider(app, fresh), left(end), TimeUnit.MILLISECONDS);
        return Tasks.await(p.request(StandardIntegrityTokenRequest.builder().setRequestHash(hash).build()),
                left(end), TimeUnit.MILLISECONDS).token();
    }

    private static long left(long end) { return Math.max(1, end - SystemClock.elapsedRealtime()); }

    /** The server does the same: SHA-256 of the salt's text, a line break and the body. */
    @NonNull
    static String hash(@NonNull String salt, @NonNull byte[] body) throws java.security.NoSuchAlgorithmException {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        d.update((salt + "\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        return text(d.digest(body));
    }

    @NonNull
    private static String text(@NonNull byte[] b) {
        return Base64.encodeToString(b, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static int code(@NonNull Throwable e) {
        Throwable c = e.getCause();
        return c instanceof ApiException ? ((ApiException) c).getStatusCode() : 0;
    }

    /** A few letters and digits for the server's log: "-1", "timeout". */
    @NonNull
    private static String reason(@NonNull Exception e) {
        if (e instanceof TimeoutException) return "timeout";
        int code = code(e);
        return code != 0 ? String.valueOf(code) : "error";
    }
}
