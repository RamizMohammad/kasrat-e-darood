package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;

/** Saved totals shown later, without internet: yesterday's number must not pass for today's. */
public class TotalsSnapshotTest {
    private static Totals.Snapshot from(int daysAgo, long today, long streak) {
        return new Totals.Snapshot(today, 0, 0, streak, 0, LocalDate.now().minusDays(daysAgo));
    }

    @Test
    public void todayIsOnlyFromToday() {
        assertEquals(640, from(0, 640, 3).today());
        assertEquals(0, from(1, 640, 3).today());
    }

    @Test
    public void countingOfflineKeepsTheRowOfDays() {
        assertEquals(3, from(0, 640, 3).streak(0));      // counted today, all sent
        assertEquals(3, from(0, 640, 3).streak(50));     // today was already in the 3
        assertEquals(4, from(0, 0, 3).streak(50));       // first count of today, still here
        assertEquals(3, from(1, 640, 3).streak(0));      // saved yesterday, nothing yet today
        assertEquals(4, from(1, 640, 3).streak(50));
    }

    @Test
    public void anOldCopySaysNothing() {
        assertEquals(0, from(5, 640, 3).streak(0));
        assertEquals(1, from(5, 640, 3).streak(50));
    }
}
