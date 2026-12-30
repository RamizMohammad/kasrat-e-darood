package in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;

/** When the next reminder is due. 25 December 2026 is a Friday. */
public class RemindersTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final int ALL = 0b11111;
    /** 24 to 27 December. Isha is late on purpose: its nudge passes midnight. */
    private static final List<PrayerTimes.Day> DAYS = List.of(day(24), day(25), day(26), day(27));

    private static PrayerTimes.Day day(int d) {
        return PrayerTimes.Day.parse(LocalDate.of(2026, 12, d), IST, "05:40 07:10 12:20 15:50 18:00 23:50");
    }

    private static ZonedDateTime at(int day, int h, int m) {
        return ZonedDateTime.of(2026, 12, day, h, m, 0, 0, IST);
    }

    @Test
    public void dailyIsTodayThenTomorrow() {
        assertEquals(at(25, 21, 0), Reminders.nextDaily(at(25, 20, 59), "21:00", "0123456"));
        assertEquals(at(26, 21, 0), Reminders.nextDaily(at(25, 21, 0), "21:00", "0123456"));
    }

    @Test
    public void dailyKeepsToTheChosenDays() {
        assertEquals(at(28, 21, 0), Reminders.nextDaily(at(25, 21, 0), "21:00", "0"));     // Mondays
        assertNull(Reminders.nextDaily(at(25, 21, 0), "21:00", ""));
        assertNull(Reminders.nextDaily(at(25, 21, 0), "later", "0123456"));
    }

    @Test
    public void fridayComesOnceAWeek() {
        assertEquals(at(25, 10, 30), Reminders.nextFriday(at(24, 9, 0)));
        assertEquals(ZonedDateTime.of(2027, 1, 1, 10, 30, 0, 0, IST), Reminders.nextFriday(at(25, 10, 30)));
    }

    @Test
    public void prayerNudgeIsFifteenMinutesAfter() {
        Reminders.Nudge n = Reminders.nextPrayer(at(25, 12, 25), DAYS, ALL);
        assertEquals(at(25, 12, 35), n.at);
        assertEquals(1, n.prayer);
        n = Reminders.nextPrayer(at(25, 12, 35), DAYS, ALL);
        assertEquals(2, n.prayer);
    }

    @Test
    public void lateIshaNudgePassesMidnight() {
        Reminders.Nudge n = Reminders.nextPrayer(at(26, 0, 1), DAYS, ALL);
        assertEquals(at(26, 0, 5), n.at);
        assertEquals(4, n.prayer);
    }

    @Test
    public void onlyTheChosenPrayersNudge() {
        assertEquals(at(25, 18, 15), Reminders.nextPrayer(at(25, 12, 0), DAYS, 1 << 3).at);
        assertEquals(at(26, 18, 15), Reminders.nextPrayer(at(25, 18, 15), DAYS, 1 << 3).at);
        assertNull(Reminders.nextPrayer(at(25, 12, 0), DAYS, 0));
        assertNull(Reminders.nextPrayer(at(25, 12, 0), List.of(), ALL));
    }

    @Test
    public void sehriComesBeforeFajrAndIftarAtMaghrib() {
        Reminders.Nudge s = Reminders.nextSehri(at(25, 4, 0), DAYS, 45, d -> true);
        assertEquals(at(25, 4, 55), s.at);
        assertEquals(at(25, 5, 40), s.event);
        assertEquals(at(26, 4, 55), Reminders.nextSehri(at(25, 4, 55), DAYS, 45, d -> true).at);
        assertEquals(at(25, 18, 0), Reminders.nextIftar(at(25, 17, 59), DAYS, d -> true).at);
        assertEquals(at(26, 18, 0), Reminders.nextIftar(at(25, 18, 0), DAYS, d -> true).at);
    }

    @Test
    public void onlyOnDaysOfFasting() {
        LocalDate first = LocalDate.of(2026, 12, 26);
        assertEquals(at(26, 4, 55), Reminders.nextSehri(at(24, 20, 0), DAYS, 45, d -> !d.isBefore(first)).at);
        assertEquals(at(26, 18, 0), Reminders.nextIftar(at(24, 12, 0), DAYS, d -> !d.isBefore(first)).at);
        assertNull(Reminders.nextIftar(at(24, 12, 0), DAYS, d -> false));
    }
}
