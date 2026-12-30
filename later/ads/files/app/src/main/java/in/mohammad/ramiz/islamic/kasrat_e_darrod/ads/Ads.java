package in.mohammad.ramiz.islamic.kasrat_e_darrod.ads;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.libraries.ads.mobile.sdk.MobileAds;
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError;
import com.google.android.libraries.ads.mobile.sdk.common.RequestConfiguration;
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig;
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd;
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoader;
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoaderCallback;
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdRequest;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;
import com.google.gson.Gson;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.BuildConfig;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Ads, by these rules:
 *
 *  - One small card at the very end of Home, Groups and My history (ads/AdSlot). Never where
 *    someone recites, prays, reads or signs in; never full screen, never with sound or a video.
 *  - Nothing vulgar, no dating, betting or trading. Four times over: categories blocked in the
 *    AdMob account, only ads rated for everyone, the words checked here before anything shows
 *    (AdRules), and "Don't show this ad", which also tells us.
 *  - The same for everyone. Nothing about the person is used to choose an ad, and what someone
 *    looked for elsewhere can't follow them in here.
 *  - None in the first days, a few a day at most, none for an account under 18.
 *
 * The server says whether there are any at all (ADS_ENABLED), so they can be stopped for
 * everyone without an update. Debug builds show Google's sample ads whatever it says.
 */
public final class Ads {

    public static final String HOME = "home", GROUPS = "groups", HISTORY = "history";

    interface Got { void ad(@Nullable NativeAd ad); }

    private static final String FILE = "kasrat_ads", POLICY = "policy", OWNER = "owner", AT = "at",
            DAY = "day", SHOWN = "shown", HIDDEN = "hidden";
    private static final long ASK_AGAIN_MS = 6 * 60 * 60_000L;
    private static final int TRIES = 3, HIDDEN_MAX = 300;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final List<Runnable> waiting = new ArrayList<>();
    private static boolean started, ready;
    @Nullable private static volatile AdRules rules;

    private Ads() { }

    // ── May there be ads? ───────────────────────────────────────────────────

    private static boolean configured() {
        return !BuildConfig.ADMOB_APP_ID.isEmpty() && !BuildConfig.ADMOB_NATIVE_ID.isEmpty();
    }

    /** On for this person now. */
    public static boolean on(@NonNull Context ctx) {
        if (!configured()) return false;
        if (BuildConfig.ADS_TEST) return true;
        dto.AdPolicy p = policy(ctx);
        return p != null && p.on && daysHere(ctx) >= p.waitDays;
    }

    /** On, in this place, and today's number isn't reached. */
    static boolean room(@NonNull Context ctx, @NonNull String place) {
        if (!on(ctx)) return false;
        dto.AdPolicy p = policy(ctx);
        if (p == null) return BuildConfig.ADS_TEST;
        return (BuildConfig.ADS_TEST || p.places != null && p.places.contains(place)) && shownToday(ctx) < Math.max(p.perDay, 1);
    }

