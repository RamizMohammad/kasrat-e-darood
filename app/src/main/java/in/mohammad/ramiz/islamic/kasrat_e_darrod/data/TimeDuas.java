package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * Everyday duas for the moment you're in (Home's card and ui/home/DuaActivity): waking up and leaving home in
 * the morning, eating and the masjid at midday, coming home in the evening,
 * sleeping at night. All from Hisn al-Muslim / the sunnah; the Arabic and
 * transliteration are fixed, titles and meanings follow the app language.
 */
public final class TimeDuas {

    public enum Slot {
        MORNING(R.string.dua_slot_morning), MIDDAY(R.string.dua_slot_midday),
        EVENING(R.string.dua_slot_evening), NIGHT(R.string.dua_slot_night);

        @StringRes public final int label;

        Slot(@StringRes int label) { this.label = label; }

        /** Morning 4–11, midday 11–16, evening 16–20, night 20–4 (phone's local time). */
        @NonNull
        public static Slot now() { return at(LocalDateTime.now()); }

        @NonNull
        public static Slot at(@NonNull LocalDateTime t) {
            int h = t.getHour();
            if (h >= 4 && h < 11) return MORNING;
            if (h >= 11 && h < 16) return MIDDAY;
            if (h >= 16 && h < 20) return EVENING;
            return NIGHT;
        }

        @NonNull
        public Slot next() { return values()[(ordinal() + 1) % values().length]; }
    }

    public static final class Dua {
        /** What is kept when it was recited (data/DuaNow). */
        public final String id;
        @StringRes public final int title, meaning;
        public final String arabic, transliteration, reference;

        Dua(String id, @StringRes int title, String arabic, String transliteration, @StringRes int meaning, String reference) {
            this.id = id;
            this.title = title;
            this.arabic = arabic;
            this.transliteration = transliteration;
            this.meaning = meaning;
            this.reference = reference;
        }
    }

    private TimeDuas() { }

    public static final Dua WAKING = new Dua("dua_waking", R.string.dua_waking,
            "الْحَمْدُ لِلَّهِ الَّذِي أَحْيَانَا بَعْدَ مَا أَمَاتَنَا وَإِلَيْهِ النُّشُورُ",
            "Al-ḥamdu lillāhil-ladhī aḥyānā baʿda mā amātanā wa ilayhin-nushūr",
            R.string.dua_waking_meaning, "Sahih al-Bukhari 6312");
    public static final Dua LEAVING_HOME = new Dua("dua_leaving_home", R.string.dua_leaving_home,
            "بِسْمِ اللَّهِ، تَوَكَّلْتُ عَلَى اللَّهِ، وَلَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
            "Bismillāh, tawakkaltu ʿalallāh, wa lā ḥawla wa lā quwwata illā billāh",
            R.string.dua_leaving_home_meaning, "Abu Dawud 5095 · Tirmidhi 3426");
    public static final Dua TRAVEL = new Dua("dua_travel", R.string.dua_travel,
            "سُبْحَانَ الَّذِي سَخَّرَ لَنَا هَذَا وَمَا كُنَّا لَهُ مُقْرِنِينَ وَإِنَّا إِلَى رَبِّنَا لَمُنْقَلِبُونَ",
            "Subḥānal-ladhī sakhkhara lanā hādhā wa mā kunnā lahu muqrinīn, wa innā ilā rabbinā lamunqalibūn",
            R.string.dua_travel_meaning, "Quran 43:13–14");
    public static final Dua ENTER_MASJID = new Dua("dua_enter_masjid", R.string.dua_enter_masjid,
            "اللَّهُمَّ افْتَحْ لِي أَبْوَابَ رَحْمَتِكَ",
            "Allāhummaftaḥ lī abwāba raḥmatik",
            R.string.dua_enter_masjid_meaning, "Sahih Muslim 713");
    public static final Dua LEAVE_MASJID = new Dua("dua_leave_masjid", R.string.dua_leave_masjid,
            "اللَّهُمَّ إِنِّي أَسْأَلُكَ مِنْ فَضْلِكَ",
            "Allāhumma innī as'aluka min faḍlik",
            R.string.dua_leave_masjid_meaning, "Sahih Muslim 713");
    public static final Dua BEFORE_EATING = new Dua("dua_before_eating", R.string.dua_before_eating,
            "بِسْمِ اللَّهِ",
            "Bismillāh · (forgot? Bismillāhi awwalahu wa ākhirah)",
            R.string.dua_before_eating_meaning, "Abu Dawud 3767 · Tirmidhi 1858");
    public static final Dua AFTER_EATING = new Dua("dua_after_eating", R.string.dua_after_eating,
            "الْحَمْدُ لِلَّهِ الَّذِي أَطْعَمَنِي هَذَا وَرَزَقَنِيهِ مِنْ غَيْرِ حَوْلٍ مِنِّي وَلَا قُوَّةٍ",
            "Al-ḥamdu lillāhil-ladhī aṭʿamanī hādhā wa razaqanīhi min ghayri ḥawlin minnī wa lā quwwah",
            R.string.dua_after_eating_meaning, "Abu Dawud 4023 · Tirmidhi 3458");
    public static final Dua ENTER_HOME = new Dua("dua_enter_home", R.string.dua_enter_home,
            "بِسْمِ اللَّهِ وَلَجْنَا، وَبِسْمِ اللَّهِ خَرَجْنَا، وَعَلَى رَبِّنَا تَوَكَّلْنَا",
            "Bismillāhi walajnā, wa bismillāhi kharajnā, wa ʿalā rabbinā tawakkalnā",
            R.string.dua_enter_home_meaning, "Abu Dawud 5096");
    public static final Dua SLEEPING = new Dua("dua_sleeping", R.string.dua_sleeping,
            "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا",
            "Bismika Allāhumma amūtu wa aḥyā",
            R.string.dua_sleeping_meaning, "Sahih al-Bukhari 6324");

    /** The duas for a time of day, most relevant first. */
    @NonNull
    public static List<Dua> forSlot(@NonNull Slot slot) {
        List<Dua> out = new ArrayList<>();
        switch (slot) {
            case MORNING:
                out.add(WAKING); out.add(LEAVING_HOME); out.add(TRAVEL); out.add(ENTER_MASJID); out.add(LEAVE_MASJID);
                break;
            case MIDDAY:
                out.add(BEFORE_EATING); out.add(AFTER_EATING); out.add(ENTER_MASJID); out.add(LEAVE_MASJID); out.add(TRAVEL);
                break;
            case EVENING:
                out.add(ENTER_HOME); out.add(ENTER_MASJID); out.add(LEAVE_MASJID); out.add(BEFORE_EATING); out.add(AFTER_EATING);
                break;
            default:
                out.add(SLEEPING); out.add(AFTER_EATING); out.add(ENTER_HOME); out.add(WAKING);
                break;
        }
        return out;
    }
}
