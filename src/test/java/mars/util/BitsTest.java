package mars.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BitsTest {

    private final Bits.Converter converter = new Bits.Converter();

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0x00000000 | 0",
            "0x7fffffff | 2147483647",  // largest value without the sign bit
            "0x80000000 | -2147483648", // only the sign bit
            "0xffffffff | -1"           // all bits set
    })
    void hexadecimalNumber(@Bits int bits, int expected) {
        assertEquals(expected, bits);
    }

    @Test
    void moreThan32BitsAreRejected() {
        assertThrows(NumberFormatException.class, () -> converter.convert("0x100000000"));
    }

    // 1000 could be decimal or hexadecimal
    @Test
    void numberWithoutPrefixIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> converter.convert("1000"));
    }
}