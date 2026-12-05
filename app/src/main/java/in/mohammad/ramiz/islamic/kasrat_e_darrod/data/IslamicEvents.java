package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import java.util.ArrayList;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;

/**
 * Fixed days of the Hijri year for the Islamic calendar screen. Nights (Shab-e-Barat,
 * Laylat al-Qadr, Isra and Mi'raj) begin at Maghrib on the evening before the date.
 */
public final class IslamicEvents {

    public enum Kind { MAJOR, NIGHT, FAST, SEASON }

    public static final class Event {
        public final int month, day;
        @StringRes public final int name, note;
        public final Kind kind;

        Event(int month, int day, @StringRes int name, @StringRes int note, Kind kind) {
            this.month = month;
            this.day = day;
            this.name = name;
            this.note = note;
            this.kind = kind;
        }
    }

    private IslamicEvents() { }

    private static final List<Event> ALL = new ArrayList<>();

    static {
        add(1, 1, R.string.ev_new_year, R.string.ev_new_year_note, Kind.MAJOR);
        add(1, 9, R.string.ev_tasua, R.string.ev_tasua_note, Kind.FAST);
        add(1, 10, R.string.ev_ashura, R.string.ev_ashura_note, Kind.MAJOR);
        add(3, 12, R.string.ev_mawlid, R.string.ev_mawlid_note, Kind.MAJOR);
        add(7, 1, R.string.ev_rajab, R.string.ev_rajab_note, Kind.SEASON);
        add(7, 27, R.string.ev_isra, R.string.ev_night_note, Kind.NIGHT);
        add(8, 15, R.string.ev_barat, R.string.ev_night_note, Kind.NIGHT);
        add(9, 1, R.string.ev_ramadan, R.string.ev_ramadan_note, Kind.SEASON);
        add(9, 17, R.string.ev_badr, R.string.ev_badr_note, Kind.MAJOR);
        add(9, 21, R.string.ev_odd_night, R.string.ev_night_note, Kind.NIGHT);
        add(9, 23, R.string.ev_odd_night, R.string.ev_night_note, Kind.NIGHT);
        add(9, 25, R.string.ev_odd_night, R.string.ev_night_note, Kind.NIGHT);
        add(9, 27, R.string.ev_qadr, R.string.ev_qadr_note, Kind.NIGHT);
        add(9, 29, R.string.ev_odd_night, R.string.ev_night_note, Kind.NIGHT);
        add(10, 1, R.string.ev_eid_fitr, R.string.ev_eid_fitr_note, Kind.MAJOR);
        add(12, 1, R.string.ev_dhul_hijjah, R.string.ev_dhul_hijjah_note, Kind.SEASON);
        add(12, 8, R.string.ev_tarwiyah, R.string.ev_tarwiyah_note, Kind.SEASON);
        add(12, 9, R.string.ev_arafah, R.string.ev_arafah_note, Kind.FAST);
        add(12, 10, R.string.ev_eid_adha, R.string.ev_eid_adha_note, Kind.MAJOR);
        add(12, 11, R.string.ev_tashreeq, R.string.ev_tashreeq_note, Kind.SEASON);
        add(12, 12, R.string.ev_tashreeq, R.string.ev_tashreeq_note, Kind.SEASON);
        add(12, 13, R.string.ev_tashreeq, R.string.ev_tashreeq_note, Kind.SEASON);
    }

    private static void add(int m, int d, int name, int note, Kind k) {
        ALL.add(new Event(m, d, name, note, k));
    }

    /** Events on Hijri {@code day} of {@code month}, plus the white days (13–15) of every month. */
    @NonNull
    public static List<Event> on(int month, int day) {
        List<Event> out = new ArrayList<>();
        for (Event e : ALL) if (e.month == month && e.day == day) out.add(e);
        // The white days aren't fasted on the days of Tashreeq (13 Dhul Hijjah).
        if (day >= 13 && day <= 15 && !(month == 12 && day == 13)) {
            out.add(new Event(month, day, R.string.ev_white_days, R.string.ev_white_days_note, Kind.FAST));
        }
        return out;
    }

    /** The four sacred months: Muharram, Rajab, Dhul Qa'dah, Dhul Hijjah. */
    public static boolean sacred(int month) {
        return month == 1 || month == 7 || month == 11 || month == 12;
    }
}
