package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.function.IntConsumer;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;

/** The five colours a group can have; the picked one has a tick. */
public final class GroupColourPicker extends LinearLayout {
    @Nullable private IntConsumer onPick;
    private int picked;

    public GroupColourPicker(@NonNull Context c) { this(c, null); }

    public GroupColourPicker(@NonNull Context c, @Nullable AttributeSet a) {
        super(c, a);
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < GroupLook.COLOURS; i++) {
            int colour = i;
            ImageView v = new ImageView(c);
            GradientDrawable d = new GradientDrawable();
            d.setColor(GroupLook.ground(c, i));
            d.setCornerRadius(18 * dp);
            v.setBackground(d);
            v.setScaleType(ImageView.ScaleType.CENTER);
            v.setImageTintList(ColorStateList.valueOf(Color.WHITE));
            v.setContentDescription(c.getString(GroupLook.NAMES[i]));
            v.setFocusable(true);
            v.setOnClickListener(x -> {
                Haptics.tick(c);
                pick(colour);
                if (onPick != null) onPick.accept(colour);
            });
            LayoutParams lp = new LayoutParams(Math.round(52 * dp), Math.round(52 * dp));
            if (i > 0) lp.setMarginStart(Math.round(10 * dp));
            addView(v, lp);
        }
        pick(0);
    }

    public void setOnPick(@Nullable IntConsumer l) { onPick = l; }

    public int picked() { return picked; }

    public void pick(int colour) {
        picked = colour;
        for (int i = 0; i < getChildCount(); i++) {
            ImageView v = (ImageView) getChildAt(i);
            v.setSelected(i == colour);
            v.setImageResource(i == colour ? R.drawable.ic_d_check : 0);
        }
    }
}
