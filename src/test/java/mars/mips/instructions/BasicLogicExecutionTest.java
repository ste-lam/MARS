package mars.mips.instructions;

import mars.util.Bits;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.InstructionSimulator.simulate;
import static mars.util.StateAssertions.assertRegister;

/**
 * Bitwise logic, shifts and counting of leading bits.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction: destination first, then the sources.
 * The general purpose and floating point registers, hi and lo are 0xDEAD_BEEF before: this value in a failure means
 * that the instruction did not write its result, or that the test forgot an operand.
 * Expected values: MIPS32 specification, checked with qemu-mips, not MARS.
 */
class BasicLogicExecutionTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        cpu.fillRegisters(0xDEAD_BEEF);
    }

    // the values contain each combination of two bits, in every byte
    @Test
    void and() throws Exception {
        cpu.setRegister($t2, 0x0f0f0f0f);
        cpu.setRegister($t3, 0x33333333);
        simulate("and", $t1.number, $t2.number, $t3.number);
        assertRegister(0x03030303, cpu, $t1);
    }

    // the values contain each combination of two bits, in every byte
    @Test
    void or() throws Exception {
        cpu.setRegister($t2, 0x0f0f0f0f);
        cpu.setRegister($t3, 0x33333333);
        simulate("or", $t1.number, $t2.number, $t3.number);
        assertRegister(0x3f3f3f3f, cpu, $t1);
    }

    // the values contain each combination of two bits, in every byte
    @Test
    void xor() throws Exception {
        cpu.setRegister($t2, 0x0f0f0f0f);
        cpu.setRegister($t3, 0x33333333);
        simulate("xor", $t1.number, $t2.number, $t3.number);
        assertRegister(0x3c3c3c3c, cpu, $t1);
    }

    // the values contain each combination of two bits, in every byte
    @Test
    void nor() throws Exception {
        cpu.setRegister($t2, 0x0f0f0f0f);
        cpu.setRegister($t3, 0x33333333);
        simulate("nor", $t1.number, $t2.number, $t3.number);
        assertRegister(0xc0c0c0c0, cpu, $t1);
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x00000303 | 0x0f0f0f0f | 0x3333", // each combination of two bits, the upper half becomes 0
            "0x0000ffff | 0xffffffff | 0xffff", // extended with zeros: the upper half becomes 0
            "0x00000000 | 0xffffffff | 0x0000"  // smallest immediate
    })
    void andi(@Bits int result, @Bits int value, int immediate) throws Exception {
        cpu.setRegister($t2, value);
        simulate("andi", $t1.number, $t2.number, immediate);
        assertRegister(result, cpu, $t1);
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x0f0f3f3f | 0x0f0f0f0f | 0x3333", // each combination of two bits, the upper half stays
            "0x0000ffff | 0x00000000 | 0xffff", // extended with zeros: the upper half stays 0
            "0x0f0f0f0f | 0x0f0f0f0f | 0x0000"  // smallest immediate
    })
    void ori(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t2, value);
        simulate("ori", $t1.number, $t2.number, immediate);
        assertRegister(result, cpu, $t1);
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x0f0f3c3c | 0x0f0f0f0f | 0x3333", // each combination of two bits, the upper half stays
            "0x0000ffff | 0x00000000 | 0xffff", // extended with zeros: the upper half stays 0
            "0x0f0f0f0f | 0x0f0f0f0f | 0x0000"  // smallest immediate
    })
    void xori(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t2, value);
        simulate("xori", $t1.number, $t2.number, immediate);
        assertRegister(result, cpu, $t1);
    }

    // result | immediate
    @ParameterizedTest(name = "[result={0}  <-  immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x7fff0000 | 0x7fff", // largest positive result
            "0x80000000 | 0x8000", // the immediate has the sign bit
            "0xffff0000 | 0xffff", // largest immediate
            "0x00010000 | 1",      // the lowest bit goes to bit 16
            "0x00000000 | 0"       // smallest immediate
    })
    void lui(@Bits int result, int immediate) throws Exception {
        simulate("lui", $t1.number, immediate);
        assertRegister(result, cpu, $t1);
    }

    // 0x80000001 has a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x80000001 | 0x80000001 | 0",  // the value stays
            "0x00000002 | 0x80000001 | 1",  // smallest shift
            "0x80000000 | 0x80000001 | 31", // largest shift: only one bit is left
            "0x80000001 | 0x80000001 | 32", // only the low 5 bits count: like 0
            "0x00000002 | 0x80000001 | 33"  // like 1
    })
    void sllv(@Bits int result, @Bits int value, int shiftAmount) throws Exception {
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, shiftAmount);
        simulate("sllv", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // 0x80000001 has a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x80000001 | 0x80000001 | 0",  // the value stays
            "0x40000000 | 0x80000001 | 1",  // smallest shift
            "0x00000001 | 0x80000001 | 31", // largest shift: only one bit is left
            "0x80000001 | 0x80000001 | 32", // only the low 5 bits count: like 0
            "0x40000000 | 0x80000001 | 33"  // like 1
    })
    void srlv(@Bits int result, @Bits int value, int shiftAmount) throws Exception {
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, shiftAmount);
        simulate("srlv", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // 0x80000001 has a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x80000001 | 0x80000001 | 0",  // the value stays
            "0xc0000000 | 0x80000001 | 1",  // smallest shift
            "0xffffffff | 0x80000001 | 31", // largest shift: only copies of the sign are left
            "0x80000001 | 0x80000001 | 32", // only the low 5 bits count: like 0
            "0xc0000000 | 0x80000001 | 33", // like 1
            "0x20000000 | 0x40000001 | 1"   // a positive value gets zeros
    })
    void srav(@Bits int result, @Bits int value, int shiftAmount) throws Exception {
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, shiftAmount);
        simulate("srav", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // 0x80000001 has a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x80000001 | 0x80000001 | 0", // the value stays
            "0x00000002 | 0x80000001 | 1", // smallest shift
            "0x80000000 | 0x80000001 | 31" // largest shift: only one bit is left
    })
    void sll(@Bits int result, @Bits int value, int shiftAmount) throws Exception {
        cpu.setRegister($t2, value);
        simulate("sll", $t1.number, $t2.number, shiftAmount);
        assertRegister(result, cpu, $t1);
    }

    // 0x80000001 has a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x80000001 | 0x80000001 | 0", // the value stays
            "0x40000000 | 0x80000001 | 1", // smallest shift
            "0x00000001 | 0x80000001 | 31" // largest shift: only one bit is left
    })
    void srl(@Bits int result, @Bits int value, int shiftAmount) throws Exception {
        cpu.setRegister($t2, value);
        simulate("srl", $t1.number, $t2.number, shiftAmount);
        assertRegister(result, cpu, $t1);
    }

    // 0x80000001 has a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x80000001 | 0x80000001 | 0",  // the value stays
            "0xc0000000 | 0x80000001 | 1",  // smallest shift
            "0xffffffff | 0x80000001 | 31", // largest shift: only copies of the sign are left
            "0x20000000 | 0x40000001 | 1"   // a positive value gets zeros
    })
    void sra(@Bits int result, @Bits int value, int shiftAmount) throws Exception {
        cpu.setRegister($t2, value);
        simulate("sra", $t1.number, $t2.number, shiftAmount);
        assertRegister(result, cpu, $t1);
    }

    // result | value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0  | 0x00000000", // none
            "1  | 0x80000000", // one
            "31 | 0xfffffffe", // all but the last
            "32 | 0xffffffff", // all
            "4  | 0xf0ffffff"  // ones behind the first zero do not count
    })
    void clo(int result, @Bits int value) throws Exception {
        cpu.setRegister($t2, value);
        simulate("clo", $t1.number, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    // result | value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0  | 0xffffffff", // none
            "1  | 0x7fffffff", // one
            "31 | 0x00000001", // all but the last
            "32 | 0x00000000", // all
            "4  | 0x0f000000"  // zeros behind the first one do not count
    })
    void clz(int result, @Bits int value) throws Exception {
        cpu.setRegister($t2, value);
        simulate("clz", $t1.number, $t2.number);
        assertRegister(result, cpu, $t1);
    }
}