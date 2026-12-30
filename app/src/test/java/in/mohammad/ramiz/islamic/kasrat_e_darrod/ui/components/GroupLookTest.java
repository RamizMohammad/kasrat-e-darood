package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GroupLookTest {

    @Test
    public void lettersOfAName() {
        assertEquals("KH", GroupLook.initials("Khan Household"));
        assertEquals("KL", GroupLook.initials("Karachi & Lahore Family"));
        assertEquals("FA", GroupLook.initials("family"));
        assertEquals("JM", GroupLook.initials("  Jama-Masjid, Lucknow"));
        assertEquals("ح", GroupLook.initials("حلقہ درود"));
        assertEquals("", GroupLook.initials(" & "));
        assertEquals("", GroupLook.initials(null));
        assertTrue(GroupLook.initials("परिवार").startsWith("प"));
    }

    @Test
    public void colourComesFromTheCodeElseFromTheId() {
        for (int c = 0; c < GroupLook.COLOURS; c++) assertEquals(c, GroupLook.colour(GroupLook.code(c), "id"));
        assertEquals(3, GroupLook.colour("grp1:s0.c1.h3", "id"));
        int old = GroupLook.colour("grp1:s0.c1.p2", "2f0c");                 // an emblem from before
        assertEquals(old, GroupLook.colour(null, "2f0c"));
        assertTrue(old >= 0 && old < GroupLook.COLOURS);
    }
}
