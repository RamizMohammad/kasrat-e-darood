package in.mohammad.ramiz.islamic.kasrat_e_darrod.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TextSizeTest {

    @Test
    public void normalLeavesThePhonesOwnSize() {
        for (float phone : new float[]{0.85f, 1f, 1.3f, 2f}) assertEquals(phone, TextSize.scale(phone, 0), 0f);
    }

    @Test
    public void growsOnTopOfThePhonesSize() {
        assertEquals(1.2f, TextSize.scale(1f, 1), 0.001f);
        assertEquals(1.4f, TextSize.scale(1f, 2), 0.001f);
        assertEquals(1.56f, TextSize.scale(1.3f, 1), 0.001f);
    }

    @Test
    public void stopsAtTwiceButNeverShrinksThePhonesSize() {
        assertEquals(TextSize.MOST, TextSize.scale(1.8f, 2), 0f);
        assertEquals(2.5f, TextSize.scale(2.5f, 2), 0f);
    }

    @Test
    public void aStrangeSavedChoiceIsHarmless() {
        assertTrue(TextSize.scale(1f, 9) <= TextSize.MOST);
        assertEquals(1f, TextSize.scale(1f, -1), 0f);
    }
}
