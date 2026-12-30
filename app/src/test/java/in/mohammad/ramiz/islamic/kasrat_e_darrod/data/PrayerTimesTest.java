package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/** Saved prayer times: reading a line, and which prayer is next. */
public class PrayerTimesTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata"), UK = ZoneId.of("Europe/London");
    private static final String DELHI = "05:46 07:14 12:24 15:06 17:34 19:02";

    private static PrayerTimes.Day day(LocalDate d) { return PrayerTimes.Day.parse(d, IST, DELHI); }

    private static ZonedDateTime at(int day, int h, int m) { return ZonedDateTime.of(2026, 12, day, h, m, 0, 0, IST); }

    @Test
    public void readsALine() {
        PrayerTimes.Day d = day(LocalDate.of(2026, 12, 30));
        assertEquals(at(30, 5, 46), d.at(PrayerTimes.FAJR));
        assertEquals(at(30, 17, 34), d.at(PrayerTimes.MAGHRIB));
        assertEquals(at(30, 7, 14), d.sunrise());
    }

    @Test
    public void refusesWhatItCannotRead() {
        LocalDate d = LocalDate.of(2026, 12, 30);
        assertNull(PrayerTimes.Day.parse(d, IST, "05:46 07:14 12:24 15:06 17:34"));
        assertNull(PrayerTimes.Day.parse(d, IST, "05:46 07:14 12:24 15:06 17:34 -"));
        assertNull(PrayerTimes.Day.parse(d, IST, "05:46 - 12:24 15:06 17:34 19:02").sunrise());
    }

    @Test
    public void ishaAfterMidnightIsTheNextDay() {
        PrayerTimes.Day d = PrayerTimes.Day.parse(LocalDate.of(2026, 6, 21), UK, "02:30 04:43 13:03 18:40 21:22 00:10");
        assertEquals(ZonedDateTime.of(2026, 6, 22, 0, 10, 0, 0, UK), d.at(PrayerTimes.ISHA));
    }

    @Test
    public void nextIsTomorrowsFajrAfterIsha() {
        List<PrayerTimes.Day> days = List.of(day(LocalDate.of(2026, 12, 29)), day(LocalDate.of(2026, 12, 30)),
                day(LocalDate.of(2026, 12, 31)));
        PrayerTimes.Next n = PrayerTimes.next(at(30, 14, 14), days);
        assertEquals(2, n.prayer);
        assertEquals(52, PrayerTimes.minutes(at(30, 14, 14), n.at));
        n = PrayerTimes.next(at(30, 21, 0), days);
        assertEquals(PrayerTimes.FAJR, n.prayer);
        assertEquals(at(31, 5, 46), n.at);
        assertNull(PrayerTimes.next(at(30, 21, 0), List.of()));
    }

    @Test
    public void distanceDelhiToMumbai() {
        assertEquals(1150, Cities.km(28.65, 77.23, 19.07, 72.88), 15);
    }
}
