package in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

/** When the next reminder is due. 25 December 2026 is a Friday. */
public class RemindersTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String[] TIMES = {"05:40", "12:20", "15:50", "18:00", "23:50"};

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
        Reminders.Nudge n = Reminders.nextPrayer(at(25, 12, 25), TIMES, IST);
        assertEquals(at(25, 12, 35), n.at);
        assertEquals(1, n.prayer);
        n = Reminders.nextPrayer(at(25, 12, 35), TIMES, IST);
        assertEquals(2, n.prayer);
    }

    @Test
    public void lateIshaNudgePassesMidnight() {
        Reminders.Nudge n = Reminders.nextPrayer(at(26, 0, 1), TIMES, IST);
        assertEquals(at(26, 0, 5), n.at);
        assertEquals(4, n.prayer);
    }
}
