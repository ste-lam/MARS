package mars.mips.instructions;

import mars.Globals;
import mars.ProcessingException;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.Settings.DELAYED_BRANCHING_ENABLED;
import static mars.util.Cpu.Cp0.CAUSE;
import static mars.util.Cpu.Cp0.EPC;
import static mars.util.Cpu.Cp0.STATUS;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.Cpu.Gpr.$zero;
import static mars.util.Cpu.Special.HI;
import static mars.util.Cpu.Special.LO;
import static mars.util.Cpu.Special.PC;
import static mars.util.InstructionSimulator.simulate;
import static mars.util.StateAssertions.assertRegister;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Integer arithmetic, comparisons (slt) and the registers hi and lo.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction: destination first, then the sources.
 * Values the instruction does not name, such as hi and lo of mult, come after them.
 * The general purpose and floating point registers, hi and lo are 0xDEAD_BEEF before: this value in a failure means
 * that the instruction did not write its result, or that the test forgot an operand.
 * PC already points to the next instruction during the execution, EPC is the address of the instruction itself.
 * Expected values: MIPS32 specification, not MARS. Checked with qemu-mips, except for the registers of coprocessor 0.
 */
class BasicArithmeticExecutionTest {

    // Cause register: ExcCode (bits 6..2) and two bits that are always 0; all higher bits are 0 here
    private static final int CAUSE_OVERFLOW = 0b01100_00; // Ov, 12
    // the same with BD (bit 31), for an instruction in a delay slot
    private static final int CAUSE_OVERFLOW_IN_A_DELAY_SLOT = 0b1_000000000000000000000000_01100_00; // Ov, 12

