package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.view.animation.LayoutAnimationController;
import android.widget.ScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.AppBarLayout;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.Restart;

/**
 * Quiet, shared motion: short ways, unhurried, nothing bounces. Everything respects the system "remove animations" setting.
 *   enterList   — rows fade up a little, staggered, the first time a list fills
 *   enterStack  — the same for the children of a column (e.g. the Me cards)
 *   appear      — content that replaces a loading state fades in
 *   show        — a message or empty state drops in when it becomes visible
 *   swap        — the same view, new content (a filter, another day)
 *   slideIn     — next / previous: content arrives from the side you moved towards
 *   nudge       — "no": a short shake for a wrong field
 *   grow        — a chart draws itself once it's on screen
 *   toTop       — tapping the current tab again scrolls it to the top
 */
public final class Motion {

    /** One frame of {@link #grow}: t goes 0 → 1. */
    public interface Step { void at(float t); }

    private static final int MAX_STAGGER = 8;      // later items are off screen: don't make them wait

    private Motion() { }

    public static boolean enabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    /** Not when the same screen comes back in another language or theme: it only fades over. */
    private static boolean opening() {
        return enabled() && !Restart.now();
    }

    private static float dp(@NonNull View v, float n) {
        return n * v.getResources().getDisplayMetrics().density;
    }

    // ── Entrances ───────────────────────────────────────────────────────────

    /** Run once, right after a list's first data is in. */
    public static void enterList(@NonNull RecyclerView list) {
        if (!opening()) return;
        LayoutAnimationController c = AnimationUtils.loadLayoutAnimation(list.getContext(), R.anim.layout_enter);
        list.setLayoutAnimation(c);
        list.setLayoutAnimationListener(new Animation.AnimationListener() {
            @Override public void onAnimationStart(Animation a) { }
            @Override public void onAnimationRepeat(Animation a) { }
            @Override public void onAnimationEnd(Animation a) {
                list.setLayoutAnimation(null);               // only the first fill animates
                list.setLayoutAnimationListener(null);
            }
        });
        list.scheduleLayoutAnimation();
    }

    /** Fade-up the visible children of a column, one after another. */
    public static void enterStack(@NonNull ViewGroup column) {
        if (!opening()) return;
        float dy = dp(column, 8);
        int n = 0;
        for (int i = 0; i < column.getChildCount(); i++) {
            View v = column.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            v.setAlpha(0f);
            v.setTranslationY(dy);
            v.animate().alpha(1f).translationY(0f)
                    .setStartDelay(55L * Math.min(n++, MAX_STAGGER))
                    .setDuration(420)
                    .setInterpolator(new FastOutSlowInInterpolator())
                    // The delay sticks to the view's animator: clear it for whatever animates it next.
                    .withEndAction(() -> v.animate().setStartDelay(0))
                    .start();
        }
    }

    /** Fades {@code v} to rest from wherever the caller put it. */
    private static void settle(@NonNull View v, long ms) {
        v.animate().alpha(1f).translationX(0f).translationY(0f)
                .setStartDelay(0).setDuration(ms)
                .setInterpolator(new FastOutSlowInInterpolator())
                .withEndAction(null).start();
    }

    private static void place(@NonNull View v, float alpha, float x, float y) {
        v.animate().cancel();
        v.setAlpha(alpha);
        v.setTranslationX(x);
        v.setTranslationY(y);
    }

    /** Content that takes over from a loading state. No effect while the screen is still opening. */
    public static void appear(@NonNull View v) {
        if (!opening() || !v.getRootView().isLaidOut()) return;
        place(v, 0f, 0f, 0f);
        settle(v, 340);
    }

    /** Makes {@code v} visible; it drops in if it wasn't showing already. */
    public static void show(@NonNull View v) {
        if (v.getVisibility() == View.VISIBLE) return;
        v.setVisibility(View.VISIBLE);
        if (!enabled()) return;
        place(v, 0f, 0f, -dp(v, 6));
        settle(v, 340);
    }

    /** Same place, new content. */
    public static void swap(@NonNull View v) {
        if (!enabled()) return;
        place(v, 0.2f, 0f, dp(v, 6));
        settle(v, 340);
    }

