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
import static mars.util.Cpu.Gpr.$zero;
import static mars.util.Cpu.Special.PC;
import static mars.util.InstructionSimulator.simulate;
import static mars.util.StateAssertions.assertRegister;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Conditional traps: each instruction with values that trap and values that do not.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction.
 * The general purpose and floating point registers, hi and lo are 0xDEAD_BEEF before: this value in a failure means
 * that the instruction did not write its result, or that the test forgot an operand.
 * PC already points to the next instruction during the execution, EPC is the address of the instruction itself.
 * Expected values: MIPS32 specification, not MARS. Checked with qemu-mips, except for the registers of coprocessor 0.
 */
class BasicTrapExecutionTest {

    // Cause register: ExcCode (bits 6..2) and two bits that are always 0; all higher bits are 0 here
    private static final int CAUSE_TRAP = 0b01101_00; // Tr, 13
    // the same with BD (bit 31), for an instruction in a delay slot
    private static final int CAUSE_TRAP_IN_A_DELAY_SLOT = 0b1_000000000000000000000000_01101_00; // Tr, 13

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

    // equal
    @Test
    void teqTraps() throws Exception {
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void teqTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "5 | 6", // smaller
            "6 | 5"  // greater
    })
    void teqDoesNotTrap(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        assertDoesNotThrow(() -> simulate("teq", $t1.number, $t2.number));
    }

    // value1 compared with value2
    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "5 | 6", // smaller
            "6 | 5"  // greater
    })
    void tneTraps(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tne", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tneTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 6);
        assertThrows(ProcessingException.class, () -> simulate("tne", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    // equal
    @Test
    void tneDoesNotTrap() throws Exception {
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        assertDoesNotThrow(() -> simulate("tne", $t1.number, $t2.number));
    }

    // value1 compared with value2
    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0 | 0", // equal
            "6 | 5", // greater
            "0 | -1" // the same the other way round
    })
    void tgeTraps(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tge", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tgeTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        assertThrows(ProcessingException.class, () -> simulate("tge", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "5  | 6", // smaller
            "-1 | 0", // signs differ: -1 is smaller if signed, greater if unsigned
            "-2 | -1" // both negative
    })
    void tgeDoesNotTrap(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        assertDoesNotThrow(() -> simulate("tge", $t1.number, $t2.number));
    }

    // value1 compared with value2
    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0  | 0", // equal
            "6  | 5", // greater
            "-1 | 0"  // signs differ: -1 is smaller if signed, greater if unsigned
    })
    void tgeuTraps(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tgeu", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tgeuTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        assertThrows(ProcessingException.class, () -> simulate("tgeu", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "5  | 6",  // smaller
            "0  | -1", // the same the other way round
            "-2 | -1"  // both negative
    })
    void tgeuDoesNotTrap(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        assertDoesNotThrow(() -> simulate("tgeu", $t1.number, $t2.number));
    }

    // value1 compared with value2
    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "5  | 6", // smaller
            "-1 | 0", // signs differ: -1 is smaller if signed, greater if unsigned
            "-2 | -1" // both negative
    })
    void tltTraps(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tlt", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tltTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 6);
        assertThrows(ProcessingException.class, () -> simulate("tlt", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0 | 0", // equal
            "6 | 5", // greater
            "0 | -1" // the same the other way round
    })
    void tltDoesNotTrap(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        assertDoesNotThrow(() -> simulate("tlt", $t1.number, $t2.number));
    }

    // value1 compared with value2
    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "5  | 6",  // smaller
            "0  | -1", // the same the other way round
            "-2 | -1"  // both negative
    })
    void tltuTraps(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tltu", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tltuTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 6);
        assertThrows(ProcessingException.class, () -> simulate("tltu", $t1.number, $t2.number));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0  | 0", // equal
            "6  | 5", // greater
            "-1 | 0"  // signs differ: -1 is smaller if signed, greater if unsigned
    })
    void tltuDoesNotTrap(int value1, int value2) throws Exception {
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        assertDoesNotThrow(() -> simulate("tltu", $t1.number, $t2.number));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5      | 5",     // equal
            "-1     | -1",    // extended with its sign, -1 is equal to -1
            "32767  | 32767", // largest immediate: equal
            "-32768 | -32768" // smallest immediate: equal
    })
    void teqiTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("teqi", $t1.number, immediate));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void teqiTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        assertThrows(ProcessingException.class, () -> simulate("teqi", $t1.number, 5));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5 | 6", // smaller
            "6 | 5"  // greater
    })
    void teqiDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("teqi", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5 | 6", // smaller
            "6 | 5"  // greater
    })
    void tneiTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tnei", $t1.number, immediate));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tneiTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        assertThrows(ProcessingException.class, () -> simulate("tnei", $t1.number, 6));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5      | 5",     // equal
            "-1     | -1",    // extended with its sign, -1 is equal to -1
            "32767  | 32767", // largest immediate: equal
            "-32768 | -32768" // smallest immediate: equal
    })
    void tneiDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tnei", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0      | 0",     // equal
            "6      | 5",     // greater
            "0      | -1",    // the same the other way round
            "32767  | 32767", // largest immediate: equal
            "-32768 | -32768" // smallest immediate: equal
    })
    void tgeiTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tgei", $t1.number, immediate));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tgeiTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        assertThrows(ProcessingException.class, () -> simulate("tgei", $t1.number, 5));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5      | 6",     // smaller
            "-1     | 0",     // signs differ: -1 is smaller if signed, greater if unsigned
            "-2     | -1",    // both negative
            "32766  | 32767", // largest immediate: smaller
            "-32769 | -32768" // smallest immediate: smaller
    })
    void tgeiDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tgei", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0      | 0",     // equal
            "6      | 5",     // greater
            "-1     | 0",     // signs differ: -1 is smaller if signed, greater if unsigned
            "32767  | 32767", // largest immediate: equal
            "-32768 | -32768" // smallest immediate: equal
    })
    void tgeiuTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tgeiu", $t1.number, immediate));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tgeiuTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        assertThrows(ProcessingException.class, () -> simulate("tgeiu", $t1.number, 5));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5      | 6",     // smaller
            "0      | -1",    // the same the other way round
            "-2     | -1",    // both negative
            "65536  | -1",    // extended with its sign, -1 is the largest value; with zeros it would be 65535
            "32766  | 32767", // largest immediate: smaller
            "-32769 | -32768" // smallest immediate: smaller
    })
    void tgeiuDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tgeiu", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5      | 6",     // smaller
            "-1     | 0",     // signs differ: -1 is smaller if signed, greater if unsigned
            "-2     | -1",    // both negative
            "32766  | 32767", // largest immediate: smaller
            "-32769 | -32768" // smallest immediate: smaller
    })
    void tltiTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tlti", $t1.number, immediate));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tltiTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        assertThrows(ProcessingException.class, () -> simulate("tlti", $t1.number, 6));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0      | 0",     // equal
            "6      | 5",     // greater
            "0      | -1",    // the same the other way round
            "32767  | 32767", // largest immediate: equal
            "-32768 | -32768" // smallest immediate: equal
    })
    void tltiDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tlti", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5      | 6",     // smaller
            "0      | -1",    // the same the other way round
            "-2     | -1",    // both negative
            "65536  | -1",    // extended with its sign, -1 is the largest value; with zeros it would be 65535
            "32766  | 32767", // largest immediate: smaller
            "-32769 | -32768" // smallest immediate: smaller
    })
    void tltiuTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("tltiu", $t1.number, immediate));
        assertRegister(CAUSE_TRAP, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @Test
    void tltiuTrapsInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t1, 5);
        assertThrows(ProcessingException.class, () -> simulate("tltiu", $t1.number, 6));
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0      | 0",     // equal
            "6      | 5",     // greater
            "-1     | 0",     // signs differ: -1 is smaller if signed, greater if unsigned
            "32767  | 32767", // largest immediate: equal
            "-32768 | -32768" // smallest immediate: equal
    })
    void tltiuDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tltiu", $t1.number, immediate));
    }
}