    // Status register as after the reset, only EXL is set by the exception: IM, 0, UM, 0, ERL, EXL, IE
    private static final int STATUS_WITH_EXL = 0b11111111_000_1_0_0_1_1;

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        cpu.fillRegisters(0xDEAD_BEEF);
        // a MIPS processor always has a delay slot, in MARS it is a setting
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, true);
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "12          | 5           | 7",           // an ordinary case
            "2147483647  | 2147483646  | 1",           // largest result
            "-2147483648 | -2147483647 | -1",          // smallest result
            "-2147483647 | 1           | -2147483648", // different signs never overflow: positive + negative, negative sum
            "2147483646  | 2147483647  | -1",          // positive + negative, positive sum
            "-2147483647 | -2147483648 | 1",           // negative + positive, negative sum
            "0           | 0           | 0",           // smallest sum that is not negative
            "2147483646  | -1          | 2147483647"   // negative + positive, positive sum
    })
    void add(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("add", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "2147483647  | 1",           // first result beyond the largest
            "-2147483648 | -2147483648", // both smallest: the sum is cut to 0
            "-2147483648 | -1"           // first result below the smallest
    })
    void addOverflow(int value1, int value2) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("add", $t1.number, $t2.number, $t3.number));
        assertRegister(CAUSE_OVERFLOW, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(0xDEAD_BEEF, cpu, $t1);
    }

    @Test
    void addOverflowInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 2147483647);
        cpu.setRegister($t3, 1);
        assertThrows(ProcessingException.class, () -> simulate("add", $t1.number, $t2.number, $t3.number));
        assertRegister(CAUSE_OVERFLOW_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "12          | 5           | 7",  // an ordinary case
            "-2147483648 | 2147483647  | 1",  // no overflow where add has one
            "2147483647  | -2147483648 | -1", // the same at the other end
            "0           | -1          | 1"   // wraps around to 0
    })
    void addu(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("addu", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // $zero is always 0
    @Test
    void adduResultInZeroIsDiscarded() throws Exception {
        cpu.setRegister($t2, 5);
        cpu.setRegister($t3, 7);
        simulate("addu", $zero.number, $t2.number, $t3.number);
        assertRegister(0, cpu, $zero);
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2          | 5           | 7",          // an ordinary case
            "-2147483648 | -2147483647 | 1",          // smallest result
            "2147483647  | 2147483646  | -1",         // largest result
            "-2147483647 | 0           | 2147483647", // equal signs never overflow: both positive, negative difference
            "2147483646  | 2147483647  | 1",          // both positive, positive difference
            "-2147483647 | -2147483648 | -1",         // both negative, negative difference
            "0           | 0           | 0",          // smallest difference that is not negative
            "2147483647  | -1          | -2147483648" // both negative, positive difference
    })
    void sub(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("sub", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "2147483647  | -1",         // first result beyond the largest
            "-2147483648 | 1",          // first result below the smallest
            "0           | -2147483648" // the smallest value has no positive counterpart
    })
    void subOverflow(int value1, int value2) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("sub", $t1.number, $t2.number, $t3.number));
        assertRegister(CAUSE_OVERFLOW, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(0xDEAD_BEEF, cpu, $t1);
    }

    @Test
    void subOverflowInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, -2147483648);
        cpu.setRegister($t3, 1);
        assertThrows(ProcessingException.class, () -> simulate("sub", $t1.number, $t2.number, $t3.number));
        assertRegister(CAUSE_OVERFLOW_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2          | 5           | 7", // an ordinary case
            "2147483647  | -2147483648 | 1", // no overflow where sub has one
            "-2147483648 | 2147483647  | -1" // the same at the other end
    })
    void subu(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("subu", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "-42 | 6          | -7",   // an ordinary case with a sign
            "-2  | 2147483647 | 2",    // the sign of the low 32 bits is not the sign of the product
            "0   | 65536      | 65536" // first power of 2 beyond the low 32 bits
    })
    void mul(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("mul", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "-50         | 50          | -100",   // an ordinary case
            "32767       | 0           | 32767",  // largest immediate
            "-32768      | 0           | -32768", // smallest immediate
            "2147483647  | 2147483646  | 1",      // largest result
            "-2147483648 | -2147483647 | -1",     // smallest result
            "-1          | 0           | -1",     // different signs never overflow: positive + negative, negative sum
            "2147483646  | 2147483647  | -1",     // positive + negative, positive sum
            "-2147483647 | -2147483648 | 1",      // negative + positive, negative sum
            "0           | 0           | 0",      // smallest sum that is not negative
            "0           | -1          | 1"       // negative + positive, positive sum
    })
    void addi(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t2, value);
        simulate("addi", $t1.number, $t2.number, immediate);
        assertRegister(result, cpu, $t1);
    }

    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "2147483647  | 1", // first result beyond the largest
            "-2147483648 | -1" // first result below the smallest
    })
    void addiOverflow(int value, int immediate) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("addi", $t1.number, $t2.number, immediate));
        assertRegister(CAUSE_OVERFLOW, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(0xDEAD_BEEF, cpu, $t1);
    }

    @Test
    void addiOverflowInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 2147483647);
        assertThrows(ProcessingException.class, () -> simulate("addi", $t1.number, $t2.number, 1));
        assertRegister(CAUSE_OVERFLOW_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "-50         | 50          | -100",   // an ordinary case
            "32767       | 0           | 32767",  // largest immediate
            "-32768      | 0           | -32768", // smallest immediate
            "-2147483648 | 2147483647  | 1",      // no overflow where addi has one
            "2147483647  | -2147483648 | -1"      // the same at the other end
    })
    void addiu(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t2, value);
        simulate("addiu", $t1.number, $t2.number, immediate);
        assertRegister(result, cpu, $t1);
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "1 | 5  | 6",  // smaller
            "0 | 0  | 0",  // equal
            "0 | 6  | 5",  // greater
            "1 | -1 | 0",  // signs differ: -1 is smaller if signed, greater if unsigned
            "0 | 0  | -1", // the same the other way round
            "1 | -2 | -1"  // both negative
    })
    void slt(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("slt", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "1 | 5  | 6",  // smaller
            "0 | 0  | 0",  // equal
            "0 | 6  | 5",  // greater
            "0 | -1 | 0",  // signs differ: -1 is smaller if signed, greater if unsigned
            "1 | 0  | -1", // the same the other way round
            "1 | -2 | -1"  // both negative
    })
    void sltu(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("sltu", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "1 | 5      | 6",      // smaller
            "0 | 0      | 0",      // equal
            "0 | 6      | 5",      // greater
            "1 | -1     | 0",      // signs differ: -1 is smaller if signed, greater if unsigned
            "0 | 0      | -1",     // the same the other way round
            "1 | -2     | -1",     // both negative
            "1 | 32766  | 32767",  // largest immediate: smaller
            "0 | 32767  | 32767",  // largest immediate: equal
            "1 | -32769 | -32768", // smallest immediate: smaller
            "0 | -32768 | -32768"  // smallest immediate: equal
    })
    void slti(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t2, value);
        simulate("slti", $t1.number, $t2.number, immediate);
        assertRegister(result, cpu, $t1);
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "1 | 5      | 6",      // smaller
            "0 | 0      | 0",      // equal
            "0 | 6      | 5",      // greater
            "0 | -1     | 0",      // signs differ: -1 is smaller if signed, greater if unsigned
            "1 | 0      | -1",     // the same the other way round
            "1 | -2     | -1",     // both negative
            "1 | 65536  | -1",     // extended with its sign, -1 is the largest value; with zeros it would be 65535
            "1 | 32766  | 32767",  // largest immediate: smaller
            "0 | 32767  | 32767",  // largest immediate: equal
            "1 | -32769 | -32768", // smallest immediate: smaller
            "0 | -32768 | -32768"  // smallest immediate: equal
    })
    void sltiu(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t2, value);
        simulate("sltiu", $t1.number, $t2.number, immediate);
        assertRegister(result, cpu, $t1);
    }

    // value1 | value2 | hi | lo
    @ParameterizedTest(name = "[value1={0}, value2={1}]  ->  hi={2}, lo={3}")
    @CsvSource(delimiter = '|', value = {
            "6           | 7           | 0           | 42",         // an ordinary case
            "-1          | 1           | -1          | -1",         // negative product: hi is filled with the sign
            "-1          | -1          | 0           | 1",          // both negative
            "65536       | 65535       | 0           | -65536",     // largest multiple of 65536 that fits into lo
            "65536       | 65536       | 1           | 0",          // the next one needs hi
            "-2147483648 | -2147483648 | 1073741824  | 0",          // largest product
            "-2147483648 | 2147483647  | -1073741824 | -2147483648" // smallest product
    })
    void mult(int value1, int value2, int hi, int lo) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate("mult", $t1.number, $t2.number);
        assertRegister(hi, cpu, HI);
        assertRegister(lo, cpu, LO);
    }

    // value1 | value2 | hi | lo
    @ParameterizedTest(name = "[value1={0}, value2={1}]  ->  hi={2}, lo={3}")
    @CsvSource(delimiter = '|', value = {
            "6     | 7     | 0  | 42",     // an ordinary case
            "-1    | 1     | 0  | -1",     // the same bits without sign: hi stays 0
            "65536 | 65535 | 0  | -65536", // largest multiple of 65536 that fits into lo
            "65536 | 65536 | 1  | 0",      // the next one needs hi
            "-1    | -1    | -2 | 1"       // largest product
    })
    void multu(int value1, int value2, int hi, int lo) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate("multu", $t1.number, $t2.number);
        assertRegister(hi, cpu, HI);
        assertRegister(lo, cpu, LO);
    }

    // value1 | value2 | hi | lo
    @ParameterizedTest(name = "[value1={0}, value2={1}]  ->  hi={2}, lo={3}")
    @CsvSource(delimiter = '|', value = {
            "7           | 2  | 1  | 3",          // rounded towards 0, the remainder has the sign of the dividend
            "-7          | 2  | -1 | -3",
            "7           | -2 | 1  | -3",
            "-7          | -2 | -1 | 3",
            "6           | 2  | 0  | 3",          // no remainder
            "1           | 2  | 1  | 0",          // dividend smaller than divisor
            "-2147483648 | 1  | 0  | -2147483648" // smallest quotient
    })
    void div(int value1, int value2, int hi, int lo) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate("div", $t1.number, $t2.number);
        assertRegister(hi, cpu, HI);
        assertRegister(lo, cpu, LO);
    }

    // hi and lo are UNPREDICTABLE then
    @Test
    void divByZeroRaisesNoException() {
        cpu.setRegister($t1, 7);
        cpu.setRegister($t2, 0);
        assertDoesNotThrow(() -> simulate("div", $t1.number, $t2.number));
    }

    // value1 | value2 | hi | lo
    @ParameterizedTest(name = "[value1={0}, value2={1}]  ->  hi={2}, lo={3}")
    @CsvSource(delimiter = '|', value = {
            "7  | 2  | 1 | 3",          // an ordinary case
            "-1 | 2  | 1 | 2147483647", // the dividend has no sign
            "7  | -1 | 7 | 0",          // the divisor has no sign
            "-1 | 1  | 0 | -1"          // largest quotient
    })
    void divu(int value1, int value2, int hi, int lo) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate("divu", $t1.number, $t2.number);
        assertRegister(hi, cpu, HI);
        assertRegister(lo, cpu, LO);
    }

    // hi and lo are UNPREDICTABLE then
    @Test
    void divuByZeroRaisesNoException() {
        cpu.setRegister($t1, 7);
        cpu.setRegister($t2, 0);
        assertDoesNotThrow(() -> simulate("divu", $t1.number, $t2.number));
    }

    // -1 is 0xffffffff, the largest value of lo
    // value1 | value2 | hi and lo before | hi and lo after
    @ParameterizedTest(name = "[value1={0}, value2={1}, hi={2}, lo={3}]  ->  hi={4}, lo={5}")
    @CsvSource(delimiter = '|', value = {
            "2           | 3           | 0  | 5  | 0          | 11", // an ordinary case
            "1           | 1           | 0  | -2 | 0          | -1", // largest lo without a carry
            "1           | 1           | 0  | -1 | 1          | 0",  // carry from lo to hi
            "-1          | 1           | 1  | 1  | 1          | 0",  // negative product: lo reaches 0 without a borrow
            "-1          | 1           | 1  | 0  | 0          | -1", // borrow from hi
            "-2147483648 | -2147483648 | 1  | 0  | 1073741825 | 0",  // largest product: its upper half is added to hi
            "1           | 1           | -1 | -1 | 0          | 0"   // the 64 bits wrap around
    })
    void madd(int value1, int value2, int hiBefore, int loBefore, int hi, int lo) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(HI, hiBefore);
        cpu.setRegister(LO, loBefore);
        simulate("madd", $t1.number, $t2.number);
        assertRegister(hi, cpu, HI);
        assertRegister(lo, cpu, LO);
    }

    // -1 is 0xffffffff, the largest value of lo
    // value1 | value2 | hi and lo before | hi and lo after
    @ParameterizedTest(name = "[value1={0}, value2={1}, hi={2}, lo={3}]  ->  hi={4}, lo={5}")
    @CsvSource(delimiter = '|', value = {
            "2  | 3  | 0  | 5  | 0  | 11", // an ordinary case
            "1  | 1  | 0  | -2 | 0  | -1", // largest lo without a carry
            "1  | 1  | 0  | -1 | 1  | 0",  // carry from lo to hi
            "-1 | 1  | 1  | 0  | 1  | -1", // no sign: the product is 4294967295, so no borrow
            "-1 | -1 | 1  | 0  | -1 | 1",  // largest product: its upper half is added to hi
            "1  | 1  | -1 | -1 | 0  | 0"   // the 64 bits wrap around
    })
    void maddu(int value1, int value2, int hiBefore, int loBefore, int hi, int lo) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(HI, hiBefore);
        cpu.setRegister(LO, loBefore);
        simulate("maddu", $t1.number, $t2.number);
        assertRegister(hi, cpu, HI);
        assertRegister(lo, cpu, LO);
    }

    // -1 is 0xffffffff, the largest value of lo
    // value1 | value2 | hi and lo before | hi and lo after
    @ParameterizedTest(name = "[value1={0}, value2={1}, hi={2}, lo={3}]  ->  hi={4}, lo={5}")
    @CsvSource(delimiter = '|', value = {
            "2           | 3           | 0          | 11 | 0          | 5",  // an ordinary case
            "1           | 1           | 1          | 1  | 1          | 0",  // lo reaches 0 without a borrow
            "1           | 1           | 1          | 0  | 0          | -1", // borrow from hi
            "-1          | 1           | 0          | -2 | 0          | -1", // negative product: largest lo without a carry
            "-1          | 1           | 0          | -1 | 1          | 0",  // carry from lo to hi
            "-2147483648 | -2147483648 | 2147483647 | 0  | 1073741823 | 0",  // largest product: its upper half is subtracted from hi
            "1           | 1           | 0          | 0  | -1         | -1"  // the 64 bits wrap around
    })
    void msub(int value1, int value2, int hiBefore, int loBefore, int hi, int lo) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(HI, hiBefore);
        cpu.setRegister(LO, loBefore);
        simulate("msub", $t1.number, $t2.number);
        assertRegister(hi, cpu, HI);
        assertRegister(lo, cpu, LO);
    }

    // -1 is 0xffffffff, the largest value of lo
    // value1 | value2 | hi and lo before | hi and lo after
    @ParameterizedTest(name = "[value1={0}, value2={1}, hi={2}, lo={3}]  ->  hi={4}, lo={5}")
    @CsvSource(delimiter = '|', value = {
            "2  | 3  | 0  | 11 | 0  | 5",  // an ordinary case
            "1  | 1  | 1  | 1  | 1  | 0",  // lo reaches 0 without a borrow
            "1  | 1  | 1  | 0  | 0  | -1", // borrow from hi
            "-1 | 1  | 1  | -1 | 1  | 0",  // no sign: the product is 4294967295, so no carry
            "-1 | -1 | -1 | 1  | 1  | 0",  // largest product: its upper half is subtracted from hi
            "1  | 1  | 0  | 0  | -1 | -1"  // the 64 bits wrap around
    })
    void msubu(int value1, int value2, int hiBefore, int loBefore, int hi, int lo) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(HI, hiBefore);
        cpu.setRegister(LO, loBefore);
        simulate("msubu", $t1.number, $t2.number);
        assertRegister(hi, cpu, HI);
        assertRegister(lo, cpu, LO);
    }

    @Test
    void mthi() throws Exception {
        cpu.setRegister($t1, 5);
        cpu.setRegister(HI, 11);
        cpu.setRegister(LO, 22);
        simulate("mthi", $t1.number);
        assertRegister(5, cpu, HI);
        assertRegister(22, cpu, LO);
    }

    @Test
    void mtlo() throws Exception {
        cpu.setRegister($t1, 5);
        cpu.setRegister(HI, 11);
        cpu.setRegister(LO, 22);
        simulate("mtlo", $t1.number);
        assertRegister(11, cpu, HI);
        assertRegister(5, cpu, LO);
    }

    @Test
    void mfhi() throws Exception {
        cpu.setRegister(HI, 11);
        cpu.setRegister(LO, 22);
        simulate("mfhi", $t1.number);
        assertRegister(11, cpu, $t1);
    }

    @Test
    void mflo() throws Exception {
        cpu.setRegister(HI, 11);
        cpu.setRegister(LO, 22);
        simulate("mflo", $t1.number);
        assertRegister(22, cpu, $t1);
    }
}