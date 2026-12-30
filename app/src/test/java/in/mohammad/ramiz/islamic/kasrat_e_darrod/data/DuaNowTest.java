package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class DuaNowTest {

    @Test
    public void midnightDoesNotStartTheNightAgain() {
        LocalDateTime late = LocalDateTime.of(2026, 12, 31, 23, 50);
        assertEquals("2026-12-31 NIGHT", DuaNow.key(late));
        assertEquals(DuaNow.key(late), DuaNow.key(late.plusMinutes(30)));
        assertEquals("2027-01-01 MORNING", DuaNow.key(late.plusHours(5)));
        assertNotEquals(DuaNow.key(late), DuaNow.key(late.plusDays(1)));
    }

    @Test
    public void nextIsTheOneAfterThenWhatWasSkipped() {
        List<TimeDuas.Dua> duas = TimeDuas.forSlot(TimeDuas.Slot.NIGHT);
        Set<String> done = new HashSet<>();
        assertEquals(0, DuaNow.next(duas, done, 0));
        done.add(duas.get(1).id);
        assertEquals(2, DuaNow.next(duas, done, 1));
        for (int i = 1; i < duas.size(); i++) done.add(duas.get(i).id);
        assertEquals(0, DuaNow.next(duas, done, duas.size() - 1));
        done.add(duas.get(0).id);
        assertEquals(-1, DuaNow.next(duas, done, 0));
    }

    @Test
    public void everyTimeOfDayHasDuasAndANext() {
        for (TimeDuas.Slot s : TimeDuas.Slot.values()) {
            Set<String> ids = new HashSet<>();
            for (TimeDuas.Dua d : TimeDuas.forSlot(s)) ids.add(d.id);
            assertEquals(TimeDuas.forSlot(s).size(), ids.size());
        }
        assertEquals(TimeDuas.Slot.MORNING, TimeDuas.Slot.NIGHT.next());
    }
}
