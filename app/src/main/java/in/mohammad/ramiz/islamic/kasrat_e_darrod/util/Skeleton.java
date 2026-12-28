package in.mohammad.ramiz.islamic.kasrat_e_darrod.util;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.util.ArrayList;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;

/**
 * Loading placeholders: a soft band of shade sweeps across the blocks of a skeleton.
 * It stops when the skeleton is revealed or leaves the screen, and doesn't run at all
 * with the system "Remove animations" setting.
 */
public final class Skeleton {
    private Skeleton() {}

    /** Starts the sweep on the given skeleton container (safe to call again). */
    public static void shimmer(@Nullable View view) {
        if (view == null) return;
        stop(view);
        if (!Motion.enabled()) return;
        Sweep s = new Sweep(view);
        view.setTag(R.id.tag_shimmer, s);
        view.addOnAttachStateChangeListener(s);
        if (view.isAttachedToWindow()) s.start();
    }

    private static void stop(@NonNull View view) {
        Object tag = view.getTag(R.id.tag_shimmer);
        if (tag instanceof Sweep) ((Sweep) tag).end();
        view.setTag(R.id.tag_shimmer, null);
    }

    /** Stops the sweep and hides the skeleton, fading in its content sibling. */
    public static void reveal(@Nullable View skeleton, @Nullable View content) {
        if (skeleton != null) {
            stop(skeleton);
            skeleton.setVisibility(View.GONE);
        }
        if (content != null && content.getVisibility() != View.VISIBLE) {
            content.setVisibility(View.VISIBLE);
            Motion.appear(content);
        }
    }

    private static final class Sweep implements View.OnAttachStateChangeListener {
        private final View root;
        private final List<View> blocks = new ArrayList<>();
        private final List<Band> bands = new ArrayList<>();
        private final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);

        Sweep(@NonNull View root) {
            this.root = root;
            // The text colour at 7%: darkens the blocks in the light theme, lightens them in the dark one.
            int tone = ColorUtils.setAlphaComponent(
                    ContextCompat.getColor(root.getContext(), R.color.text_primary), 0x12);
            float width = 140 * root.getResources().getDisplayMetrics().density;
            collect(root, tone, width);
            anim.setDuration(1300);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(a -> {
                float t = (float) a.getAnimatedValue();
                if (root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) t = 1f - t;
                float x = -width + t * (root.getWidth() + width);
                for (int i = 0; i < bands.size(); i++) {
                    View b = blocks.get(i);
                    bands.get(i).at(b == root ? x : x - b.getLeft());
                }
            });
        }

        /** The blocks are the plain views with a background. */
        private void collect(@NonNull View v, int tone, float width) {
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), tone, width);
            } else if (v.getBackground() != null) {
                Band b = new Band(tone, width);
                v.setClipToOutline(true);                    // keep the band inside the round corners
                v.setForeground(b);
                blocks.add(v);
                bands.add(b);
            }
        }

        void start() {
            if (!anim.isStarted()) anim.start();
        }

        void end() {
            anim.cancel();
            root.removeOnAttachStateChangeListener(this);
            for (View v : blocks) v.setForeground(null);
        }

        @Override public void onViewAttachedToWindow(@NonNull View v) { start(); }

        @Override public void onViewDetachedFromWindow(@NonNull View v) { anim.cancel(); }
    }

    private static final class Band extends Drawable {
        private final Paint paint = new Paint();
        private final Shader shader;
        private final Matrix at = new Matrix();

        Band(int tone, float width) {
            int clear = ColorUtils.setAlphaComponent(tone, 0);
            shader = new LinearGradient(0, 0, width, 0, new int[]{clear, tone, clear}, null, Shader.TileMode.CLAMP);
            paint.setShader(shader);
            at(-width);
        }

        void at(float x) {
            at.setTranslate(x, 0);
            shader.setLocalMatrix(at);
            invalidateSelf();
        }

        @Override public void draw(@NonNull Canvas c) { c.drawRect(getBounds(), paint); }

        @Override public void setAlpha(int alpha) { }

        @Override public void setColorFilter(@Nullable ColorFilter f) { }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
