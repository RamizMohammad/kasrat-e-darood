package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewpager2.widget.ViewPager2;

/**
 * Wrap a sideways scroller (a HorizontalScrollView row) in this when it sits inside the
 * swipeable tab pager: while the row can still scroll in the drag's direction it keeps the
 * gesture, and once it reaches its end the swipe passes on to change tabs. Vertical drags
 * always go to the page's own scroll. (Google's ViewPager2 nested-scrolling pattern.)
 */
public class NestedScrollableHost extends FrameLayout {

    private final int touchSlop;
    private float startX, startY;

    public NestedScrollableHost(@NonNull Context c) { this(c, null); }

    public NestedScrollableHost(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Nullable
    private ViewPager2 pager() {
        ViewParent p = getParent();
        while (p != null && !(p instanceof ViewPager2)) p = p.getParent();
        return (ViewPager2) p;
    }

    @Nullable
    private View child() { return getChildCount() > 0 ? getChildAt(0) : null; }

    private boolean canChildScroll(float delta) {
        View c = child();
        if (c == null) return false;
        int direction = -(int) Math.signum(delta);
        return c.canScrollHorizontally(direction);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        handle(e);
        return super.onInterceptTouchEvent(e);
    }

    private void handle(@NonNull MotionEvent e) {
        ViewPager2 pager = pager();
        if (pager == null || pager.getOrientation() != ViewPager2.ORIENTATION_HORIZONTAL) return;
        if (!canChildScroll(-1f) && !canChildScroll(1f)) return;   // nothing to scroll: let the pager have it
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            startX = e.getX();
            startY = e.getY();
            getParent().requestDisallowInterceptTouchEvent(true);
        } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
            float dx = e.getX() - startX, dy = e.getY() - startY;
            float ax = Math.abs(dx) * 0.5f, ay = Math.abs(dy);   // favour the row a little
            if (ax > touchSlop || ay > touchSlop) {
                if (ay > ax) getParent().requestDisallowInterceptTouchEvent(false);      // vertical: page scroll
                else getParent().requestDisallowInterceptTouchEvent(canChildScroll(dx)); // row first, then tabs
            }
        }
    }
}
