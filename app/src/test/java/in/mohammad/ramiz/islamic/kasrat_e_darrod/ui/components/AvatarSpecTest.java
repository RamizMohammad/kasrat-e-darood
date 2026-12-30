package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.AvatarSpec.Part;

public class AvatarSpecTest {

    @Test
    public void savesAndReadsBack() {
        AvatarSpec s = new AvatarSpec().with(Part.HEAD, AvatarSpec.GHUTRA).with(Part.HEAD_COLOR, 5).with(Part.FACE, 1);
        assertEquals(s, AvatarSpec.parse(s.encode()));
        // The server's rule (app/schemas/user.py).
        assertTrue(s.encode().matches("^av1:[a-z][0-9]{1,2}(\\.[a-z][0-9]{1,2}){0,23}$"));
        assertEquals(new AvatarSpec(), AvatarSpec.parse("aura_03"));
        assertEquals(0, AvatarSpec.parse("av1:w99.kx").get(Part.HEAD));
    }

    @Test
    public void olderPicturesGetAHeadCovering() {
        AvatarSpec him = AvatarSpec.parse("av1:k3.h8.c9.e4.b3.m5.f4.g3.x1.o3.d5");      // spiky, beanie, tongue out
        assertFalse(him.sister());
        assertEquals(2, him.get(Part.HEAD));
        assertEquals(2, him.get(Part.BEARD));
        assertEquals(3, him.get(Part.SKIN));
        assertEquals(1, him.get(Part.MOUTH));
        AvatarSpec her = AvatarSpec.parse("av1:k2.h6.c1.e5.b0.m0.f0.g0.x0.o9.d5");      // long hair
        assertEquals(AvatarSpec.HIJAB, her.get(Part.HEAD));
        assertEquals(4, her.get(Part.EYES));
    }

    @Test
    public void onlyWhatCanBeSeenIsOffered() {
        AvatarSpec niqab = new AvatarSpec().with(Part.HEAD, AvatarSpec.NIQAB);
        assertFalse(niqab.has(Part.BEARD));
        assertFalse(niqab.has(Part.MOUTH));
        assertTrue(niqab.has(Part.EYES));
        assertFalse(new AvatarSpec().with(Part.FACE, 1).has(Part.EYES));
    }

    @Test
    public void surpriseMeKeepsWhoItIs() {
        Random r = new Random(1);
        AvatarSpec her = new AvatarSpec().with(Part.HEAD, AvatarSpec.KHIMAR).with(Part.FACE, 1);
        for (int i = 0; i < 200; i++) {
            assertTrue(her.shuffled(r).sister());
            assertTrue(her.shuffled(r).faceless());
            assertFalse(new AvatarSpec().shuffled(r).sister());
        }
    }
}
