package in.mohammad.ramiz.islamic.kasrat_e_darrod.update;

import static org.junit.Assert.assertEquals;

import com.google.android.play.core.install.model.AppUpdateType;

import org.junit.Test;

public class AppUpdatesTest {

    @Test
    public void usuallyInTheBackground() {
        assertEquals(AppUpdateType.FLEXIBLE, AppUpdates.kind(0, null, true, true, false));
        assertEquals(AppUpdateType.FLEXIBLE, AppUpdates.kind(3, 29, true, true, false));
    }

    @Test
    public void notTwiceInThreeDays() {
        assertEquals(AppUpdates.NONE, AppUpdates.kind(0, 2, true, true, true));
        assertEquals(AppUpdates.NONE, AppUpdates.kind(0, 60, true, true, true));
    }

    @Test
    public void importantOrLongIgnoredTakesTheWholePage() {
        assertEquals(AppUpdateType.IMMEDIATE, AppUpdates.kind(4, null, true, true, true));
        assertEquals(AppUpdateType.IMMEDIATE, AppUpdates.kind(0, 30, true, true, false));
    }

    @Test
    public void onlyWhatPlayAllows() {
        assertEquals(AppUpdateType.FLEXIBLE, AppUpdates.kind(5, 90, false, true, false));
        assertEquals(AppUpdates.NONE, AppUpdates.kind(0, 0, true, false, false));
    }
}
