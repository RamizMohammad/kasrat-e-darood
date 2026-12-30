package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.function.IntConsumer;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;

/** A few answers side by side; the picked one is on a white plate. */
public final class SegmentRow extends LinearLayout {
    private int picked = -1;

    public SegmentRow(@NonNull Context c) { this(c, null); }

    public SegmentRow(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        setBackgroundResource(R.drawable.bg_d_seg);
        setBaselineAligned(false);
        int p = Math.round(4 * getResources().getDisplayMetrics().density);
        setPadding(p, p, p, p);
    }

    /** {@code onTap} is told every tap, also on the picked one ("Other" opens its dialog again). */
    public void set(@NonNull CharSequence[] labels, @NonNull IntConsumer onTap) {
        removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        int pad = Math.round(4 * dp);
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            TextView t = new TextView(getContext());
            t.setTextAppearance(R.style.TextAppearance_D_Label);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(Math.round(48 * dp));
            t.setPadding(pad, pad, pad, pad);
            t.setText(labels[i]);
            t.setFocusable(true);
            t.setOnClickListener(v -> {
                Haptics.tick(getContext());
                onTap.accept(index);
            });
            addView(t, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        }
        pick(0);
    }

    public int picked() { return picked; }

    public void pick(int index) {
        picked = index;
        for (int i = 0; i < getChildCount(); i++) {
            TextView t = (TextView) getChildAt(i);
            boolean on = i == index;
            t.setSelected(on);
            t.setBackgroundResource(on ? R.drawable.bg_d_seg_on : 0);
            t.setTextColor(ContextCompat.getColor(getContext(), on ? R.color.d_text : R.color.d_text2));
        }
    }

    public void label(int index, @NonNull CharSequence text) { ((TextView) getChildAt(index)).setText(text); }
}
