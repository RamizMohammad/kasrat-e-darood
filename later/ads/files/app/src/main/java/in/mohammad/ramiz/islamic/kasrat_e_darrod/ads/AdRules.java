package in.mohammad.ramiz.islamic.kasrat_e_darrod.ads;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads an ad before anyone sees it. No betting, trading, dating or vulgar ads, and what goes with
 * them (easy money, loans, drink, astrology): the words are in res/raw/ad_words.txt, in English,
 * Roman Hindi / Urdu, Hindi, Urdu and Arabic, because Google's own filters don't cover Hindi and
 * Urdu well. An ad in any other script can't be checked, so it isn't shown either.
 *
 * Better a clean ad too few than a bad one too many.
 */
final class AdRules {

    private static final class Word {
        final String text, group;
        Word(String text, String group) { this.text = text; this.group = group; }
    }

    private final List<Word> words = new ArrayList<>();

    /** {@code list}: the text of ad_words.txt. {@code more}: words from the server. */
    AdRules(@NonNull String list, @Nullable Collection<String> more) {
        String group = "other";
        for (String line : list.split("\n")) {
            line = line.trim();
            if (line.startsWith("//")) continue;
            if (line.startsWith("#")) {
                group = line.substring(1).trim();
                continue;
            }
            for (String w : line.split(",")) add(w, group);
        }
        if (more != null) for (String w : more) add(w, "server");
    }

    private void add(@Nullable String raw, @NonNull String group) {
        if (raw == null) return;
        boolean longer = raw.trim().endsWith("*");
        String w = clean(raw);
        if (!w.isEmpty()) words.add(new Word(" " + w + (longer ? "" : " "), group));
    }

    /** Which rule one of these texts breaks, or null when all are fine. */
    @Nullable
    String broken(@NonNull String... texts) {
        for (String t : texts) {
            if (t == null || t.isEmpty()) continue;
            if (!readable(t)) return "language";
            String s = " " + clean(t) + " ";
            for (Word w : words) if (s.contains(w.text)) return w.group;
        }
        return null;
    }

    /** Only scripts the word list knows. */
    private static boolean readable(@NonNull String t) {
        return t.codePoints().filter(Character::isLetter).allMatch(c -> {
            Character.UnicodeScript s = Character.UnicodeScript.of(c);
            return s == Character.UnicodeScript.LATIN || s == Character.UnicodeScript.DEVANAGARI
                    || s == Character.UnicodeScript.ARABIC || s == Character.UnicodeScript.COMMON
                    || s == Character.UnicodeScript.INHERITED;
        });
    }

    private static final Map<Integer, String> SAME = new LinkedHashMap<>();
    static {
        // The same letter typed on different keyboards.
        SAME.put(0x064A, "\u06CC");        // Arabic yeh → Urdu yeh
        SAME.put(0x0649, "\u06CC");
        SAME.put(0x0643, "\u06A9");        // Arabic kaf → Urdu kaf
        SAME.put(0x0647, "\u06C1");        // Arabic heh → Urdu heh
        SAME.put(0x0629, "\u06C1");
        SAME.put(0x0623, "\u0627");        // alef with a hamza
        SAME.put(0x0625, "\u0627");
        SAME.put(0x0901, "\u0902");        // Hindi: chandrabindu → bindu
        SAME.put(0x093C, "");              // Hindi: the dot below
        SAME.put(0x200C, "");              // joiners, and marks nobody sees
        SAME.put(0x200D, "");
        SAME.put(0x00AD, "");
        SAME.put(0x200B, "");
    }

    /** Small letters, one form for each letter, one space between words, nothing else. */
    @NonNull
    static String clean(@NonNull String raw) {
        String s = Normalizer.normalize(raw, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        s.codePoints().forEach(c -> {
            String same = SAME.get(c);
            if (same != null) out.append(same);
            else if (c >= 0x064B && c <= 0x0652) return;                 // Arabic vowel marks
            else if (Character.isLetterOrDigit(c) || Character.getType(c) == Character.NON_SPACING_MARK
                    || Character.getType(c) == Character.COMBINING_SPACING_MARK) out.appendCodePoint(c);
            else if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') out.append(' ');
        });
        return out.toString().trim();
    }
}
