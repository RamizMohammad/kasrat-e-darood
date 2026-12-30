package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class ForKhatmTest {

    @Test
    public void theLastDayStillCounts() {
        LocalDate day = LocalDate.of(2027, 1, 6);
        assertFalse(ForKhatm.over("2027-01-06", day));
        assertTrue(ForKhatm.over("2027-01-05", day));
        assertFalse(ForKhatm.over(null, day));
        assertFalse(ForKhatm.over("?", day));
    }
}