    /** What the server last said to this account (or to nobody signed in); null: nothing yet. */
    @Nullable
    private static dto.AdPolicy policy(@NonNull Context ctx) {
        SharedPreferences f = file(ctx);
        if (!owner(ctx).equals(f.getString(OWNER, null))) return null;       // it may be about someone's age
        try {
            return new Gson().fromJson(f.getString(POLICY, null), dto.AdPolicy.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @NonNull
    private static String owner(@NonNull Context ctx) { return Objects.toString(new TokenStore(ctx).userId(), ""); }

    private static long daysHere(@NonNull Context ctx) {
        try {
            long since = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).firstInstallTime;
            return TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - since);
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    // ── Starting ────────────────────────────────────────────────────────────

    /** From the main screen. Asks the server, then consent where the law wants it, then starts Google's part. */
    public static void start(@NonNull Activity a) {
        if (!configured()) return;
        Context app = a.getApplicationContext();
        SharedPreferences f = file(app);
        boolean known = policy(app) != null && Math.abs(System.currentTimeMillis() - f.getLong(AT, 0)) < ASK_AGAIN_MS;
        if (known) prepare(a);
        else ask(a, app);
    }

    private static void ask(@NonNull Activity a, @NonNull Context app) {
        String who = owner(app);
        ApiClient.get(app).adPolicy().enqueue(new Callback<dto.AdPolicy>() {
            @Override
            public void onResponse(@NonNull Call<dto.AdPolicy> c, @NonNull Response<dto.AdPolicy> r) {
                if (r.body() != null && who.equals(owner(app))) {
                    file(app).edit().putString(POLICY, new Gson().toJson(r.body())).putString(OWNER, who)
                            .putLong(AT, System.currentTimeMillis()).apply();
                    rules = null;                                   // maybe new words
                }
                prepare(a);
            }

            @Override public void onFailure(@NonNull Call<dto.AdPolicy> c, @NonNull Throwable t) { prepare(a); }
        });
    }

    private static void prepare(@NonNull Activity a) {
        if (started || a.isFinishing() || a.isDestroyed() || !on(a)) return;
        started = true;
        Context app = a.getApplicationContext();
        try {
            ConsentInformation consent = UserMessagingPlatform.getConsentInformation(app);
            // Shows a form only where the law asks for one (Europe, for example).
            consent.requestConsentInfoUpdate(a, new ConsentRequestParameters.Builder().build(),
                    () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(a, e -> google(app, consent)),
                    e -> google(app, consent));
        } catch (RuntimeException e) {
            started = false;
            Monitor.problem(e);
        }
    }

    private static void google(@NonNull Context app, @NonNull ConsentInformation consent) {
        if (!consent.canRequestAds()) {
            started = false;                                        // asked again at the next start
            waiting.clear();
            return;
        }
        new Thread(() -> {
            try {
                RequestConfiguration clean = new RequestConfiguration.Builder()
                        .setMaxAdContentRating(RequestConfiguration.MaxAdContentRating.MAX_AD_CONTENT_RATING_G)
                        .setPublisherPrivacyPersonalizationState(
                                RequestConfiguration.PublisherPrivacyPersonalizationState.DISABLED)
                        .setCoarseLocationCollectionEnabled(false)
                        .build();
                MobileAds.initialize(app, new InitializationConfig.Builder(BuildConfig.ADMOB_APP_ID)
                        .setRequestConfiguration(clean).build(), status -> { });
                main.post(() -> {
                    ready = true;
                    List<Runnable> now = new ArrayList<>(waiting);
                    waiting.clear();
                    for (Runnable r : now) r.run();
                });
            } catch (RuntimeException e) {
                Monitor.problem(e);
                main.post(waiting::clear);
            }
        }, "ads").start();
    }

    /** Now, or as soon as Google's part has started. Main thread. */
    static void whenReady(@NonNull Runnable r) {
        if (ready) r.run();
        else if (waiting.size() < 8) waiting.add(r);
    }

    // ── One ad ──────────────────────────────────────────────────────────────

    /** Answers on the main thread, with null when there is no clean one. */
    static void load(@NonNull Context app, @NonNull Got got) { load(app, TRIES, got); }

    private static void load(@NonNull Context app, int tries, @NonNull Got got) {
        try {
            NativeAdLoader.load(new NativeAdRequest.Builder(BuildConfig.ADMOB_NATIVE_ID,
                    Collections.singletonList(NativeAd.NativeAdType.NATIVE)).build(), new NativeAdLoaderCallback() {
                @Override
                public void onNativeAdLoaded(@NonNull NativeAd ad) {              // not on the main thread
                    String broken = broken(app, ad);
                    if (broken == null) {
                        main.post(() -> got.ad(ad));
                        return;
                    }
                    ad.destroy();
                    Monitor.event("ad_refused", "rule", broken);
                    if (tries > 1) load(app, tries - 1, got);
                    else main.post(() -> got.ad(null));
                }

                @Override
                public void onAdFailedToLoad(@NonNull LoadAdError error) { main.post(() -> got.ad(null)); }
            });
        } catch (RuntimeException e) {
            Monitor.problem(e);
            main.post(() -> got.ad(null));
        }
    }

    /** The rule this ad breaks, or null. Whatever can't be checked doesn't pass. */
    @Nullable
    private static String broken(@NonNull Context app, @NonNull NativeAd ad) {
        try {
            if (ad.getHeadline() == null || ad.getHeadline().isEmpty() || ad.getCallToAction() == null) return "empty";
            if (ad.getMediaContent() != null && ad.getMediaContent().getHasVideoContent()) return "video";
            Set<String> hidden = file(app).getStringSet(HIDDEN, Collections.emptySet());
            for (String k : keys(ad)) if (hidden.contains(k)) return "hidden";
            return rules(app).broken(ad.getHeadline(), ad.getBody(), ad.getCallToAction(), ad.getAdvertiser(), ad.getStore());
        } catch (Exception e) {
            Monitor.problem(e);
            return "unreadable";
        }
    }

    @NonNull
    private static AdRules rules(@NonNull Context app) throws java.io.IOException {
        AdRules r = rules;
        if (r != null) return r;
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        try (InputStream in = app.getResources().openRawResource(R.raw.ad_words)) {
            byte[] part = new byte[8192];
            for (int n; (n = in.read(part)) > 0; ) text.write(part, 0, n);
        }
        dto.AdPolicy p = policy(app);
        r = new AdRules(new String(text.toByteArray(), StandardCharsets.UTF_8), p == null ? null : p.words);
        rules = r;
        return r;
    }

    // ── Counting, hiding ────────────────────────────────────────────────────

    private static int shownToday(@NonNull Context ctx) {
        SharedPreferences f = file(ctx);
        return LocalDate.now().toString().equals(f.getString(DAY, null)) ? f.getInt(SHOWN, 0) : 0;
    }

    /** Someone saw one. */
    static void seen(@NonNull Context app) {
        main.post(() -> file(app).edit().putInt(SHOWN, shownToday(app) + 1).putString(DAY, LocalDate.now().toString()).apply());
    }

    /** The company's name and the title: neither comes back on this phone. */
    @NonNull
    private static List<String> keys(@NonNull NativeAd ad) {
        List<String> out = new ArrayList<>();
        if (ad.getAdvertiser() != null && !ad.getAdvertiser().trim().isEmpty()) out.add("a:" + AdRules.clean(ad.getAdvertiser()));
        if (ad.getHeadline() != null) out.add("h:" + AdRules.clean(ad.getHeadline()));
        return out;
    }

    /** "Don't show this ad": gone here at once, and we are told which one it was. */
    static void hide(@NonNull Context ctx, @NonNull String place, @NonNull NativeAd ad) {
        Context app = ctx.getApplicationContext();
        Set<String> hidden = new HashSet<>(file(app).getStringSet(HIDDEN, Collections.emptySet()));
        if (hidden.size() > HIDDEN_MAX) hidden.clear();
        hidden.addAll(keys(ad));
        file(app).edit().putStringSet(HIDDEN, hidden).apply();
        Monitor.event("ad_hidden", "place", place);
        if (BuildConfig.ADS_TEST) return;

        dto.AdReport r = new dto.AdReport();
        r.place = place;
        r.headline = cut(ad.getHeadline());
        r.body = cut(ad.getBody());
        r.advertiser = cut(ad.getAdvertiser());
        r.adId = cut(ad.getResponseInfo().getResponseId());
        ApiClient.get(app).reportAd(r).enqueue(new Callback<dto.OkResponse>() {
            @Override public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> x) { }
            @Override public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) { }
        });
    }

    @Nullable
    private static String cut(@Nullable String s) { return s == null || s.length() <= 300 ? s : s.substring(0, 300); }

    // ── Consent, later ──────────────────────────────────────────────────────

    /** Where a consent form was shown, people can change their answer (Settings). */
    public static boolean hasChoices(@NonNull Context ctx) {
        return started && UserMessagingPlatform.getConsentInformation(ctx).getPrivacyOptionsRequirementStatus()
                == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
    }

    public static void choices(@NonNull Activity a) { UserMessagingPlatform.showPrivacyOptionsForm(a, e -> { }); }

    @NonNull
    private static SharedPreferences file(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
