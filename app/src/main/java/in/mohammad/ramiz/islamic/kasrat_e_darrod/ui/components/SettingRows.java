package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import com.google.android.material.materialswitch.MaterialSwitch;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;

/** The lines of Me, Settings and About: a heading, then a group of them with thin lines between. */
public final class SettingRows {

    public interface Toggled { void on(boolean on); }

    private SettingRows() { }

    /** Adds a heading (0 = none) and returns the group to put lines in. */
    @NonNull
    public static LinearLayout group(@NonNull LinearLayout parent, @StringRes int title) {
        Context ctx = parent.getContext();
        if (title != 0) {
            TextView head = (TextView) LayoutInflater.from(ctx).inflate(R.layout.item_d_section, parent, false);
            head.setText(title);
            parent.addView(head);
        }
        LinearLayout g = new LinearLayout(ctx);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setDividerDrawable(ContextCompat.getDrawable(ctx, R.drawable.d_divider));
        g.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        parent.addView(g, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return g;
    }

    /** {@code click} null: a line that only tells something. */
    @NonNull
    public static View line(@NonNull LinearLayout group, @DrawableRes int icon, @NonNull CharSequence label,
                            @Nullable CharSequence sub, @Nullable CharSequence value, @Nullable View.OnClickListener click) {
        View v = LayoutInflater.from(group.getContext()).inflate(R.layout.item_d_setting, group, false);
        if (icon != 0) {
            v.findViewById(R.id.set_tile).setVisibility(View.VISIBLE);
            ((ImageView) v.findViewById(R.id.set_icon)).setImageResource(icon);
        }
        words(v, label, sub);
        TextView t = v.findViewById(R.id.set_value);
        t.setText(value);
        t.setVisibility(value == null ? View.GONE : View.VISIBLE);
        v.findViewById(R.id.set_next).setVisibility(click == null ? View.GONE : View.VISIBLE);
        if (click == null) {
            v.setBackground(null);
        } else {
            v.setFocusable(true);
            v.setOnClickListener(x -> {
                Haptics.tick(x.getContext());
                click.onClick(x);
            });
        }
        group.addView(v);
        return v;
    }

    @NonNull
    public static View toggle(@NonNull LinearLayout group, @NonNull CharSequence label, @Nullable CharSequence sub,
                              boolean on, @NonNull Toggled done) {
        View v = LayoutInflater.from(group.getContext()).inflate(R.layout.item_d_switch, group, false);
        words(v, label, sub);
        MaterialSwitch sw = v.findViewById(R.id.set_switch);
        sw.setChecked(on);
        sw.setSaveEnabled(false);                    // every line has the same id: each keeps its own state
        v.setFocusable(true);
        v.setOnClickListener(x -> {
            sw.setChecked(!sw.isChecked());
            done.on(sw.isChecked());
            Haptics.tick(x.getContext());            // after, so turning vibration on can be felt
        });
        ViewCompat.setAccessibilityDelegate(v, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(sw.isChecked());
            }
        });
        group.addView(v);
        return v;
    }

    /** Until the server's answer is here, its lines are grey and can't be tapped. */
    public static void enable(@NonNull View line, boolean on) {
        line.setEnabled(on);
        line.setAlpha(on ? 1f : 0.5f);
    }

    private static void words(@NonNull View v, @NonNull CharSequence label, @Nullable CharSequence sub) {
        ((TextView) v.findViewById(R.id.set_label)).setText(label);
        TextView s = v.findViewById(R.id.set_sub);
        s.setText(sub);
        s.setVisibility(sub == null ? View.GONE : View.VISIBLE);
    }
}
