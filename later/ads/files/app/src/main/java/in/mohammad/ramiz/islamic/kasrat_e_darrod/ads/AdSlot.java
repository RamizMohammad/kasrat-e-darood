package in.mohammad.ramiz.islamic.kasrat_e_darrod.ads;

import android.content.Context;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd;
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdEventCallback;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.databinding.ViewAdBinding;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Net;

/**
 * Room for one ad at the end of a page. Takes no space until there is a clean one. It has a border
 * and the word "Ad", so nobody takes it for a part of the app, and only its button, title, words and
 * icon open anything: a finger that lands beside them does nothing.
 */
public final class AdSlot extends FrameLayout {

    private static final long KEEP_MS = 20 * 60_000L;

    @Nullable private NativeAd ad;
    @Nullable private LifecycleOwner page;
    private long since;
    private boolean busy;

    public AdSlot(@NonNull Context ctx, @Nullable AttributeSet attrs) {
        super(ctx, attrs);
        setVisibility(GONE);
    }

    /** From the page's onResume. {@code owner}: the ad goes when it goes. */
    public void wake(@NonNull String place, @NonNull LifecycleOwner owner) {
        if (page != owner) {
            page = owner;
            owner.getLifecycle().addObserver(new DefaultLifecycleObserver() {
                @Override
                public void onDestroy(@NonNull LifecycleOwner o) {
                    if (page == o) clear();
                }
            });
        }
        if (!Ads.on(getContext())) {
            clear();
            return;
        }
        if (busy || ad != null && SystemClock.elapsedRealtime() - since < KEEP_MS) return;
        if (!Ads.room(getContext(), place) || !Net.online(getContext())) return;
        busy = true;
        Context app = getContext().getApplicationContext();
        Ads.whenReady(() -> Ads.load(app, got -> {
            busy = false;
            if (got == null) return;
            if (page != owner || !owner.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.CREATED)) {
                got.destroy();
                return;
            }
            show(place, got);
        }));
    }

    private void show(@NonNull String place, @NonNull NativeAd now) {
        ViewAdBinding b = ViewAdBinding.inflate(LayoutInflater.from(getContext()), this, false);
        b.adHeadline.setText(now.getHeadline());
        words(b.adBody, now.getBody());
        words(b.adAdvertiser, now.getAdvertiser());
        b.adAction.setText(now.getCallToAction());
        boolean icon = now.getIcon() != null && now.getIcon().getDrawable() != null;
        b.adIcon.setVisibility(icon ? VISIBLE : GONE);
        if (icon) b.adIcon.setImageDrawable(now.getIcon().getDrawable());

        b.adView.setHeadlineView(b.adHeadline);
        b.adView.setBodyView(b.adBody);
        b.adView.setAdvertiserView(b.adAdvertiser);
        b.adView.setCallToActionView(b.adAction);
        b.adView.setIconView(b.adIcon);

        Context app = getContext().getApplicationContext();
        now.setAdEventCallback(new NativeAdEventCallback() {
            @Override public void onAdImpression() { Ads.seen(app); }
        });
        b.adHide.setOnClickListener(v -> askToHide(place, now));

        NativeAd old = ad;
        removeAllViews();
        addView(b.getRoot());
        b.adView.registerNativeAd(now, null);                 // no picture and no video, on purpose
        ad = now;
        since = SystemClock.elapsedRealtime();
        if (old != null) old.destroy();
        else {
            setVisibility(VISIBLE);
            Motion.appear(this);
        }
    }

    private void askToHide(@NonNull String place, @NonNull NativeAd which) {
        KasratDialog.with(getContext()).title(R.string.ads_hide_title).body(R.string.ads_hide_body)
                .primary(R.string.ads_hide_yes, d -> {
                    d.dismiss();
                    Ads.hide(getContext(), place, which);
                    if (ad == which) clear();
                })
                .secondary(R.string.ads_hide_no, null).show();
    }

    private void clear() {
        setVisibility(GONE);
        removeAllViews();
        if (ad != null) ad.destroy();
        ad = null;
    }

    private static void words(@NonNull TextView t, @Nullable String s) {
        t.setText(s);
        t.setVisibility(s == null || s.trim().isEmpty() ? View.GONE : View.VISIBLE);
    }
}
