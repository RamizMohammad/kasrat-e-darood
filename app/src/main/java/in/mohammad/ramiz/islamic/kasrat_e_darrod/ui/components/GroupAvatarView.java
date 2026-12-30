package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/** A group's badge: the first letters of its name in white on a square of its colour. */
public final class GroupAvatarView extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    @NonNull private String letters = "";

    public GroupAvatarView(@NonNull Context context) { this(context, null); }

    public GroupAvatarView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        text.setTypeface(ResourcesCompat.getFont(context, R.font.poppins_extrabold));
        text.setTextAlign(Paint.Align.CENTER);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        colours(2);
    }

    public void setGroup(@Nullable String avatar, @Nullable String groupId, @Nullable String name) {
        letters = GroupLook.initials(name);
        colours(GroupLook.colour(avatar, groupId));
        invalidate();
    }

    private void colours(int c) {
        fill.setColor(GroupLook.badge(getContext(), c));
        text.setColor(GroupLook.letters(getContext(), c));
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 3f;
        c.drawRoundRect(0, 0, w, h, r, r, fill);
        if (letters.isEmpty()) return;
        text.setTextSize(h * 0.35f);
        float wide = text.measureText(letters);
        if (wide > w * 0.76f) text.setTextSize(h * 0.35f * w * 0.76f / wide);
        c.drawText(letters, w / 2f, h / 2f - (text.ascent() + text.descent()) / 2f, text);
    }
}
