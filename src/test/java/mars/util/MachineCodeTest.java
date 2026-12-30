package mars.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static mars.util.InstructionFormat.I;
import static mars.util.InstructionFormat.J;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MachineCodeTest {

    private static void assertRejected(String message, InstructionFormat format, String fields) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> new MachineCode(format, fields));
        assertEquals(message, error.getMessage());
    }

    // the first and the last bit are 1
    @ParameterizedTest
    @ValueSource(strings = "100011 01010 01001 0000000001100101")
    void junitCreatesItFromText(@Format(I) MachineCode machineCode) {
        assertEquals(0x8d490065, machineCode.bits());
    }

    @Test
    void otherBitsAreGroupedInTheSameWay() {
        MachineCode machineCode = new MachineCode(I, "100011 01010 01001 0000000001100100");
        assertEquals("100011 01010 00000 0000000001100101", machineCode.groupLikeThis(0x8d400065));
    }

    @Test
    void textIsShown() {
        assertEquals("000010 00000000000000000000000001", new MachineCode(J, "000010 00000000000000000000000001").toString());
    }

    @Test
    void oneBitTooFewIsRejected() {
        assertRejected("not the format J with fields of [6, 26] bits: 00010 00000000000000000000000001", J, "00010 00000000000000000000000001");
    }

    @Test
    void oneBitTooManyIsRejected() {
        assertRejected("not the format J with fields of [6, 26] bits: 0000010 00000000000000000000000001", J, "0000010 00000000000000000000000001");
    }

    // 32 bits, but the boundary between opcode and rs is at the wrong place
    @Test
    void wrongBoundaryIsRejected() {
        assertRejected("not the format I with fields of [6, 5, 5, 16] bits: 00011 000000 00000 1000000000000000", I, "00011 000000 00000 1000000000000000");
    }

    // the fields of the format R
    @Test
    void anotherFormatIsRejected() {
        assertRejected("not the format I with fields of [6, 5, 5, 16] bits: 000110 00000 00000 10000 00000 000000", I, "000110 00000 00000 10000 00000 000000");
    }
}