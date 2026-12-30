package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ChosenTest {

    @Test
    public void nothingChosenIsTheList() {
        assertEquals(Chosen.Open.LIST, Chosen.open(false, 0, 0));
    }

    @Test
    public void whileTheAppIsInUseItStays() {
        assertEquals(Chosen.Open.COUNT, Chosen.open(true, 0, 0));
        assertEquals(Chosen.Open.COUNT, Chosen.open(true, Chosen.REMIND_MS - 1, 21));
    }

    @Test
    public void laterItSaysWhatComes() {
        assertEquals(Chosen.Open.REMIND, Chosen.open(true, Chosen.REMIND_MS, 0));
        assertEquals(Chosen.Open.REMIND, Chosen.open(true, Chosen.FORGET_MS - 1, 0));
    }

    @Test
    public void muchLaterTheListAgainButNeverOverAnUnsavedCount() {
        assertEquals(Chosen.Open.LIST, Chosen.open(true, Chosen.FORGET_MS, 0));
        assertEquals(Chosen.Open.REMIND, Chosen.open(true, Chosen.FORGET_MS * 10, 21));
    }
}
