package mars;

import mars.util.Bits;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Fpr.$f0;
import static mars.util.Cpu.Fpr.$f1;
import static mars.util.Cpu.Fpr.$f2;
import static mars.util.Cpu.Fpr.$f3;
import static mars.util.Cpu.Fpr.$f4;
import static mars.util.Cpu.Fpr.$f5;
import static mars.util.Cpu.Fpr.$f6;
import static mars.util.Cpu.Fpr.$f7;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.InstructionSimulator.simulate;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Floating point arithmetic and moves without a condition.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction: destination first, then the sources.
 * The destination of most instructions is 0xDEAD_BEEF before: this value in a failure means that the instruction did not write its result.
 * Expected values: MIPS32 specification, checked with qemu-mips, not MARS.
 */
class BasicFloatingPointArithmeticExecutionTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
    }

    // the bits are not changed: as a float this value is a signaling NaN
    @Test
    void mfc1() throws Exception {
        cpu.setRegister($f1, 0x7f800001);
        simulate("mfc1", $t1.number, $f1.number);
        assertEquals(0x7f800001, cpu.getRegister($t1));
    }

    // the bits are not changed: as a float this value is a signaling NaN
    @Test
    void mtc1() throws Exception {
        cpu.setRegister($t1, 0x7f800001);
        simulate("mtc1", $t1.number, $f1.number);
        assertEquals(0x7f800001, cpu.getRegister($f1));
    }

    // result | value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x3fe00000 | 0x3fc00000 | 0x3e800000", // 1.5 + 0.25: exact
            "0x4b800000 | 0x4b800000 | 0x3f800000", // 16777216 + 1: halfway: rounded to the even neighbour
            "0x7f800000 | 0x7f7fffff | 0x7f7fffff"  // largest + largest: largest value twice: infinity
    })
    void add_s(@Bits int result, @Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, value1);
        cpu.setRegister($f3, value2);
        simulate("add.s", $f0.number, $f1.number, $f3.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // an invalid operation creates the quiet NaN 0x7fbfffff
    // Infinity + -Infinity
    @Disabled("MARS creates the NaN of Java, 0x7fc00000, which is a signaling NaN on MIPS")
    @Test
    void add_sNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 0x7f800000);
        cpu.setRegister($f3, 0xff800000);
        simulate("add.s", $f0.number, $f1.number, $f3.number);
        assertEquals(0x7fbfffff, cpu.getRegister($f0));
    }

    // result | value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x3fa00000 | 0x3fc00000 | 0x3e800000", // 1.5 - 0.25: exact, the order matters
            "0xcb800000 | 0xcb800000 | 0x3f800000", // -16777216 - 1: halfway: rounded to the even neighbour
            "0xff800000 | 0xff7fffff | 0x7f7fffff"  // smallest - largest: smallest value twice: -infinity
    })
    void sub_s(@Bits int result, @Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, value1);
        cpu.setRegister($f3, value2);
        simulate("sub.s", $f0.number, $f1.number, $f3.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // an invalid operation creates the quiet NaN 0x7fbfffff
    // Infinity - Infinity
    @Disabled("MARS creates the NaN of Java, 0x7fc00000, which is a signaling NaN on MIPS")
    @Test
    void sub_sNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 0x7f800000);
        cpu.setRegister($f3, 0x7f800000);
        simulate("sub.s", $f0.number, $f1.number, $f3.number);
        assertEquals(0x7fbfffff, cpu.getRegister($f0));
    }

    // result | value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "0xc0700000 | 0x3fc00000 | 0xc0200000", // 1.5 * -2.5: exact, with a sign
            "0x3e99999a | 0x3dcccccd | 0x40400000", // 0.1 * 3: rounded
            "0x7f800000 | 0x7f7fffff | 0x40000000"  // largest * 2: infinity
    })
    void mul_s(@Bits int result, @Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, value1);
        cpu.setRegister($f3, value2);
        simulate("mul.s", $f0.number, $f1.number, $f3.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // an invalid operation creates the quiet NaN 0x7fbfffff
    // Infinity * 0
    @Disabled("MARS creates the NaN of Java, 0x7fc00000, which is a signaling NaN on MIPS")
    @Test
    void mul_sNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 0x7f800000);
        cpu.setRegister($f3, 0x00000000);
        simulate("mul.s", $f0.number, $f1.number, $f3.number);
        assertEquals(0x7fbfffff, cpu.getRegister($f0));
    }

    // result | value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x3e800000 | 0x3f800000 | 0x40800000", // 1 / 4: exact, the order matters
            "0x3eaaaaab | 0x3f800000 | 0x40400000", // 1 / 3: rounded
            "0xff800000 | 0x3f800000 | 0x80000000"  // 1 / -0: division by zero keeps the sign
    })
    void div_s(@Bits int result, @Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, value1);
        cpu.setRegister($f3, value2);
        simulate("div.s", $f0.number, $f1.number, $f3.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // an invalid operation creates the quiet NaN 0x7fbfffff
    // 0 / 0
    @Disabled("MARS creates the NaN of Java, 0x7fc00000, which is a signaling NaN on MIPS")
    @Test
    void div_sNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 0x00000000);
        cpu.setRegister($f3, 0x00000000);
        simulate("div.s", $f0.number, $f1.number, $f3.number);
        assertEquals(0x7fbfffff, cpu.getRegister($f0));
    }

    // a double is in two registers, the upper word is in the one with the odd number
    // resultHigh | resultLow | value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value1={2},{3}  value2={4},{5}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ffc0000 | 0x00000000 | 0x3ff80000 | 0x00000000 | 0x3fd00000 | 0x00000000", // 1.5 + 0.25: exact
            "0x43400000 | 0x00000000 | 0x43400000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 9007199254740992 + 1: halfway: rounded to the even neighbour
            "0x3fd33333 | 0x33333334 | 0x3fb99999 | 0x9999999a | 0x3fc99999 | 0x9999999a", // 0.1 + 0.2: the low words count
            "0x7ff00000 | 0x00000000 | 0x7fefffff | 0xffffffff | 0x7fefffff | 0xffffffff"  // largest + largest: largest value twice: infinity
    })
    void add_d(@Bits int resultHigh, @Bits int resultLow, @Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, value1High);
        cpu.setRegister($f4, value1Low);
        cpu.setRegister($f7, value2High);
        cpu.setRegister($f6, value2Low);
        simulate("add.d", $f2.number, $f4.number, $f6.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // an invalid operation creates the quiet NaN 0x7ff7ffffffffffff
    // Infinity + -Infinity
    @Disabled("MARS creates the NaN of Java, 0x7ff8000000000000, which is a signaling NaN on MIPS")
    @Test
    void add_dNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 0x7ff00000);
        cpu.setRegister($f4, 0x00000000);
        cpu.setRegister($f7, 0xfff00000);
        cpu.setRegister($f6, 0x00000000);
        simulate("add.d", $f2.number, $f4.number, $f6.number);
        assertEquals(0x7ff7ffff, cpu.getRegister($f3));
        assertEquals(0xffffffff, cpu.getRegister($f2));
    }

    // a double is in two registers, the upper word is in the one with the odd number
    // resultHigh | resultLow | value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value1={2},{3}  value2={4},{5}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff40000 | 0x00000000 | 0x3ff80000 | 0x00000000 | 0x3fd00000 | 0x00000000", // 1.5 - 0.25: exact, the order matters
            "0xc3400000 | 0x00000000 | 0xc3400000 | 0x00000000 | 0x3ff00000 | 0x00000000", // -9007199254740992 - 1: halfway: rounded to the even neighbour
            "0x3fc99999 | 0x99999999 | 0x3fd33333 | 0x33333333 | 0x3fb99999 | 0x9999999a", // 0.3 - 0.1: the low words count
            "0xfff00000 | 0x00000000 | 0xffefffff | 0xffffffff | 0x7fefffff | 0xffffffff"  // smallest - largest: smallest value twice: -infinity
    })
    void sub_d(@Bits int resultHigh, @Bits int resultLow, @Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, value1High);
        cpu.setRegister($f4, value1Low);
        cpu.setRegister($f7, value2High);
        cpu.setRegister($f6, value2Low);
        simulate("sub.d", $f2.number, $f4.number, $f6.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // an invalid operation creates the quiet NaN 0x7ff7ffffffffffff
    // Infinity - Infinity
    @Disabled("MARS creates the NaN of Java, 0x7ff8000000000000, which is a signaling NaN on MIPS")
    @Test
    void sub_dNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 0x7ff00000);
        cpu.setRegister($f4, 0x00000000);
        cpu.setRegister($f7, 0x7ff00000);
        cpu.setRegister($f6, 0x00000000);
        simulate("sub.d", $f2.number, $f4.number, $f6.number);
        assertEquals(0x7ff7ffff, cpu.getRegister($f3));
        assertEquals(0xffffffff, cpu.getRegister($f2));
    }

    // a double is in two registers, the upper word is in the one with the odd number
    // resultHigh | resultLow | value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value1={2},{3}  value2={4},{5}]")
    @CsvSource(delimiter = '|', value = {
            "0xc00e0000 | 0x00000000 | 0x3ff80000 | 0x00000000 | 0xc0040000 | 0x00000000", // 1.5 * -2.5: exact, with a sign
            "0x3fd33333 | 0x33333334 | 0x3fb99999 | 0x9999999a | 0x40080000 | 0x00000000", // 0.1 * 3: rounded
            "0x3f947ae1 | 0x47ae147c | 0x3fb99999 | 0x9999999a | 0x3fc99999 | 0x9999999a", // 0.1 * 0.2: the low words count
            "0x7ff00000 | 0x00000000 | 0x7fefffff | 0xffffffff | 0x40000000 | 0x00000000"  // largest * 2: infinity
    })
    void mul_d(@Bits int resultHigh, @Bits int resultLow, @Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, value1High);
        cpu.setRegister($f4, value1Low);
        cpu.setRegister($f7, value2High);
        cpu.setRegister($f6, value2Low);
        simulate("mul.d", $f2.number, $f4.number, $f6.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // an invalid operation creates the quiet NaN 0x7ff7ffffffffffff
    // Infinity * 0
    @Disabled("MARS creates the NaN of Java, 0x7ff8000000000000, which is a signaling NaN on MIPS")
    @Test
    void mul_dNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 0x7ff00000);
        cpu.setRegister($f4, 0x00000000);
        cpu.setRegister($f7, 0x00000000);
        cpu.setRegister($f6, 0x00000000);
        simulate("mul.d", $f2.number, $f4.number, $f6.number);
        assertEquals(0x7ff7ffff, cpu.getRegister($f3));
        assertEquals(0xffffffff, cpu.getRegister($f2));
    }

    // a double is in two registers, the upper word is in the one with the odd number
    // resultHigh | resultLow | value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value1={2},{3}  value2={4},{5}]")
    @CsvSource(delimiter = '|', value = {
            "0x3fd00000 | 0x00000000 | 0x3ff00000 | 0x00000000 | 0x40100000 | 0x00000000", // 1 / 4: exact, the order matters
            "0x3fd55555 | 0x55555555 | 0x3ff00000 | 0x00000000 | 0x40080000 | 0x00000000", // 1 / 3: rounded
            "0x3fd55555 | 0x55555556 | 0x3fb99999 | 0x9999999a | 0x3fd33333 | 0x33333333", // 0.1 / 0.3: the low words count
            "0xfff00000 | 0x00000000 | 0x3ff00000 | 0x00000000 | 0x80000000 | 0x00000000"  // 1 / -0: division by zero keeps the sign
    })
    void div_d(@Bits int resultHigh, @Bits int resultLow, @Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, value1High);
        cpu.setRegister($f4, value1Low);
        cpu.setRegister($f7, value2High);
        cpu.setRegister($f6, value2Low);
        simulate("div.d", $f2.number, $f4.number, $f6.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // an invalid operation creates the quiet NaN 0x7ff7ffffffffffff
    // 0 / 0
    @Disabled("MARS creates the NaN of Java, 0x7ff8000000000000, which is a signaling NaN on MIPS")
    @Test
    void div_dNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 0x00000000);
        cpu.setRegister($f4, 0x00000000);
        cpu.setRegister($f7, 0x00000000);
        cpu.setRegister($f6, 0x00000000);
        simulate("div.d", $f2.number, $f4.number, $f6.number);
        assertEquals(0x7ff7ffff, cpu.getRegister($f3));
        assertEquals(0xffffffff, cpu.getRegister($f2));
    }

    // result | value, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3fc00000 | 0x3fc00000", // 1.5 stays
            "0x3fc00000 | 0xbfc00000", // -1.5 loses its sign
            "0x00000000 | 0x80000000"  // -0 too
    })
    void abs_s(@Bits int result, @Bits int value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, value);
        simulate("abs.s", $f0.number, $f1.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // result | value, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0xbfc00000 | 0x3fc00000", // 1.5 changes its sign
            "0x3fc00000 | 0xbfc00000", // -1.5 too
            "0x80000000 | 0x00000000"  // 0 too
    })
    void neg_s(@Bits int result, @Bits int value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, value);
        simulate("neg.s", $f0.number, $f1.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // result | value, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3fc00000 | 0x40100000", // 2.25: exact
            "0x3fb504f3 | 0x40000000", // 2: rounded
            "0x80000000 | 0x80000000"  // -0: the only negative value with a root
    })
    void sqrt_s(@Bits int result, @Bits int value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, value);
        simulate("sqrt.s", $f0.number, $f1.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // an invalid operation creates the quiet NaN 0x7fbfffff
    @Disabled("MARS creates the NaN of Java, 0x7fc00000, which is a signaling NaN on MIPS")
    @Test
    void sqrt_sNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f1, 0xbf800000); // -1
        simulate("sqrt.s", $f0.number, $f1.number);
        assertEquals(0x7fbfffff, cpu.getRegister($f0));
    }

    // a signaling NaN: no bit is changed
    @Test
    void mov_s() throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 0x7f800001);
        simulate("mov.s", $f0.number, $f1.number);
        assertEquals(0x7f800001, cpu.getRegister($f0));
    }

    // resultHigh | resultLow | valueHigh | valueLow, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff80000 | 0x00000000 | 0x3ff80000 | 0x00000000", // 1.5 stays
            "0x3ff80000 | 0x00000000 | 0xbff80000 | 0x00000000", // -1.5 loses its sign
            "0x00000000 | 0x00000000 | 0x80000000 | 0x00000000"  // -0 too
    })
    void abs_d(@Bits int resultHigh, @Bits int resultLow, @Bits int valueHigh, @Bits int valueLow) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, valueHigh);
        cpu.setRegister($f4, valueLow);
        simulate("abs.d", $f2.number, $f4.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | valueHigh | valueLow, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0xbff80000 | 0x00000000 | 0x3ff80000 | 0x00000000", // 1.5 changes its sign
            "0x3ff80000 | 0x00000000 | 0xbff80000 | 0x00000000", // -1.5 too
            "0x80000000 | 0x00000000 | 0x00000000 | 0x00000000"  // 0 too
    })
    void neg_d(@Bits int resultHigh, @Bits int resultLow, @Bits int valueHigh, @Bits int valueLow) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, valueHigh);
        cpu.setRegister($f4, valueLow);
        simulate("neg.d", $f2.number, $f4.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | valueHigh | valueLow, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff80000 | 0x00000000 | 0x40020000 | 0x00000000", // 2.25: exact
            "0x3ff6a09e | 0x667f3bcd | 0x40000000 | 0x00000000", // 2: rounded
            "0x3fd43d13 | 0x6248490f | 0x3fb99999 | 0x9999999a", // 0.1: the low word counts
            "0x80000000 | 0x00000000 | 0x80000000 | 0x00000000"  // -0: the only negative value with a root
    })
    void sqrt_d(@Bits int resultHigh, @Bits int resultLow, @Bits int valueHigh, @Bits int valueLow) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, valueHigh);
        cpu.setRegister($f4, valueLow);
        simulate("sqrt.d", $f2.number, $f4.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // an invalid operation creates the quiet NaN 0x7ff7ffffffffffff
    @Disabled("MARS creates the NaN of Java, 0x7ff8000000000000, which is a signaling NaN on MIPS")
    @Test
    void sqrt_dNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f5, 0xbff00000); // -1
        cpu.setRegister($f4, 0);
        simulate("sqrt.d", $f2.number, $f4.number);
        assertEquals(0x7ff7ffff, cpu.getRegister($f3));
        assertEquals(0xffffffff, cpu.getRegister($f2));
    }

    // a signaling NaN: no bit is changed
    @Test
    void mov_d() throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 0x7ff80000);
        cpu.setRegister($f4, 0x00000001);
        simulate("mov.d", $f2.number, $f4.number);
        assertEquals(0x7ff80000, cpu.getRegister($f3));
        assertEquals(0x00000001, cpu.getRegister($f2));
    }
}