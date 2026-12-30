package in.mohammad.ramiz.islamic.kasrat_e_darrod.util;

import android.content.Context;
import android.content.res.Configuration;
import android.util.TypedValue;
import android.widget.TextView;

import androidx.annotation.NonNull;

/**
 * Settings → Text size, on top of the size chosen in the phone's own settings. BaseActivity puts
 * it under every screen, so dialogs and sheets follow too.
 */
public final class TextSize {

    /** Normal, Large, Largest. */
    private static final float[] SCALE = {1f, 1.2f, 1.4f};
    /** Phone and app together: past this, words no longer fit beside each other. */
    static final float MOST = 2f;

    private TextSize() { }

    /** What the phone's {@code system} scale becomes with this choice. */
    static float scale(float system, int choice) {
        float s = system * SCALE[Math.max(0, Math.min(SCALE.length - 1, choice))];
        return Math.max(system, Math.min(s, MOST));
    }

    @NonNull
    public static Context wrap(@NonNull Context base) {
        int choice = new AppPrefs(base).textSize();
        if (choice == 0) return base;
        Configuration c = new Configuration();                       // only the text size is changed
        c.fontScale = scale(base.getResources().getConfiguration().fontScale, choice);
        return base.createConfigurationContext(c);
    }

    /** For words that have to stay beside others (the bottom bar): never taller than this. */
    public static void cap(@NonNull TextView t, float dp) {
        float most = dp * t.getResources().getDisplayMetrics().density;
        if (t.getTextSize() > most) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, most);
    }
}
