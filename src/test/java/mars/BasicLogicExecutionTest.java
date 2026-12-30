package mars;

import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.InstructionSimulator.simulate;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Bitwise logic, shifts and counting of leading bits.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction: destination first, then the sources.
 * The destination is 0xDEAD_BEEF before: this value in a failure means that the instruction did not write its result.
 * Expected values: MIPS32 specification, checked with qemu-mips, not MARS.
 */
class BasicLogicExecutionTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
    }

    // the values contain each combination of two bits, in every byte
    @Test
    void and() throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x0f0f0f0f);
        cpu.setRegister($t3, 0x33333333);
        simulate("and", $t1.number, $t2.number, $t3.number);
        assertEquals(0x03030303, cpu.getRegister($t1));
    }

    // the values contain each combination of two bits, in every byte
    @Test
    void or() throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x0f0f0f0f);
        cpu.setRegister($t3, 0x33333333);
        simulate("or", $t1.number, $t2.number, $t3.number);
        assertEquals(0x3f3f3f3f, cpu.getRegister($t1));
    }

    // the values contain each combination of two bits, in every byte
    @Test
    void xor() throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x0f0f0f0f);
        cpu.setRegister($t3, 0x33333333);
        simulate("xor", $t1.number, $t2.number, $t3.number);
        assertEquals(0x3c3c3c3c, cpu.getRegister($t1));
    }

    // the values contain each combination of two bits, in every byte
    @Test
    void nor() throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x0f0f0f0f);
        cpu.setRegister($t3, 0x33333333);
        simulate("nor", $t1.number, $t2.number, $t3.number);
        assertEquals(-0x3f3f3f40, cpu.getRegister($t1));
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x00000303 | 0x0f0f0f0f  | 0x3333", // each combination of two bits, the upper half becomes 0
            "0x0000ffff | -0x00000001 | 0xffff"  // extended with zeros: the upper half becomes 0
    })
    void andi(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("andi", $t1.number, $t2.number, immediate);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x0f0f3f3f | 0x0f0f0f0f | 0x3333", // each combination of two bits, the upper half stays
            "0x0000ffff | 0x00000000 | 0xffff"  // extended with zeros: the upper half stays 0
    })
    void ori(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("ori", $t1.number, $t2.number, immediate);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x0f0f3c3c | 0x0f0f0f0f | 0x3333", // each combination of two bits, the upper half stays
            "0x0000ffff | 0x00000000 | 0xffff"  // extended with zeros: the upper half stays 0
    })
    void xori(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("xori", $t1.number, $t2.number, immediate);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | immediate
    @ParameterizedTest(name = "[result={0}  <-  immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "2147418112  | 0x7fff", // largest positive result
            "-2147483648 | 0x8000", // the immediate has the sign bit
            "-65536      | 0xffff", // largest immediate
            "65536       | 1"       // the lowest bit goes to bit 16
    })
    void lui(int result, int immediate) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        simulate("lui", $t1.number, immediate);
        assertEquals(result, cpu.getRegister($t1));
    }

    // -2147483647 is 0x80000001: a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2147483647 | -2147483647 | 0",  // the value stays
            "2           | -2147483647 | 1",  // smallest shift
            "-2147483648 | -2147483647 | 31", // largest shift: only one bit is left
            "-2147483647 | -2147483647 | 32", // only the low 5 bits count: like 0
            "2           | -2147483647 | 33"  // like 1
    })
    void sllv(int result, int value, int shiftAmount) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, shiftAmount);
        simulate("sllv", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // -2147483647 is 0x80000001: a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2147483647 | -2147483647 | 0",  // the value stays
            "1073741824  | -2147483647 | 1",  // smallest shift
            "1           | -2147483647 | 31", // largest shift: only one bit is left
            "-2147483647 | -2147483647 | 32", // only the low 5 bits count: like 0
            "1073741824  | -2147483647 | 33"  // like 1
    })
    void srlv(int result, int value, int shiftAmount) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, shiftAmount);
        simulate("srlv", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // -2147483647 is 0x80000001: a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2147483647 | -2147483647 | 0",  // the value stays
            "-1073741824 | -2147483647 | 1",  // smallest shift
            "-1          | -2147483647 | 31", // largest shift: only copies of the sign are left
            "-2147483647 | -2147483647 | 32", // only the low 5 bits count: like 0
            "-1073741824 | -2147483647 | 33", // like 1
            "536870912   | 1073741825  | 1"   // a positive value gets zeros
    })
    void srav(int result, int value, int shiftAmount) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, shiftAmount);
        simulate("srav", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // -2147483647 is 0x80000001: a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2147483647 | -2147483647 | 0", // the value stays
            "2           | -2147483647 | 1", // smallest shift
            "-2147483648 | -2147483647 | 31" // largest shift: only one bit is left
    })
    void sll(int result, int value, int shiftAmount) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("sll", $t1.number, $t2.number, shiftAmount);
        assertEquals(result, cpu.getRegister($t1));
    }

    // -2147483647 is 0x80000001: a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2147483647 | -2147483647 | 0", // the value stays
            "1073741824  | -2147483647 | 1", // smallest shift
            "1           | -2147483647 | 31" // largest shift: only one bit is left
    })
    void srl(int result, int value, int shiftAmount) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("srl", $t1.number, $t2.number, shiftAmount);
        assertEquals(result, cpu.getRegister($t1));
    }

    // -2147483647 is 0x80000001: a bit at each end, so a lost and a kept bit can be seen at both sides
    // result | value | shiftAmount
    @ParameterizedTest(name = "[result={0}  <-  value={1}, shiftAmount={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2147483647 | -2147483647 | 0",  // the value stays
            "-1073741824 | -2147483647 | 1",  // smallest shift
            "-1          | -2147483647 | 31", // largest shift: only copies of the sign are left
            "536870912   | 1073741825  | 1"   // a positive value gets zeros
    })
    void sra(int result, int value, int shiftAmount) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("sra", $t1.number, $t2.number, shiftAmount);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0  | 0",           // none
            "1  | -2147483648", // one
            "31 | -2",          // all but the last
            "32 | -1",          // all
            "4  | -251658241"   // 0xf0ffffff: ones behind the first zero do not count
    })
    void clo(int result, int value) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("clo", $t1.number, $t2.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0  | -1",         // none
            "1  | 2147483647", // one
            "31 | 1",          // all but the last
            "32 | 0",          // all
            "4  | 251658240"   // 0x0f000000: zeros behind the first one do not count
    })
    void clz(int result, int value) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("clz", $t1.number, $t2.number);
        assertEquals(result, cpu.getRegister($t1));
    }
}