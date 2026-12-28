package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** A count that is retried after a timeout must keep the uuids it was sent with. */
public class LogPartTest {

    @Test
    public void retryWithoutCountingMoreSendsTheSameUuid() {
        List<LogPart> parts = new ArrayList<>();
        LogPart.seal(parts, 33);
        String uuid = parts.get(0).uuid;
        LogPart.seal(parts, 33);
        assertEquals(1, parts.size());
        assertEquals(uuid, parts.get(0).uuid);
    }

    @Test
    public void countingOnAfterATimeoutAddsASecondPart() {
        List<LogPart> parts = new ArrayList<>();
        LogPart.seal(parts, 33);
        String uuid = parts.get(0).uuid;
        LogPart.seal(parts, 40);
        assertEquals(2, parts.size());
        assertEquals(uuid, parts.get(0).uuid);
        assertEquals(33, parts.get(0).count);
        assertEquals(7, parts.get(1).count);
        assertNotEquals(uuid, parts.get(1).uuid);
    }

    @Test
    public void countingDownShrinksTheNewestPartFirst() {
        List<LogPart> parts = new ArrayList<>();
        LogPart.seal(parts, 33);
        String uuid = parts.get(0).uuid;
        LogPart.seal(parts, 40);
        LogPart.trim(parts, 30);
        assertEquals(1, parts.size());
        assertEquals(uuid, parts.get(0).uuid);
        assertEquals(30, parts.get(0).count);
        LogPart.trim(parts, 0);
        assertEquals(0, parts.size());
    }

    @Test
    public void trimmingToMoreThanWasSentChangesNothing() {
        List<LogPart> parts = new ArrayList<>();
        LogPart.seal(parts, 10);
        LogPart.trim(parts, 25);
        assertEquals(10, LogPart.sum(parts));
    }
}
