package mars.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MachineCodeTest {

    // the first and the last bit are 1
    @ParameterizedTest
    @ValueSource(strings = "100011 01010 01001 0000000001100101")
    void junitCreatesItFromText(MachineCode machineCode) {
        assertEquals(0x8d490065, machineCode.bits());
    }

    @Test
    void otherBitsAreGroupedInTheSameWay() {
        MachineCode machineCode = new MachineCode("100011 01010 01001 0000000001100100");
        assertEquals("100011 01010 00000 0000000001100101", machineCode.groupLikeThis(0x8d400065));
    }

    @Test
    void textIsShown() {
        assertEquals("000010 00000000000000000000000001", new MachineCode("000010 00000000000000000000000001").toString());
    }

    @Test
    void oneBitTooFewIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> new MachineCode("00010 00000000000000000000000001"));
        assertEquals("not 32 but 31 bits: 00010 00000000000000000000000001", error.getMessage());
    }

    @Test
    void oneBitTooManyIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> new MachineCode("0000010 00000000000000000000000001"));
        assertEquals("not 32 but 33 bits: 0000010 00000000000000000000000001", error.getMessage());
    }
}