    /** @param dir +1 = moved forward (comes from the end edge), -1 = back. Mirrored in RTL. */
    public static void slideIn(@NonNull View v, int dir) {
        if (!enabled()) return;
        boolean rtl = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        place(v, 0f, dp(v, 18) * dir * (rtl ? -1 : 1), 0f);
        settle(v, 380);
    }

    /** A short sideways shake: this one needs fixing. */
    public static void nudge(@NonNull View v) {
        if (!enabled()) return;
        float d = dp(v, 1);
        ObjectAnimator a = ObjectAnimator.ofFloat(v, View.TRANSLATION_X,
                0f, -4 * d, 4 * d, -2 * d, 0f);
        a.setDuration(420);
        a.start();
    }

    // ── Charts ──────────────────────────────────────────────────────────────

    /**
     * Runs {@code step} from 0 to 1 once {@code v} is on screen (a chart further down waits for
     * the scroll). A newer call on the same view replaces the older one.
     */
    public static void grow(@NonNull View v, long ms, @NonNull Step step) {
        Object token = new Object();
        v.setTag(R.id.tag_grow, token);
        if (!opening()) {
            step.at(1f);
            return;
        }
        step.at(0f);
        whenSeen(v, () -> {
            if (v.getTag(R.id.tag_grow) != token) return;
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(ms);
            a.setInterpolator(new FastOutSlowInInterpolator());
            a.addUpdateListener(x -> {
                if (v.getTag(R.id.tag_grow) == token) step.at((float) x.getAnimatedValue());
            });
            a.start();
        });
    }

    /** Runs {@code r} once, the first time at least a third of {@code v} is visible. */
    private static void whenSeen(@NonNull View v, @NonNull Runnable r) {
        Seen s = new Seen(v, r);
        v.addOnAttachStateChangeListener(s);
        if (v.isAttachedToWindow()) s.onViewAttachedToWindow(v);
    }

    private static final class Seen implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        private final View v;
        private final Runnable r;
        private final Rect box = new Rect();
        @Nullable private ViewTreeObserver on;

        Seen(@NonNull View v, @NonNull Runnable r) {
            this.v = v;
            this.r = r;
        }

        @Override
        public void onViewAttachedToWindow(@NonNull View view) {
            stop();
            on = v.getViewTreeObserver();
            on.addOnPreDrawListener(this);
        }

        @Override
        public void onViewDetachedFromWindow(@NonNull View view) { stop(); }

        private void stop() {
            if (on != null && on.isAlive()) on.removeOnPreDrawListener(this);
            on = null;
        }

        @Override
        public boolean onPreDraw() {
            if (v.getHeight() > 0 && v.isShown() && v.getGlobalVisibleRect(box)
                    && box.height() * 3 >= v.getHeight()) {
                stop();
                v.removeOnAttachStateChangeListener(this);
                r.run();
            }
            return true;
        }
    }

    // ── Scrolling ───────────────────────────────────────────────────────────

    /** Smooth-scrolls whatever is scrolled down inside {@code root} back to its top. */
    public static boolean toTop(@Nullable View root) {
        if (root == null || root.getVisibility() != View.VISIBLE) return false;
        if (root instanceof AppBarLayout) ((AppBarLayout) root).setExpanded(true, true);
        if (root.canScrollVertically(-1)) {
            if (root instanceof RecyclerView) {
                RecyclerView list = (RecyclerView) root;
                RecyclerView.LayoutManager lm = list.getLayoutManager();
                // From far down, jump close first: a long list would scroll for seconds.
                if (lm instanceof LinearLayoutManager
                        && ((LinearLayoutManager) lm).findFirstVisibleItemPosition() > 10) list.scrollToPosition(10);
                list.smoothScrollToPosition(0);
                return true;
            }
            if (root instanceof NestedScrollView) {
                ((NestedScrollView) root).smoothScrollTo(0, 0);
                return true;
            }
            if (root instanceof ScrollView) {
                ((ScrollView) root).smoothScrollTo(0, 0);
                return true;
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) if (toTop(g.getChildAt(i))) return true;
        }
        return false;
    }
}
