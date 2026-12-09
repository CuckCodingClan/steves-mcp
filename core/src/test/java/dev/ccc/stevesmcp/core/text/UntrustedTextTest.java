package dev.ccc.stevesmcp.core.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class UntrustedTextTest {

    @Test
    void controlCharactersBecomeSpaces() {
        String cleaned = UntrustedText.clean("a\nb\r\tc\u0000d\u001be", 100);
        assertEquals("a b  c d e", cleaned);
        assertFalse(cleaned.chars().anyMatch(Character::isISOControl));
    }

    @Test
    void longTextIsCut() {
        assertEquals("abcde...", UntrustedText.clean("abcdefghij", 5));
        assertEquals("abcde", UntrustedText.clean("abcde", 5));
    }

    @Test
    void nullIsEmptyAndEdgesAreStripped() {
        assertEquals("", UntrustedText.clean(null, 10));
        assertEquals("hi", UntrustedText.clean("  hi \n", 10));
    }

    @Test
    void loneSurrogatesAreNotReturned() {
        assertEquals("a b c", UntrustedText.clean("a\uD83Db\uDE00c", 10));
    }

    @Test
    void doesNotSplitSurrogatePairs() {
        String cut = UntrustedText.clean("\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00", 2);
        assertEquals("\uD83D\uDE00\uD83D\uDE00...", cut);
    }
}
