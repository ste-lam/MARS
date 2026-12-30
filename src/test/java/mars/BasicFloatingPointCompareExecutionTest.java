package mars;

import mars.util.Bits;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Fcr.FCCR;
import static mars.util.Cpu.Fpr.$f0;
import static mars.util.Cpu.Fpr.$f1;
import static mars.util.Cpu.Fpr.$f2;
import static mars.util.Cpu.Fpr.$f3;
import static mars.util.Cpu.Fpr.$f4;
import static mars.util.Cpu.Fpr.$f5;
import static mars.util.InstructionSimulator.simulate;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Floating point comparisons: they set or clear a condition code in the FCCR.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction.
 * All registers are 0xDEAD_BEEF before: this value in a failure means that the instruction did not write its result,
 * or that the test forgot an operand.
 * Expected values: MIPS32 specification, checked with qemu-mips, not MARS.
 */
class BasicFloatingPointCompareExecutionTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        cpu.fillRegisters(0xDEAD_BEEF);
    }

    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3f800000 | 0x3f800000", // 1 and 1: equal
            "0x00000000 | 0x80000000"  // 0 and -0 are equal
    })
    void c_eq_sTrue(@Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, value1);
        cpu.setRegister($f1, value2);
        simulate("c.eq.s", $f0.number, $f1.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // FCC0 is set before, so it has to be cleared
    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3f800000 | 0x40000000", // 1 and 2: smaller
            "0x40000000 | 0x3f800000", // 2 and 1: greater
            "0x7fbfffff | 0x3f800000", // NaN is not comparable
            "0x3f800000 | 0x7fbfffff"  // on both sides
    })
    void c_eq_sFalse(@Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, value1);
        cpu.setRegister($f1, value2);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.eq.s", $f0.number, $f1.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // 1 and 1: equal
    @Test
    void c_eq_sSetsOnlyTheNamedConditionCode() throws Exception {
        cpu.setRegister($f0, 0x3f800000);
        cpu.setRegister($f1, 0x3f800000);
        simulate("c.eq.s", 1, $f0.number, $f1.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // FCC1 is set before, so it has to be cleared
    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3f800000 | 0x40000000", // 1 and 2: smaller
            "0x40000000 | 0x3f800000", // 2 and 1: greater
            "0x7fbfffff | 0x3f800000", // NaN is not comparable
            "0x3f800000 | 0x7fbfffff"  // on both sides
    })
    void c_eq_sNamedConditionCodeFalse(@Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, value1);
        cpu.setRegister($f1, value2);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.eq.s", 1, $f0.number, $f1.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }

    // 1 and 2: smaller
    @Test
    void c_lt_sTrue() throws Exception {
        cpu.setRegister($f0, 0x3f800000);
        cpu.setRegister($f1, 0x40000000);
        simulate("c.lt.s", $f0.number, $f1.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // FCC0 is set before, so it has to be cleared
    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3f800000 | 0x3f800000", // 1 and 1: equal
            "0x40000000 | 0x3f800000", // 2 and 1: greater
            "0x00000000 | 0x80000000", // 0 and -0 are equal
            "0x7fbfffff | 0x3f800000", // NaN is not comparable
            "0x3f800000 | 0x7fbfffff"  // on both sides
    })
    void c_lt_sFalse(@Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, value1);
        cpu.setRegister($f1, value2);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.lt.s", $f0.number, $f1.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // 1 and 1: equal
    @Test
    void c_lt_sClearsOnlyTheNamedConditionCode() throws Exception {
        cpu.setRegister($f0, 0x3f800000);
        cpu.setRegister($f1, 0x3f800000);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.lt.s", 1, $f0.number, $f1.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }

    // 1 and 2: smaller
    @Test
    void c_lt_sNamedConditionCodeTrue() throws Exception {
        cpu.setRegister($f0, 0x3f800000);
        cpu.setRegister($f1, 0x40000000);
        simulate("c.lt.s", 1, $f0.number, $f1.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // FCC1 is set before, so it has to be cleared
    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x40000000 | 0x3f800000", // 2 and 1: greater
            "0x7fbfffff | 0x3f800000", // NaN is not comparable
            "0x3f800000 | 0x7fbfffff"  // on both sides
    })
    void c_lt_sNamedConditionCodeFalse(@Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, value1);
        cpu.setRegister($f1, value2);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.lt.s", 1, $f0.number, $f1.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }

    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3f800000 | 0x40000000", // 1 and 2: smaller
            "0x3f800000 | 0x3f800000", // 1 and 1: equal
            "0x00000000 | 0x80000000"  // 0 and -0 are equal
    })
    void c_le_sTrue(@Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, value1);
        cpu.setRegister($f1, value2);
        simulate("c.le.s", $f0.number, $f1.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // FCC0 is set before, so it has to be cleared
    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x40000000 | 0x3f800000", // 2 and 1: greater
            "0x7fbfffff | 0x3f800000", // NaN is not comparable
            "0x3f800000 | 0x7fbfffff"  // on both sides
    })
    void c_le_sFalse(@Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, value1);
        cpu.setRegister($f1, value2);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.le.s", $f0.number, $f1.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // 1 and 1: equal
    @Test
    void c_le_sSetsOnlyTheNamedConditionCode() throws Exception {
        cpu.setRegister($f0, 0x3f800000);
        cpu.setRegister($f1, 0x3f800000);
        simulate("c.le.s", 1, $f0.number, $f1.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // 1 and 2: smaller
    @Test
    void c_le_sNamedConditionCodeTrue() throws Exception {
        cpu.setRegister($f0, 0x3f800000);
        cpu.setRegister($f1, 0x40000000);
        simulate("c.le.s", 1, $f0.number, $f1.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // FCC1 is set before, so it has to be cleared
    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x40000000 | 0x3f800000", // 2 and 1: greater
            "0x7fbfffff | 0x3f800000", // NaN is not comparable
            "0x3f800000 | 0x7fbfffff"  // on both sides
    })
    void c_le_sNamedConditionCodeFalse(@Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister($f0, value1);
        cpu.setRegister($f1, value2);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.le.s", 1, $f0.number, $f1.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }

    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff00000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 1 and 1: equal
            "0x3ff00000 | 0x00000001 | 0x3ff00000 | 0x00000001", // next double above 1, on both sides
            "0x00000000 | 0x00000000 | 0x80000000 | 0x00000000"  // 0 and -0 are equal
    })
    void c_eq_dTrue(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        simulate("c.eq.d", $f2.number, $f4.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // FCC0 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff00000 | 0x00000000 | 0x40000000 | 0x00000000", // 1 and 2: smaller
            "0x40000000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 2 and 1: greater
            "0x3ff00000 | 0x00000001 | 0x3ff00000 | 0x00000002", // smaller, only in the low word
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_eq_dFalse(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.eq.d", $f2.number, $f4.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // 1 and 1: equal
    @Test
    void c_eq_dSetsOnlyTheNamedConditionCode() throws Exception {
        cpu.setDouble($f2, 0x3ff00000_00000000L);
        cpu.setDouble($f4, 0x3ff00000_00000000L);
        simulate("c.eq.d", 1, $f2.number, $f4.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // next double above 1, on both sides
    @Test
    void c_eq_dNamedConditionCodeTrue() throws Exception {
        cpu.setRegister($f3, 0x3ff00000);
        cpu.setRegister($f2, 0x00000001);
        cpu.setRegister($f5, 0x3ff00000);
        cpu.setRegister($f4, 0x00000001);
        simulate("c.eq.d", 1, $f2.number, $f4.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // FCC1 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff00000 | 0x00000000 | 0x40000000 | 0x00000000", // 1 and 2: smaller, only in the high word
            "0x3ff00000 | 0x00000001 | 0x3ff00000 | 0x00000002", // smaller, only in the low word
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_eq_dNamedConditionCodeFalse(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.eq.d", 1, $f2.number, $f4.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }

    // 1 and 2: smaller
    @Test
    void c_lt_dTrue() throws Exception {
        cpu.setRegister($f3, 0x3ff00000);
        cpu.setRegister($f2, 0x00000000);
        cpu.setRegister($f5, 0x40000000);
        cpu.setRegister($f4, 0x00000000);
        simulate("c.lt.d", $f2.number, $f4.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // smaller, only in the low word
    @Test
    void c_lt_dTrueByTheLowWord() throws Exception {
        cpu.setRegister($f3, 0x3ff00000);
        cpu.setRegister($f2, 0x00000001);
        cpu.setRegister($f5, 0x3ff00000);
        cpu.setRegister($f4, 0x00000002);
        simulate("c.lt.d", $f2.number, $f4.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // FCC0 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff00000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 1 and 1: equal
            "0x40000000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 2 and 1: greater
            "0x00000000 | 0x00000000 | 0x80000000 | 0x00000000", // 0 and -0 are equal
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_lt_dFalse(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.lt.d", $f2.number, $f4.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // 1 and 1: equal
    @Test
    void c_lt_dClearsOnlyTheNamedConditionCode() throws Exception {
        cpu.setDouble($f2, 0x3ff00000_00000000L);
        cpu.setDouble($f4, 0x3ff00000_00000000L);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.lt.d", 1, $f2.number, $f4.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }

    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff00000 | 0x00000000 | 0x40000000 | 0x00000000", // 1 and 2: smaller, only in the high word
            "0x3ff00000 | 0x00000001 | 0x3ff00000 | 0x00000002"  // smaller, only in the low word
    })
    void c_lt_dNamedConditionCodeTrue(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        simulate("c.lt.d", 1, $f2.number, $f4.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // FCC1 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x40000000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 2 and 1: greater, only in the high word
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_lt_dNamedConditionCodeFalse(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.lt.d", 1, $f2.number, $f4.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }

    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff00000 | 0x00000000 | 0x40000000 | 0x00000000", // 1 and 2: smaller
            "0x3ff00000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 1 and 1: equal
            "0x3ff00000 | 0x00000001 | 0x3ff00000 | 0x00000002", // smaller, only in the low word
            "0x00000000 | 0x00000000 | 0x80000000 | 0x00000000"  // 0 and -0 are equal
    })
    void c_le_dTrue(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        simulate("c.le.d", $f2.number, $f4.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // FCC0 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x40000000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 2 and 1: greater
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_le_dFalse(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.le.d", $f2.number, $f4.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // 1 and 1: equal
    @Test
    void c_le_dSetsOnlyTheNamedConditionCode() throws Exception {
        cpu.setDouble($f2, 0x3ff00000_00000000L);
        cpu.setDouble($f4, 0x3ff00000_00000000L);
        simulate("c.le.d", 1, $f2.number, $f4.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // smaller, only in the low word
    @Test
    void c_le_dNamedConditionCodeTrue() throws Exception {
        cpu.setRegister($f3, 0x3ff00000);
        cpu.setRegister($f2, 0x00000001);
        cpu.setRegister($f5, 0x3ff00000);
        cpu.setRegister($f4, 0x00000002);
        simulate("c.le.d", 1, $f2.number, $f4.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // FCC1 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x40000000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 2 and 1: greater, only in the high word
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_le_dNamedConditionCodeFalse(@Bits int value1High, @Bits int value1Low, @Bits int value2High, @Bits int value2Low) throws Exception {
        cpu.setRegister($f3, value1High);
        cpu.setRegister($f2, value1Low);
        cpu.setRegister($f5, value2High);
        cpu.setRegister($f4, value2Low);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.le.d", 1, $f2.number, $f4.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }
}