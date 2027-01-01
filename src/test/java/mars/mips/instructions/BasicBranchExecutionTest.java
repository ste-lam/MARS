package mars.mips.instructions;

import mars.Globals;
import mars.util.Bits;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static mars.Settings.DELAYED_BRANCHING_ENABLED;
import static mars.util.Cpu.Fcr.FCCR;
import static mars.util.Cpu.Gpr.$ra;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Special.PC;
import static mars.util.InstructionSimulator.simulate;
import static mars.util.StateAssertions.assertNoRegisteredDelaySlot;
import static mars.util.StateAssertions.assertNoRegisteredTarget;
import static mars.util.StateAssertions.assertRegister;
import static mars.util.StateAssertions.assertRegisteredDelaySlot;
import static mars.util.StateAssertions.assertRegisteredTarget;

/**
 * Branches and jumps.
 * The simulator has already moved the pc to the next instruction when it calls the simulation code:
 * a pc of 0x00400004 belongs to an instruction at 0x00400000 and is the address of its delay slot.
 * A branch that is taken registers its target, the simulator goes there after the delay slot.
 * A branch that is not taken has a delay slot too, but registers no target.
 * The last operand of a branch is the offset in instructions, the one of j and jal the instr_index.
 * Only the tests with the name ...WithoutDelayedBranching show a setting of MARS, which is described in its help:
 * no delay slot, the instruction changes the pc itself.
 */
class BasicBranchExecutionTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        cpu.fillRegisters(0xDEAD_BEEF);
        // a MIPS processor always has a delay slot, in MARS it is a setting
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, true);
    }

    // operator | value1 | value2
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "beq | 0x00000005 | 0x00000005", // equal
            "bne | 0x00000005 | 0x00000004", // greater, only the lowest bit differs
            "bne | 0x00000004 | 0x00000005", // smaller, only the lowest bit differs
            "bne | 0x00000005 | 0x80000005"  // only the highest bit differs
    })
    void branchOnTwoRegistersTaken(String operator, @Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate(operator, $t1.number, $t2.number, 2);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x0040000c, cpu);
    }

    // operator | value1 | value2
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "beq | 0x00000005 | 0x00000004", // greater, only the lowest bit differs
            "beq | 0x00000004 | 0x00000005", // smaller, only the lowest bit differs
            "beq | 0x00000005 | 0x80000005", // only the highest bit differs
            "bne | 0x00000005 | 0x00000005"  // equal
    })
    void branchOnTwoRegistersNotTaken(String operator, @Bits int value1, @Bits int value2) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate(operator, $t1.number, $t2.number, 2);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertNoRegisteredTarget(cpu);
    }

    // operator | value
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bgez   | 0",           // equal
            "bgez   | 1",           // smallest value above 0
            "bgezal | 0",           // equal
            "bgezal | 1",           // smallest value above 0
            "bgtz   | 1",           // smallest value above 0
            "blez   | -1",          // largest value below 0
            "blez   | 0",           // equal
            "blez   | -2147483648", // only the sign bit
            "bltz   | -1",          // largest value below 0
            "bltz   | -2147483648", // only the sign bit
            "bltzal | -1",          // largest value below 0
            "bltzal | -2147483648"  // only the sign bit
    })
    void branchOnOneRegisterTaken(String operator, int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate(operator, $t1.number, 2);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x0040000c, cpu);
    }

    // operator | value
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bgez   | -1",          // largest value below 0
            "bgez   | -2147483648", // only the sign bit
            "bgezal | -1",          // largest value below 0
            "bgezal | -2147483648", // only the sign bit
            "bgtz   | -1",          // largest value below 0
            "bgtz   | 0",           // equal
            "bgtz   | -2147483648", // only the sign bit
            "blez   | 1",           // smallest value above 0
            "bltz   | 0",           // equal
            "bltz   | 1",           // smallest value above 0
            "bltzal | 0",           // equal
            "bltzal | 1"            // smallest value above 0
    })
    void branchOnOneRegisterNotTaken(String operator, int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate(operator, $t1.number, 2);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertNoRegisteredTarget(cpu);
    }

    // without a condition code FCC0 is used, the lowest bit
    // operator | FCCR
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bc1f | 0b11111110", // only FCC0 is 0
            "bc1t | 0b00000001"  // only FCC0 is 1
    })
    void branchOnTheConditionCodeTaken(String operator, @Bits int fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, fccr);
        simulate(operator, 2);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x0040000c, cpu);
    }

    // without a condition code FCC0 is used, the lowest bit
    // operator | FCCR
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bc1f | 0b00000001", // only FCC0 is 1
            "bc1t | 0b11111110"  // only FCC0 is 0
    })
    void branchOnTheConditionCodeNotTaken(String operator, @Bits int fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, fccr);
        simulate(operator, 2);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertNoRegisteredTarget(cpu);
    }

    // operator | cc | FCCR
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bc1f | 0 | 0b11111110", // smallest cc: only FCC0 is 0
            "bc1f | 7 | 0b01111111", // largest cc: only FCC7 is 0
            "bc1t | 0 | 0b00000001", // smallest cc: only FCC0 is 1
            "bc1t | 7 | 0b10000000"  // largest cc: only FCC7 is 1
    })
    void branchOnANamedConditionCodeTaken(String operator, int cc, @Bits int fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, fccr);
        simulate(operator, cc, 2);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x0040000c, cpu);
    }

    // operator | cc | FCCR
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bc1f | 0 | 0b00000001", // smallest cc: only FCC0 is 1
            "bc1f | 7 | 0b10000000", // largest cc: only FCC7 is 1
            "bc1t | 0 | 0b11111110", // smallest cc: only FCC0 is 0
            "bc1t | 7 | 0b01111111"  // largest cc: only FCC7 is 0
    })
    void branchOnANamedConditionCodeNotTaken(String operator, int cc, @Bits int fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, fccr);
        simulate(operator, cc, 2);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertNoRegisteredTarget(cpu);
    }

    // pc | offset in instructions, counted from the next instruction
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0x0040000c | 2", // forward
            "0x00400000 | -1" // backward
    })
    void beqWithoutDelayedBranching(int pc, int offset) throws Exception {
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, false);
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        simulate("beq", $t1.number, $t2.number, offset);
        assertRegister(pc, cpu, PC);
        assertNoRegisteredDelaySlot(cpu);
    }

    // the program continues with the next instruction, it is not in a delay slot
    @Test
    void bneNotTakenWithoutDelayedBranching() throws Exception {
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, false);
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        simulate("bne", $t1.number, $t2.number, 2);
        assertRegister(0x00400004, cpu, PC);
        assertNoRegisteredDelaySlot(cpu);
    }

    // taken
    @Test
    void bgezDoesNotLink() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("bgez", $t1.number, 2);
        assertRegister(0xDEAD_BEEF, cpu, $ra);
    }

    // the return address is behind the delay slot
    @ParameterizedTest
    @ValueSource(ints = {
            0, // taken
            -1 // not taken, links nevertheless
    })
    void bgezalLinks(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bgezal", $t1.number, 2);
        assertRegister(0x00400008, cpu, $ra);
    }

    // the return address is the next instruction
    @Test
    void bgezalLinksWithoutDelayedBranching() throws Exception {
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, false);
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0);
        simulate("bgezal", $t1.number, 2);
        assertRegister(0x00400004, cpu, $ra);
    }

    // taken
    @Test
    void bltzDoesNotLink() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, -1);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("bltz", $t1.number, 2);
        assertRegister(0xDEAD_BEEF, cpu, $ra);
    }

    // the return address is behind the delay slot
    @ParameterizedTest
    @ValueSource(ints = {
            -1, // taken
            0   // not taken, links nevertheless
    })
    void bltzalLinks(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bltzal", $t1.number, 2);
        assertRegister(0x00400008, cpu, $ra);
    }

    // target | pc | instr_index
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0x0040000c | 0x00400004 | 0x00100003", // an ordinary case
            "0x00000000 | 0x00400004 | 0x00000000", // smallest instr_index
            "0x0ffffffc | 0x00400004 | 0x03ffffff", // largest instr_index
            "0xf040000c | 0xf0400004 | 0x00100003"  // the upper 4 bits come from the pc
    })
    void j(@Bits int target, @Bits int pc, int instrIndex) throws Exception {
        cpu.setRegister(PC, pc);
        simulate("j", instrIndex);
        assertRegister(pc, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(target, cpu);
    }

    @Test
    void jWithoutDelayedBranching() throws Exception {
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, false);
        cpu.setRegister(PC, 0x00400004);
        simulate("j", 0x00100003);
        assertRegister(0x0040000c, cpu, PC);
        assertNoRegisteredDelaySlot(cpu);
    }

    @Test
    void jDoesNotLink() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("j", 0x00100003);
        assertRegister(0xDEAD_BEEF, cpu, $ra);
    }

    // target | pc | instr_index
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0x0040000c | 0x00400004 | 0x00100003", // an ordinary case
            "0x00000000 | 0x00400004 | 0x00000000", // smallest instr_index
            "0x0ffffffc | 0x00400004 | 0x03ffffff", // largest instr_index
            "0xf040000c | 0xf0400004 | 0x00100003"  // the upper 4 bits come from the pc
    })
    void jal(@Bits int target, @Bits int pc, int instrIndex) throws Exception {
        cpu.setRegister(PC, pc);
        simulate("jal", instrIndex);
        assertRegister(pc, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(target, cpu);
    }

    // the return address is behind the delay slot
    @Test
    void jalLinks() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("jal", 0x00100003);
        assertRegister(0x00400008, cpu, $ra);
    }

    @Test
    void jr() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0x0040000c);
        simulate("jr", $t1.number);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x0040000c, cpu);
    }

    @Test
    void jrDoesNotLink() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0x0040000c);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("jr", $t1.number);
        assertRegister(0xDEAD_BEEF, cpu, $ra);
    }

    @Test
    void jalr() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t2, 0x0040000c);
        simulate("jalr", $t1.number, $t2.number);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x0040000c, cpu);
    }

    // the return address is behind the delay slot
    @Test
    void jalrLinksInTheNamedRegister() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x0040000c);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("jalr", $t1.number, $t2.number);
        assertRegister(0x00400008, cpu, $t1);
        assertRegister(0xDEAD_BEEF, cpu, $ra);
    }

    @Test
    void jalrWithImpliedRa() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0x0040000c);
        simulate("jalr", $t1.number);
        assertRegister(0x00400004, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x0040000c, cpu);
    }

    // the return address is behind the delay slot
    @Test
    void jalrWithImpliedRaLinks() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0x0040000c);
        simulate("jalr", $t1.number);
        assertRegister(0x00400008, cpu, $ra);
    }

    // the branch itself is the target, the offset -1 is counted from the next instruction
    // operator | value1 | value2
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "beq | 5 | 5",
            "bne | 5 | 4"
    })
    void branchOnTwoRegistersBackward(String operator, int value1, int value2) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate(operator, $t1.number, $t2.number, -1);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x00400000, cpu);
    }

    // operator | value that takes the branch
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bgez   | 0",
            "bgezal | 0",
            "bgtz   | 1",
            "blez   | 0",
            "bltz   | -1",
            "bltzal | -1"
    })
    void branchOnOneRegisterBackward(String operator, int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate(operator, $t1.number, -1);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x00400000, cpu);
    }

    // operator | FCCR
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bc1f | 0b00000000",
            "bc1t | 0b00000001"
    })
    void floatingPointBranchBackward(String operator, @Bits int fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, fccr);
        simulate(operator, -1);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x00400000, cpu);
    }

    // operator | FCCR
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bc1f | 0b00000000",
            "bc1t | 0b00000010"
    })
    void floatingPointBranchNamedConditionCodeBackward(String operator, @Bits int fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, fccr);
        simulate(operator, 1, -1);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x00400000, cpu);
    }

    // A taken branch or jump in the delay slot of a branch that is not taken. MIPS32 does not define a branch in a
    // delay slot (UNPREDICTABLE). MARS before branches that are not taken got a delay slot and a classic pipeline
    // agree: the taken one registers its target. One test for a branch and one for a jump, which register their
    // target through different code.
    @Test
    void beqTakenInTheDelaySlotOfABranchNotTaken() throws Exception {
        cpu.setRegister(PC, 0x00400008);
        cpu.setInDelaySlot();
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        simulate("beq", $t1.number, $t2.number, 2);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x00400010, cpu);
    }

    @Test
    void jInTheDelaySlotOfABranchNotTaken() throws Exception {
        cpu.setRegister(PC, 0x00400008);
        cpu.setInDelaySlot();
        simulate("j", 0x00100006);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x00400018, cpu);
    }

    // A branch that is not taken, in the delay slot of a jump. MIPS32 does not define a branch in a delay slot
    // (UNPREDICTABLE). MARS before branches that are not taken got a delay slot and a classic pipeline agree: the
    // branch registers nothing, the jump takes effect after it. One row for each branch that has a delay slot
    // when it is not taken.

    // operator | value1 | value2
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "beq | 5 | 4",
            "bne | 5 | 5"
    })
    void branchOnTwoRegistersNotTakenInADelaySlot(String operator, int value1, int value2) throws Exception {
        cpu.setRegister(PC, 0x00400008);
        cpu.setInDelaySlot(0);
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate(operator, $t1.number, $t2.number, 2);
        assertNoRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0, cpu); // the one of the jump
    }

    // operator | value
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bgez   | -1",
            "bgezal | -1",
            "bgtz   | 0",
            "blez   | 1",
            "bltz   | 0",
            "bltzal | 0"
    })
    void branchOnOneRegisterNotTakenInADelaySlot(String operator, int value) throws Exception {
        cpu.setRegister(PC, 0x00400008);
        cpu.setInDelaySlot(0);
        cpu.setRegister($t1, value);
        simulate(operator, $t1.number, 2);
        assertNoRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0, cpu); // the one of the jump
    }

    // operator | FCCR
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bc1f | 0b00000001",
            "bc1t | 0b11111110"
    })
    void branchOnTheConditionCodeNotTakenInADelaySlot(String operator, @Bits int fccr) throws Exception {
        cpu.setRegister(PC, 0x00400008);
        cpu.setInDelaySlot(0);
        cpu.setRegister(FCCR, fccr);
        simulate(operator, 2);
        assertNoRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0, cpu); // the one of the jump
    }

    // operator | cc | FCCR
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bc1f | 7 | 0b10000000",
            "bc1t | 7 | 0b01111111"
    })
    void branchOnANamedConditionCodeNotTakenInADelaySlot(String operator, int cc, @Bits int fccr) throws Exception {
        cpu.setRegister(PC, 0x00400008);
        cpu.setInDelaySlot(0);
        cpu.setRegister(FCCR, fccr);
        simulate(operator, cc, 2);
        assertNoRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0, cpu); // the one of the jump
    }
}
