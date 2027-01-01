package mars.mips.instructions;

import mars.Globals;
import mars.util.Bits;
import mars.util.Cpu;
import mars.util.Operands;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.params.aggregator.AggregateWith;
import org.junit.jupiter.params.aggregator.ArgumentsAccessor;
import org.junit.jupiter.params.aggregator.ArgumentsAggregator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.OptionalInt;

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

    // Taken branches and jumps, the columns of a Row. The offset of a branch counts from the next instruction.
    // operator | operands | pc | $t1 | $t2 | FCCR | target | link register | return address | return address without delayed branching
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // two registers
            "beq    | $t1,$t2,2  | 0x00400004 | 0x00000005  | 0x00000005  | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // equal
            "bne    | $t1,$t2,2  | 0x00400004 | 0x00000005  | 0x00000004  | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // greater, only the lowest bit differs
            "bne    | $t1,$t2,2  | 0x00400004 | 0x00000004  | 0x00000005  | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smaller, only the lowest bit differs
            "bne    | $t1,$t2,2  | 0x00400004 | 0x00000005  | 0x80000005  | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only the highest bit differs, in the second operand
            "bne    | $t1,$t2,2  | 0x00400004 | 0x80000005  | 0x00000005  | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only the highest bit differs, in the first operand
            "beq    | $t1,$t2,-1 | 0x00400004 | 0x00000005  | 0x00000005  | 0b0        | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward: the branch itself is the target
            "bne    | $t1,$t2,-1 | 0x00400004 | 0x00000005  | 0x00000004  | 0b0        | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            // one register
            "bgez   | $t1,2      | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // equal
            "bgez   | $t1,2      | 0x00400004 | 0x00000001  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest value above 0
            "bgezal | $t1,2      | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0x00400008  | 0x00400004",  // equal
            "bgezal | $t1,2      | 0x00400004 | 0x00000001  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0x00400008  | 0x00400004",  // smallest value above 0
            "bgtz   | $t1,2      | 0x00400004 | 0x00000001  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest value above 0
            "blez   | $t1,2      | 0x00400004 | 0xffffffff  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // largest value below 0
            "blez   | $t1,2      | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // equal
            "blez   | $t1,2      | 0x00400004 | 0x80000000  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only the sign bit
            "bltz   | $t1,2      | 0x00400004 | 0xffffffff  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // largest value below 0
            "bltz   | $t1,2      | 0x00400004 | 0x80000000  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only the sign bit
            "bltzal | $t1,2      | 0x00400004 | 0xffffffff  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0x00400008  | 0x00400004",  // largest value below 0
            "bltzal | $t1,2      | 0x00400004 | 0x80000000  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0x00400008  | 0x00400004",  // only the sign bit
            "bgez   | $t1,-1     | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            "bgezal | $t1,-1     | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        | 0x00400000 | $ra | 0x00400008  | 0x00400004",  // backward
            "bgtz   | $t1,-1     | 0x00400004 | 0x00000001  | 0xDEAD_BEEF | 0b0        | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            "blez   | $t1,-1     | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            "bltz   | $t1,-1     | 0x00400004 | 0xffffffff  | 0xDEAD_BEEF | 0b0        | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            "bltzal | $t1,-1     | 0x00400004 | 0xffffffff  | 0xDEAD_BEEF | 0b0        | 0x00400000 | $ra | 0x00400008  | 0x00400004",  // backward
            // the condition code FCC0, the lowest bit
            "bc1f   | 2          | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b11111110 | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only FCC0 is 0
            "bc1t   | 2          | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b00000001 | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only FCC0 is 1
            "bc1f   | -1         | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b00000000 | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            "bc1t   | -1         | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b00000001 | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            // a named condition code
            "bc1f   | 0,2        | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b11111110 | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest cc: only FCC0 is 0
            "bc1f   | 7,2        | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b01111111 | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // largest cc: only FCC7 is 0
            "bc1t   | 0,2        | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b00000001 | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest cc: only FCC0 is 1
            "bc1t   | 7,2        | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b10000000 | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // largest cc: only FCC7 is 1
            "bc1f   | 1,-1       | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b00000000 | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            "bc1t   | 1,-1       | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b00000010 | 0x00400000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // backward
            // jumps: the last operand of j and jal is the instr_index
            "j      | 0x00100003 | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // an ordinary case
            "j      | 0x00000000 | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b0        | 0x00000000 | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest instr_index
            "j      | 0x03ffffff | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b0        | 0x0ffffffc | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // largest instr_index
            "j      | 0x00100003 | 0xf0400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b0        | 0xf040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // the upper 4 bits come from the pc
            "jal    | 0x00100003 | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0x00400008  | 0x00400004",  // an ordinary case
            "jal    | 0x00000000 | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b0        | 0x00000000 | $ra | 0x00400008  | 0x00400004",  // smallest instr_index
            "jal    | 0x03ffffff | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b0        | 0x0ffffffc | $ra | 0x00400008  | 0x00400004",  // largest instr_index
            "jal    | 0x00100003 | 0xf0400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b0        | 0xf040000c | $ra | 0xf0400008  | 0xf0400004",  // the upper 4 bits come from the pc
            "jr     | $t1        | 0x00400004 | 0x0040000c  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF",
            "jalr   | $t1,$t2    | 0x00400004 | 0xDEAD_BEEF | 0x0040000c  | 0b0        | 0x0040000c | $t1 | 0x00400008  | 0x00400004",  // links in the named register
            "jalr   | $t1        | 0x00400004 | 0x0040000c  | 0xDEAD_BEEF | 0b0        | 0x0040000c | $ra | 0x00400008  | 0x00400004"   // links in $ra
    })
    @interface TakenBranchesAndJumps {
    }

    // Branches that are not taken, the columns of a Row: they have no target.
    // operator | operands | pc | $t1 | $t2 | FCCR | target | link register | return address | return address without delayed branching
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // two registers
            "beq    | $t1,$t2,2 | 0x00400004 | 0x00000005  | 0x00000004  | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // greater, only the lowest bit differs
            "beq    | $t1,$t2,2 | 0x00400004 | 0x00000004  | 0x00000005  | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smaller, only the lowest bit differs
            "beq    | $t1,$t2,2 | 0x00400004 | 0x00000005  | 0x80000005  | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only the highest bit differs, in the second operand
            "beq    | $t1,$t2,2 | 0x00400004 | 0x80000005  | 0x00000005  | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only the highest bit differs, in the first operand
            "bne    | $t1,$t2,2 | 0x00400004 | 0x00000005  | 0x00000005  | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // equal
            // one register
            "bgez   | $t1,2     | 0x00400004 | 0xffffffff  | 0xDEAD_BEEF | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // largest value below 0
            "bgez   | $t1,2     | 0x00400004 | 0x80000000  | 0xDEAD_BEEF | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only the sign bit
            "bgezal | $t1,2     | 0x00400004 | 0xffffffff  | 0xDEAD_BEEF | 0b0        |  | $ra | 0x00400008  | 0x00400004",  // largest value below 0
            "bgezal | $t1,2     | 0x00400004 | 0x80000000  | 0xDEAD_BEEF | 0b0        |  | $ra | 0x00400008  | 0x00400004",  // only the sign bit
            "bgtz   | $t1,2     | 0x00400004 | 0xffffffff  | 0xDEAD_BEEF | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // largest value below 0
            "bgtz   | $t1,2     | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // equal
            "bgtz   | $t1,2     | 0x00400004 | 0x80000000  | 0xDEAD_BEEF | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only the sign bit
            "blez   | $t1,2     | 0x00400004 | 0x00000001  | 0xDEAD_BEEF | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest value above 0
            "bltz   | $t1,2     | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // equal
            "bltz   | $t1,2     | 0x00400004 | 0x00000001  | 0xDEAD_BEEF | 0b0        |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest value above 0
            "bltzal | $t1,2     | 0x00400004 | 0x00000000  | 0xDEAD_BEEF | 0b0        |  | $ra | 0x00400008  | 0x00400004",  // equal
            "bltzal | $t1,2     | 0x00400004 | 0x00000001  | 0xDEAD_BEEF | 0b0        |  | $ra | 0x00400008  | 0x00400004",  // smallest value above 0
            // the condition code FCC0, the lowest bit
            "bc1f   | 2         | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b00000001 |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only FCC0 is 1
            "bc1t   | 2         | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b11111110 |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // only FCC0 is 0
            // a named condition code
            "bc1f   | 0,2       | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b00000001 |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest cc: only FCC0 is 1
            "bc1f   | 7,2       | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b10000000 |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // largest cc: only FCC7 is 1
            "bc1t   | 0,2       | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b11111110 |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF", // smallest cc: only FCC0 is 0
            "bc1t   | 7,2       | 0x00400004 | 0xDEAD_BEEF | 0xDEAD_BEEF | 0b01111111 |  | $ra | 0xDEAD_BEEF | 0xDEAD_BEEF"  // largest cc: only FCC7 is 0
    })
    @interface BranchesNotTaken {
    }

    // no delay slot before the instruction
    @TakenBranchesAndJumps
    void taken(@AggregateWith(Row.Aggregator.class) Row row) throws Exception {
        cpu.setRegister(PC, row.pc);
        cpu.setRegister($t1, row.t1);
        cpu.setRegister($t2, row.t2);
        cpu.setRegister(FCCR, row.fccr);
        simulate(row.operator, row.operands);
        assertRegister(row.pc, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(row.target(), cpu);
        assertRegister(row.returnAddress, cpu, row.linkRegister);
    }

    // no delay slot before the instruction
    @BranchesNotTaken
    void notTaken(@AggregateWith(Row.Aggregator.class) Row row) throws Exception {
        cpu.setRegister(PC, row.pc);
        cpu.setRegister($t1, row.t1);
        cpu.setRegister($t2, row.t2);
        cpu.setRegister(FCCR, row.fccr);
        simulate(row.operator, row.operands);
        assertRegister(row.pc, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertNoRegisteredTarget(cpu);
        assertRegister(row.returnAddress, cpu, row.linkRegister);
    }

    // jalr with a named register links in that one instead of $ra
    @Test
    void jalrDoesNotLinkInRa() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t2, 0x0040000c);
        simulate("jalr", $t1.number, $t2.number);
        assertRegister(0xDEAD_BEEF, cpu, $ra);
    }

    // delayed branching off, a setting of MARS: no delay slot, the instruction changes the pc itself
    @TakenBranchesAndJumps
    void takenWithoutDelayedBranching(@AggregateWith(Row.Aggregator.class) Row row) throws Exception {
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, false);
        cpu.setRegister(PC, row.pc);
        cpu.setRegister($t1, row.t1);
        cpu.setRegister($t2, row.t2);
        cpu.setRegister(FCCR, row.fccr);
        simulate(row.operator, row.operands);
        assertRegister(row.target(), cpu, PC);
        assertNoRegisteredDelaySlot(cpu);
        assertRegister(row.returnAddressWithoutDelayedBranching, cpu, row.linkRegister);
    }

    // delayed branching off, a setting of MARS: the program goes on with the next instruction, not in a delay slot
    @BranchesNotTaken
    void notTakenWithoutDelayedBranching(@AggregateWith(Row.Aggregator.class) Row row) throws Exception {
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, false);
        cpu.setRegister(PC, row.pc);
        cpu.setRegister($t1, row.t1);
        cpu.setRegister($t2, row.t2);
        cpu.setRegister(FCCR, row.fccr);
        simulate(row.operator, row.operands);
        assertRegister(row.pc, cpu, PC);
        assertNoRegisteredDelaySlot(cpu);
        assertRegister(row.returnAddressWithoutDelayedBranching, cpu, row.linkRegister);
    }

    // A branch or jump in a delay slot is UNPREDICTABLE in MIPS32. The next four tests are compatibility tests: MARS
    // behaves as SPIM 8.0 with delayed branches, measured with programs that show the flow and, for a branch that is
    // not taken after one that is not taken, with an exception handler that reads Cause and EPC.

    // In the delay slot of a jump: the taken one registers the delay slot again and keeps the target of the jump,
    // which takes effect one instruction later.
    @TakenBranchesAndJumps
    void takenInADelaySlotWithARegisteredTarget(@AggregateWith(Row.Aggregator.class) Row row) throws Exception {
        cpu.setInDelaySlot(0x00400100);
        cpu.setRegister(PC, row.pc);
        cpu.setRegister($t1, row.t1);
        cpu.setRegister($t2, row.t2);
        cpu.setRegister(FCCR, row.fccr);
        simulate(row.operator, row.operands);
        assertRegister(row.pc, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x00400100, cpu);
        assertRegister(row.returnAddress, cpu, row.linkRegister);
    }

    // In the delay slot of a branch that is not taken: the taken one registers its target.
    @TakenBranchesAndJumps
    void takenInADelaySlotWithoutARegisteredTarget(@AggregateWith(Row.Aggregator.class) Row row) throws Exception {
        cpu.setInDelaySlot();
        cpu.setRegister(PC, row.pc);
        cpu.setRegister($t1, row.t1);
        cpu.setRegister($t2, row.t2);
        cpu.setRegister(FCCR, row.fccr);
        simulate(row.operator, row.operands);
        assertRegister(row.pc, cpu, PC);
        assertRegisteredDelaySlot(cpu);
        assertRegisteredTarget(row.target(), cpu);
        assertRegister(row.returnAddress, cpu, row.linkRegister);
    }

    // In the delay slot of a jump: the branch registers nothing, the jump takes effect after it.
    @BranchesNotTaken
    void notTakenInADelaySlotWithARegisteredTarget(@AggregateWith(Row.Aggregator.class) Row row) throws Exception {
        cpu.setInDelaySlot(0x00400100);
        cpu.setRegister(PC, row.pc);
        cpu.setRegister($t1, row.t1);
        cpu.setRegister($t2, row.t2);
        cpu.setRegister(FCCR, row.fccr);
        simulate(row.operator, row.operands);
        assertRegister(row.pc, cpu, PC);
        assertNoRegisteredDelaySlot(cpu);
        assertRegisteredTarget(0x00400100, cpu);
        assertRegister(row.returnAddress, cpu, row.linkRegister);
    }

    // In the delay slot of a branch that is not taken: the branch registers nothing, the next instruction is not in a
    // delay slot.
    @BranchesNotTaken
    void notTakenInADelaySlotWithoutARegisteredTarget(@AggregateWith(Row.Aggregator.class) Row row) throws Exception {
        cpu.setInDelaySlot();
        cpu.setRegister(PC, row.pc);
        cpu.setRegister($t1, row.t1);
        cpu.setRegister($t2, row.t2);
        cpu.setRegister(FCCR, row.fccr);
        simulate(row.operator, row.operands);
        assertRegister(row.pc, cpu, PC);
        assertNoRegisteredDelaySlot(cpu);
        assertNoRegisteredTarget(cpu);
        assertRegister(row.returnAddress, cpu, row.linkRegister);
    }

    /**
     * A row of the tables of branches and jumps: the instruction with its inputs and the values it has to produce
     * whatever the state of the delayed branch is. The columns: operator | operands | pc | $t1 | $t2 | FCCR |
     * target (empty: not taken) | link register | return address | return address without delayed branching.
     * 0xDEAD_BEEF in a register column is the value of @BeforeEach: the instruction does not read the register, or
     * does not change the link register.
     */
    static final class Row {
        final String operator;
        final int[] operands;
        final int pc;
        final int t1;
        final int t2;
        final int fccr;
        private final OptionalInt target;
        final Cpu.Gpr linkRegister;
        final int returnAddress;
        final int returnAddressWithoutDelayedBranching;

        private Row(ArgumentsAccessor columns) {
            Bits.Converter bits = new Bits.Converter();
            operator = columns.getString(0);
            operands = (int[]) new Operands.Converter().convert(columns.getString(1), int[].class);
            pc = (int) bits.convert(columns.getString(2), int.class);
            t1 = (int) bits.convert(columns.getString(3), int.class);
            t2 = (int) bits.convert(columns.getString(4), int.class);
            fccr = (int) bits.convert(columns.getString(5), int.class);
            String targetColumn = columns.getString(6);
            target = targetColumn == null ? OptionalInt.empty() : OptionalInt.of((int) bits.convert(targetColumn, int.class));
            linkRegister = Cpu.Gpr.valueOf(columns.getString(7));
            returnAddress = (int) bits.convert(columns.getString(8), int.class);
            returnAddressWithoutDelayedBranching = (int) bits.convert(columns.getString(9), int.class);
        }

        /** The target of a taken branch or jump. */
        int target() {
            return target.orElseThrow(() -> new IllegalStateException("a branch that is not taken has no target: " + operator));
        }

        static final class Aggregator implements ArgumentsAggregator {
            @Override
            public Object aggregateArguments(ArgumentsAccessor columns, ParameterContext context) {
                if (columns.size() != 10)
                    throw new IllegalArgumentException("a row has 10 columns, not " + columns.size() + ": " + columns.toList());
                return new Row(columns);
            }
        }
    }
}
