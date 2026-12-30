package mars.util;

import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

import static mars.util.MachineCodeAssertions.assertMachineCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MachineCodeAssertionsTest {

    @Test
    void sameMachineCode() {
        assertMachineCode("100011 01010 01001 0000000001100100", 0x8d490064);
    }

    @Test
    void differenceIsShownInFields() {
        AssertionFailedError error = assertThrows(AssertionFailedError.class,
                () -> assertMachineCode("100011 01010 01001 0000000001100100", 0x8d400065));
        assertEquals("expected: <100011 01010 01001 0000000001100100> but was: <100011 01010 00000 0000000001100101>", error.getMessage());
    }

    @Test
    void messageIsShownBeforeTheDifference() {
        AssertionFailedError error = assertThrows(AssertionFailedError.class,
                () -> assertMachineCode("000010 00000000000000000000000001", 0x08000000, "j far"));
        assertEquals("j far ==> expected: <000010 00000000000000000000000001> but was: <000010 00000000000000000000000000>", error.getMessage());
    }

    @Test
    void oneBitTooFewIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> assertMachineCode("00010 00000000000000000000000001", 0x08000001));
        assertEquals("not 32 but 31 bits: 00010 00000000000000000000000001", error.getMessage());
    }

    @Test
    void oneBitTooManyIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> assertMachineCode("0000010 00000000000000000000000001", 0x08000001));
        assertEquals("not 32 but 33 bits: 0000010 00000000000000000000000001", error.getMessage());
    }
}