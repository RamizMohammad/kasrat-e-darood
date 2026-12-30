package in.mohammad.ramiz.islamic.kasrat_e_darrod.widget;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;

/** Days in a row from the widget's own copy, which can be older than today. */
public class TodayWidgetTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 30);

    @Test
    public void goesOnOnlyAfterADayWithDarood() {
        assertEquals(14, TodayWidget.streakNow("2026-12-30", TODAY, 0, 14));
        assertEquals(14, TodayWidget.streakNow("2026-12-29", TODAY, 100, 14));
        assertEquals(0, TodayWidget.streakNow("2026-12-29", TODAY, 0, 14));
        assertEquals(0, TodayWidget.streakNow("2026-12-28", TODAY, 100, 14));
        assertEquals(0, TodayWidget.streakNow(null, TODAY, 100, 14));
    }
}
