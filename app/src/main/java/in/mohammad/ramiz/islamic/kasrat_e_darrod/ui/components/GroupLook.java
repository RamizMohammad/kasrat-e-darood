package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * How a group looks: one of five colours and the first letters of its name.
 *
 * The colour is kept in the group's avatar code as "h0" to "h4". A group made before that
 * (an emblem code, or none) gets a colour from its id, so it is the same on every phone.
 */
public final class GroupLook {
    public static final int COLOURS = 5;
    private static final Pattern CODE = Pattern.compile("^grp1:(?:[a-z][0-9]{1,2}\\.)*h([0-9]{1,2})(?:\\.|$)");
    private static final int[] GROUND = {R.color.d_group_0, R.color.d_group_1, R.color.d_group_2, R.color.d_group_3, R.color.d_group_4};
    private static final int[] BADGE = {R.color.d_tile_calendar, R.color.d_tile_groups, R.color.d_tile_reminders,
            R.color.d_tile_history, R.color.d_tile_darood};
    private static final int[] LETTERS = {R.color.d_tile_calendar_icon, R.color.d_tile_groups_icon, R.color.d_tile_reminders_icon,
            R.color.d_tile_history_icon, R.color.d_tile_darood_icon};
    static final int[] NAMES = {R.string.g_colour_0, R.string.g_colour_1, R.string.g_colour_2, R.string.g_colour_3, R.string.g_colour_4};

    private GroupLook() { }

    public static int colour(@Nullable String avatar, @Nullable String groupId) {
        if (avatar != null) {
            Matcher m = CODE.matcher(avatar);
            if (m.find()) return Integer.parseInt(m.group(1)) % COLOURS;
        }
        return groupId == null ? 2 : Math.floorMod(groupId.hashCode(), COLOURS);
    }

    /** What the server stores. */
    @NonNull
    public static String code(int colour) { return "grp1:h" + Math.floorMod(colour, COLOURS); }

    /** "Khan Household" → KH, "Family" → FA. Arabic and Urdu letters join up, so there only the first one. */
    @NonNull
    public static String initials(@Nullable String name) {
        List<String> words = new ArrayList<>();
        for (String w : (name == null ? "" : name).split("[\\s,.\\-–—&/()\"'’]+")) {
            if (!w.isEmpty() && Character.isLetterOrDigit(w.codePointAt(0))) words.add(w);
        }
        if (words.isEmpty()) return "";
        String first = letter(words.get(0), 0), second = "";
        byte d = Character.getDirectionality(first.codePointAt(0));
        boolean joined = d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC;
        if (!joined && words.size() > 1) second = letter(words.get(1), 0);
        else if (!joined && words.get(0).length() > first.length()) second = letter(words.get(0), first.length());
        return (first + second).toUpperCase(Locale.ROOT);
    }

    /** One written letter with its marks. */
    @NonNull
    private static String letter(@NonNull String word, int from) {
        BreakIterator it = BreakIterator.getCharacterInstance(Locale.ROOT);
        it.setText(word);
        int end = it.following(from);
        return word.substring(from, end == BreakIterator.DONE ? word.length() : end);
    }

    @ColorInt
    public static int ground(@NonNull Context ctx, int colour) { return ContextCompat.getColor(ctx, GROUND[colour]); }

    @ColorInt
    static int badge(@NonNull Context ctx, int colour) { return ContextCompat.getColor(ctx, BADGE[colour]); }

    @ColorInt
    static int letters(@NonNull Context ctx, int colour) { return ContextCompat.getColor(ctx, LETTERS[colour]); }

    /** Fills a page's top with a colour, rounded at the bottom. */
    public static void hero(@NonNull View v, @ColorInt int color) {
        float r = 28 * v.getResources().getDisplayMetrics().density;
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        v.setBackground(d);
    }

    /** White clock and battery, for a page whose top is coloured in both themes. */
    public static void lightBars(@NonNull Activity a, boolean bottomToo) {
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(a.getWindow(), a.getWindow().getDecorView());
        c.setAppearanceLightStatusBars(false);
        if (bottomToo) c.setAppearanceLightNavigationBars(false);
    }
}
