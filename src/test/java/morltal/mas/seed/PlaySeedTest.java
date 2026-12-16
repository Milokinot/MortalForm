package morltal.mas.seed;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlaySeedTest {

    @Test
    void parsesOnesAndZerosLeftToRight() {
        PlaySeed seed = PlaySeed.parse("1010");
        assertEquals(4, seed.length());
        assertTrue(seed.allowed(0));
        assertFalse(seed.allowed(1));
        assertTrue(seed.allowed(2));
        assertFalse(seed.allowed(3));
        assertEquals(2, seed.allowedCount());
        assertEquals("1010", seed.toString());
    }

    @Test
    void whitespaceInsideTheStringIsIgnored() {
        assertEquals(PlaySeed.parse("101010"), PlaySeed.parse("10 10\n10"));
        assertEquals("101010", PlaySeed.parse(" 1 0 1 0 1 0 ").toString());
    }

    @Test
    void anyOtherCharacterRejectsTheWholeSeed() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PlaySeed.parse("10x1"));
        assertTrue(error.getMessage().contains("'x'"));
        assertTrue(error.getMessage().contains("position 3"));
        assertThrows(IllegalArgumentException.class, () -> PlaySeed.parse("10-10"));
        assertThrows(IllegalArgumentException.class, () -> PlaySeed.parse("10,10"));
        assertThrows(IllegalArgumentException.class, () -> PlaySeed.parse(null));
    }

    @Test
    void emptySeedHasNoBits() {
        PlaySeed seed = PlaySeed.parse("");
        assertEquals(0, seed.length());
        assertEquals(0, seed.allowedCount());
        assertEquals("", seed.toString());
        assertEquals(0, PlaySeed.empty().length());
    }

    @Test
    void allAllowedSetsEveryBitAndRejectsNegativeLength() {
        PlaySeed seed = PlaySeed.allAllowed(3);
        assertEquals("111", seed.toString());
        assertTrue(seed.allowed(0) && seed.allowed(1) && seed.allowed(2));
        assertEquals(3, seed.allowedCount());
        assertThrows(IllegalArgumentException.class, () -> PlaySeed.allAllowed(-1));
    }

    @Test
    void bitIndexIsBoundsChecked() {
        PlaySeed seed = PlaySeed.parse("10");
        assertThrows(IndexOutOfBoundsException.class, () -> seed.allowed(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> seed.allowed(2));
    }

    @Test
    void equalityComparesBitsNotWhitespace() {
        assertEquals(PlaySeed.parse("101"), PlaySeed.parse("1 0 1"));
        assertEquals(PlaySeed.parse("101").hashCode(), PlaySeed.parse("1 0 1").hashCode());
        assertNotEquals(PlaySeed.parse("101"), PlaySeed.parse("100"));
        assertEquals(PlaySeed.parse("10"), PlaySeed.of(true, false));
    }
}
