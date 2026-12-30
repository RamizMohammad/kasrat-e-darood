package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;

import androidx.annotation.ColorInt;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;

/**
 * Small touches that make cards and rows feel alive. The press-in / spring-back
 * and the rounded ripple come from the K.Card style itself (animator/k_card_press,
 * drawable/fg_k_card); this adds what a style can't:
 *
 *   decorate(root)   haptic tick on every tappable card under root
 *   glow(card, …)    a soft colour glow in the card's top corner (category / brand)
 *   pop(view)        a small swell for a tapped control (+33, heart, plus)
 *   beat(view, lap)  the tasbih ring on each count, bigger when a lap ends
 *   breathe(view)    a slow pulse for a hero glow (start in onStart, cancel in onStop)
 *   tile(…)          a tinted rounded icon tile for Settings rows
 *   rowPress(row)    a row's caret nudges forward while it's held
 *
 * Everything respects the system "Remove animations" setting (Motion.enabled()).
 */
public final class Fx {

    private Fx() { }

    private static float dp(@NonNull Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    public static boolean isDark(@NonNull Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    // ── Haptics ─────────────────────────────────────────────────────────────

    /** A light tick when a tap on {@code v} completes (not when a scroll steals it). */
    public static void haptics(@NonNull View v) {
        v.setOnTouchListener((view, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && view.isPressed() && view.isEnabled()) {
                Haptics.tick(view.getContext());
            }
            return false;                       // the click itself still happens as usual
        });
    }

    /** Every tappable card (raised, clickable) under {@code root} gets the haptic tick. */
    public static void decorate(@Nullable View root) {
        if (root == null) return;
        float minElevation = dp(root.getContext(), 6);
        walk(root, v -> {
            if (v.isClickable() && v.hasOnClickListeners() && v.getElevation() >= minElevation) haptics(v);
        });
    }

    private interface Visit { void on(@NonNull View v); }

    private static void walk(@NonNull View v, @NonNull Visit visit) {
        visit.on(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), visit);
        }
    }

    // ── Glow ────────────────────────────────────────────────────────────────

    /**
     * The card's background ({@code base}) with a soft radial glow of {@code color}
     * in its top end corner. The card is clipped to its rounded outline so the
     * glow (and the ripple) never leak past the corners.
     */
    public static void glow(@NonNull View card, @DrawableRes int base, @ColorInt int color) {
        Context c = card.getContext();
        Drawable bg = ContextCompat.getDrawable(c, base);
        if (bg == null) return;
        boolean dark = isDark(c);
        // Server colours are deep (#004532…): lift them on black so the glow shows.
        int tone = dark ? ColorUtils.blendARGB(color, Color.WHITE, 0.35f) : color;
        int inner = ColorUtils.setAlphaComponent(tone, dark ? 0x40 : 0x26);
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{inner, ColorUtils.setAlphaComponent(tone, 0)});
        g.setGradientRadius(dp(c, 200));
        boolean rtl = card.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        g.setGradientCenter(rtl ? 0f : 1f, 0f);
        card.setBackground(new LayerDrawable(new Drawable[]{bg.mutate(), g}));
        card.setClipToOutline(true);
    }

    @ColorInt
    public static int parse(@Nullable String hex, @ColorInt int fallback) {
        if (hex == null) return fallback;
        try {
            return Color.parseColor(hex.trim());
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    // ── Motion ──────────────────────────────────────────────────────────────

    /** A small swell, for the control that was just tapped. */
    public static void pop(@NonNull View v) {
        if (!Motion.enabled()) return;
        v.animate().cancel();
        v.setScaleX(0.94f);
        v.setScaleY(0.94f);
        v.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(380)
                .setInterpolator(new FastOutSlowInInterpolator()).start();
    }

    /** One count on the tasbih: the ring gives a little under the finger; a finished lap swells. */
    public static void beat(@NonNull View v, boolean lapDone) {
        if (!Motion.enabled()) return;
        v.animate().cancel();
        float from = lapDone ? 1.05f : 0.985f;
        v.setScaleX(from);
        v.setScaleY(from);
        v.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(lapDone ? 900 : 260)
                .setInterpolator(new FastOutSlowInInterpolator()).start();
    }

    /** Slow pulse of a glow's opacity. Keep the returned animator; cancel it in onStop. */
    @Nullable
    public static ValueAnimator breathe(@NonNull View v, float low, float high) {
        if (!Motion.enabled()) return null;
        ObjectAnimator a = ObjectAnimator.ofFloat(v, View.ALPHA, low, high);
        a.setDuration(4200);                 // about one slow breath
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setInterpolator(new FastOutSlowInInterpolator());
        a.start();
        return a;
    }

    // ── Rows ────────────────────────────────────────────────────────────────

    /** Tinted rounded tile behind a row icon: tile = colour at low alpha, icon = colour. */
    public static void tile(@NonNull View tile, @NonNull ImageView icon, @DrawableRes int iconRes,
                            @ColorRes int colorRes) {
        Context c = tile.getContext();
        int color = ContextCompat.getColor(c, colorRes);
        tile.setBackgroundResource(R.drawable.bg_k_tile);
        tile.setBackgroundTintList(ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(color, isDark(c) ? 0x33 : 0x24)));
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(color));
        tile.setVisibility(View.VISIBLE);
    }

    /** While a row is held its caret slides forward a little; haptic tick on tap. */
    public static void rowPress(@NonNull View row, @Nullable View caret) {
        float shift = dp(row.getContext(), 4) * (row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1);
        row.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (caret != null && Motion.enabled()) caret.animate().translationX(shift).setDuration(120).start();
                    break;
                case MotionEvent.ACTION_UP:
                    if (view.isPressed() && view.isEnabled()) Haptics.tick(view.getContext());
                    // fall through
                case MotionEvent.ACTION_CANCEL:
                    if (caret != null) caret.animate().translationX(0f).setDuration(260)
                            .setInterpolator(new OvershootInterpolator(2.5f)).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }
}
