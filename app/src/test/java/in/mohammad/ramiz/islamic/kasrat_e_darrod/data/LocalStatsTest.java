package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.LocalLog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;

public class LocalStatsTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 31);

    private final List<LocalLog> logs = new ArrayList<>();

    private void log(String recitation, int count, LocalDate day, int hour) {
        LocalLog l = new LocalLog();
        l.recitationId = recitation;
        l.count = count;
        l.recitedAt = day.atTime(hour, 0).atZone(ZONE).toInstant().toEpochMilli();
        logs.add(l);
    }

    @Test
    public void nothingYet() {
        dto.MyStats s = LocalStats.of(logs, null, THURSDAY, ZONE);
        assertEquals(0, s.lifetime);
        assertEquals(0, s.currentStreak);
        assertEquals(0, LocalStats.best(s));
    }

    @Test
    public void daysWeekAndStreak() {
        log("a", 100, LocalDate.of(2026, 12, 25), 9);
        log("a", 33, LocalDate.of(2026, 12, 29), 0);
        log("b", 33, LocalDate.of(2026, 12, 30), 23);
        log("a", 10, THURSDAY, 6);
        log("a", 11, THURSDAY, 20);
        dto.MyStats s = LocalStats.of(logs, null, THURSDAY, ZONE);
        assertEquals(21, s.today);
        assertEquals(87, s.week);                    // from Monday
        assertEquals(187, s.lifetime);
        assertEquals(3, s.currentStreak);
        assertEquals(3, s.bestStreak);
        assertEquals(4, s.days.size());
        assertEquals(100, LocalStats.best(s));
        assertEquals(33, LocalStats.of(logs, "b", THURSDAY, ZONE).lifetime);
    }

    @Test
    public void aStreakLastsUntilTheNextDayEnds() {
        log("a", 33, LocalDate.of(2026, 12, 30), 9);
        assertEquals(1, LocalStats.of(logs, null, THURSDAY, ZONE).currentStreak);
        assertEquals(0, LocalStats.of(logs, null, THURSDAY.plusDays(1), ZONE).currentStreak);
    }
}
