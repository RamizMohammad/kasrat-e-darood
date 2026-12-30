package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.util.Random;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * A designed picture, stored in the account's {@code avatar} field:
 * {@code "av1:w0.s0.n0.k2.f2…"}, one letter per part and one number per choice. The server only
 * checks that shape (app/schemas/user.py), so parts can be added here alone.
 *
 * Everyone wears an Islamic head covering: caps, turbans and the ghutra for brothers, hijab,
 * khimar and niqab for sisters. The face can be left out. Pictures made before 3.2 (open hair,
 * beanies, headphones; no "w") are read as the nearest of these, see {@link #old}.
 */
public final class AvatarSpec {

    public static final String PREFIX = "av1:";
    /** Head coverings from here on are for sisters. */
    public static final int FIRST_SISTER = 6;
    public static final int TURBAN = 3, TURBAN_TAIL = 4, GHUTRA = 5, HIJAB = 6, HIJAB_BAND = 7, KHIMAR = 8, NIQAB = 9;

    /** One customisable part, in the order the studio shows them. */
    public enum Part {
        HEAD('w', 10, R.string.avs_head, false),
        HEAD_COLOR('s', 10, R.string.avs_head_color, true),
        FACE('n', 2, R.string.avs_face, false),
        SKIN('k', 8, R.string.avs_skin, true),
        BEARD('f', 4, R.string.avs_beard, false),
        HAIR_COLOR('c', 8, R.string.avs_beard_color, true),
        EYES('e', 5, R.string.avs_eyes, false),
        BROWS('b', 3, R.string.avs_brows, false),
        MOUTH('m', 4, R.string.avs_mouth, false),
        GLASSES('g', 3, R.string.avs_glasses, false),
        OUTFIT('o', 10, R.string.avs_outfit, true),
        PATTERN('p', 5, R.string.avs_pattern, false),
        BACKDROP('d', 12, R.string.avs_backdrop, true);

        public final char key;
        public final int count;
        @StringRes public final int label;
        /** Shown as colour swatches rather than little pictures. */
        public final boolean swatch;

        Part(char key, int count, @StringRes int label, boolean swatch) {
            this.key = key;
            this.count = count;
            this.label = label;
            this.swatch = swatch;
        }
    }

    private final int[] v = new int[Part.values().length];

    public AvatarSpec() {
        v[Part.SKIN.ordinal()] = 2;
        v[Part.PATTERN.ordinal()] = 1;
        v[Part.BACKDROP.ordinal()] = 1;
    }

    public int get(@NonNull Part p) {
        return v[p.ordinal()];
    }

    public boolean sister() { return get(Part.HEAD) >= FIRST_SISTER; }

    public boolean faceless() { return get(Part.FACE) == 1; }

    /** Whether this part can be seen with the other choices (no beard under a hijab…). */
    public boolean has(@NonNull Part p) {
        switch (p) {
            case BEARD:
            case HAIR_COLOR: return !sister();
            case EYES:
            case BROWS:
            case GLASSES: return !faceless();
            case MOUTH: return !faceless() && get(Part.HEAD) != NIQAB;
            default: return true;
        }
    }

    /** The first choice offered for a part, and how many: a head covering is a brother's or a sister's. */
    public int from(@NonNull Part p) { return p == Part.HEAD && sister() ? FIRST_SISTER : 0; }

    public int choices(@NonNull Part p) {
        return p != Part.HEAD ? p.count : sister() ? p.count - FIRST_SISTER : FIRST_SISTER;
    }

    @NonNull
    public AvatarSpec with(@NonNull Part p, int value) {
        AvatarSpec c = copy();
        c.v[p.ordinal()] = clamp(p, value);
        return c;
    }

    @NonNull
    public AvatarSpec copy() {
        AvatarSpec c = new AvatarSpec();
        System.arraycopy(v, 0, c.v, 0, v.length);
        return c;
    }

    private static int clamp(Part p, int value) {
        return value < 0 || value >= p.count ? 0 : value;
    }

    public static boolean isSpec(@Nullable String value) {
        return value != null && value.startsWith(PREFIX);
    }

    /** Parse leniently (unknown keys / bad numbers fall back to defaults). */
    @NonNull
    public static AvatarSpec parse(@Nullable String value) {
        AvatarSpec s = new AvatarSpec();
        if (!isSpec(value)) return s;
        int[] codes = new int[26];
        java.util.Arrays.fill(codes, -1);
        for (String token : value.substring(PREFIX.length()).split("\\.")) {
            if (token.length() < 2 || token.charAt(0) < 'a' || token.charAt(0) > 'z') continue;
            try {
                codes[token.charAt(0) - 'a'] = Integer.parseInt(token.substring(1));
            } catch (NumberFormatException ignored) {
                // Left at its default.
            }
        }
        if (codes['w' - 'a'] < 0) return old(codes);
        for (Part p : Part.values()) {
            int n = codes[p.key - 'a'];
            if (n >= 0) s.v[p.ordinal()] = clamp(p, n);
        }
        return s;
    }

    /** From before 3.2: h = hair, x = hat, f = beard, and more eyes, mouths, brows and glasses. */
    private static AvatarSpec old(int[] codes) {
        int hair = codes['h' - 'a'], hat = codes['x' - 'a'], beard = codes['f' - 'a'], eyes = codes['e' - 'a'],
                mouth = codes['m' - 'a'], brows = codes['b' - 'a'], glasses = codes['g' - 'a'];
        AvatarSpec s = new AvatarSpec();
        for (Part p : new Part[]{Part.SKIN, Part.HAIR_COLOR, Part.OUTFIT, Part.BACKDROP}) {
            int n = codes[p.key - 'a'];
            if (n >= 0) s.v[p.ordinal()] = clamp(p, n);
        }
        // A bun, long hair or a bob, lashes, a flower band; a beard decides against it.
        boolean sister = beard <= 0 && (hair >= 5 && hair <= 7 || eyes == 5 || hat == 4);
        s.v[Part.HEAD.ordinal()] = sister ? HIJAB : hat == 1 ? 2 : hat == 2 ? 1 : 0;
        s.v[Part.HEAD_COLOR.ordinal()] = sister ? (Math.max(0, codes['o' - 'a']) + 3) % Part.HEAD_COLOR.count : 0;
        s.v[Part.BEARD.ordinal()] = beard <= 0 ? 0 : beard == 4 ? 2 : 1;
        s.v[Part.EYES.ordinal()] = eyes == 5 ? 4 : eyes == 4 ? 0 : clamp(Part.EYES, eyes);
        s.v[Part.MOUTH.ordinal()] = mouth == 5 ? 1 : mouth == 3 ? 0 : clamp(Part.MOUTH, mouth);
        s.v[Part.BROWS.ordinal()] = clamp(Part.BROWS, brows);
        s.v[Part.GLASSES.ordinal()] = glasses == 3 ? 2 : clamp(Part.GLASSES, glasses);
        return s;
    }

    @NonNull
    public String encode() {
        StringBuilder sb = new StringBuilder(PREFIX);
        Part[] parts = Part.values();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append('.');
            sb.append(parts[i].key).append(v[i]);
        }
        return sb.toString();
    }

    /** "Surprise me": another look for the same person (brother or sister, with or without a face). */
    @NonNull
    public AvatarSpec shuffled(@NonNull Random r) {
        AvatarSpec s = new AvatarSpec();
        for (Part p : Part.values()) s.v[p.ordinal()] = from(p) + r.nextInt(choices(p));
        s.v[Part.FACE.ordinal()] = get(Part.FACE);
        s.v[Part.SKIN.ordinal()] = get(Part.SKIN);
        if (!sister() && r.nextBoolean()) s.v[Part.HEAD_COLOR.ordinal()] = 0;      // white, most of the time
        if (r.nextInt(3) > 0) s.v[Part.GLASSES.ordinal()] = 0;
        if (r.nextInt(4) > 0) s.v[Part.HAIR_COLOR.ordinal()] = r.nextInt(3);
        return s;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof AvatarSpec && java.util.Arrays.equals(v, ((AvatarSpec) o).v);
    }

    @Override
    public int hashCode() {
        return java.util.Arrays.hashCode(v);
    }
}
