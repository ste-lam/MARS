package mars;

import mars.assembler.TokenList;
import mars.assembler.TokenTypes;
import mars.mips.instructions.BasicInstruction;
import mars.mips.instructions.Instruction;
import mars.util.Bits;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.OptionalInt;

import static mars.Settings.DELAYED_BRANCHING_ENABLED;
import static mars.util.Cpu.Fcr.FCCR;
import static mars.util.Cpu.Gpr.$ra;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Special.PC;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Branches and jumps: result of the simulation code in the InstructionSet, without assembler and simulator.
 * The simulator has already moved the pc to the next instruction when it calls the simulation code:
 * a pc of 0x00400004 belongs to an instruction at 0x00400000 and is the address of its delay slot.
 * A branch that is taken registers its target, the simulator goes there after the delay slot.
 * The last operand of a branch is the offset in instructions, the one of j and jal the instr_index.
 * Expected values: MIPS32 specification, not MARS.
 */
class BasicBranchExecutionTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        // a MIPS processor always has a delay slot, in MARS it is a setting
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, true);
    }

    /** all that the simulation code reads from a statement are its operands: register numbers and immediates */
    private static class StatementWithOperands extends ProgramStatement {
        private final int[] operands;

        StatementWithOperands(int... operands) {
            super(null, "", null, null, null, 0x00400000, 1);
            this.operands = operands;
        }

        @Override
        public int[] getOperands() {
            return operands;
        }
    }

    private void simulate(String operator, int... operands) throws ProcessingException {
        instruction(operator, operands.length).getSimulationCode().simulate(new StatementWithOperands(operands));
    }

    // some instructions have two forms, e.g. bc1f with and without a condition code
    private BasicInstruction instruction(String operator, int operandCount) {
        for (Instruction instruction : Globals.instructionSet.matchOperator(operator))
            if (operandCount(instruction) == operandCount)
                return (BasicInstruction) instruction;
        throw new IllegalArgumentException(operator + " with " + operandCount + " operands");
    }

    private int operandCount(Instruction instruction) {
        TokenList tokens = instruction.getTokenList();
        int count = 0;
        for (int i = 1; i < tokens.size(); i++) // 0 is the operator
            if (tokens.get(i).getType() != TokenTypes.LEFT_PAREN && tokens.get(i).getType() != TokenTypes.RIGHT_PAREN)
                count++;
        return count;
    }

    // equal
    @Test
    void beqTaken() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        simulate("beq", $t1.number, $t2.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "5 | 4",          // greater, only the lowest bit differs
            "4 | 5",          // smaller, only the lowest bit differs
            "5 | -2147483643" // only the highest bit differs
    })
    void beqNotTaken(int value1, int value2) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate("beq", $t1.number, $t2.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // target | offset in instructions, counted from the delay slot
    @ParameterizedTest(name = "[target={0}, offset={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x00400008 | 1",     // smallest offset forward
            "0x00400000 | -1",    // smallest offset backward: the branch itself
            "0x00420000 | 32767", // largest offset
            "0x003e0004 | -32768" // smallest offset
    })
    void beqOffset(int target, int offset) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        simulate("beq", $t1.number, $t2.number, offset);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(target), cpu.getBranchTarget());
    }

    // pc | offset in instructions, counted from the next instruction
    @ParameterizedTest(name = "[pc={0}, offset={1}]")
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
        assertEquals(pc, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "5 | 4",          // greater, only the lowest bit differs
            "4 | 5",          // smaller, only the lowest bit differs
            "5 | -2147483643" // only the highest bit differs
    })
    void bneTaken(int value1, int value2) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value1);
        cpu.setRegister($t2, value2);
        simulate("bne", $t1.number, $t2.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // equal
    @Test
    void bneNotTaken() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        simulate("bne", $t1.number, $t2.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            0, // equal
            1  // smallest value above 0
    })
    void bgezTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bgez", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            -1,         // largest value below 0
            -2147483648 // only the sign bit
    })
    void bgezNotTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bgez", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // taken
    @Test
    void bgezDoesNotLink() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("bgez", $t1.number, 2);
        assertEquals(0xDEAD_BEEF, cpu.getRegister($ra));
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            0, // equal
            1  // smallest value above 0
    })
    void bgezalTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bgezal", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            -1,         // largest value below 0
            -2147483648 // only the sign bit
    })
    void bgezalNotTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bgezal", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // the return address is behind the delay slot
    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            0, // taken
            -1 // not taken, links nevertheless
    })
    void bgezalLinks(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("bgezal", $t1.number, 2);
        assertEquals(0x00400008, cpu.getRegister($ra));
    }

    // the return address is the next instruction
    @Test
    void bgezalLinksWithoutDelayedBranching() throws Exception {
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, false);
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("bgezal", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister($ra));
    }

    // smallest value above 0
    @Test
    void bgtzTaken() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 1);
        simulate("bgtz", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            -1,         // largest value below 0
            0,          // equal
            -2147483648 // only the sign bit
    })
    void bgtzNotTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bgtz", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            -1,         // largest value below 0
            0,          // equal
            -2147483648 // only the sign bit
    })
    void blezTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("blez", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // smallest value above 0
    @Test
    void blezNotTaken() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 1);
        simulate("blez", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            -1,         // largest value below 0
            -2147483648 // only the sign bit
    })
    void bltzTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bltz", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            0, // equal
            1  // smallest value above 0
    })
    void bltzNotTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bltz", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // taken
    @Test
    void bltzDoesNotLink() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, -1);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("bltz", $t1.number, 2);
        assertEquals(0xDEAD_BEEF, cpu.getRegister($ra));
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            -1,         // largest value below 0
            -2147483648 // only the sign bit
    })
    void bltzalTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bltzal", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            0, // equal
            1  // smallest value above 0
    })
    void bltzalNotTaken(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        simulate("bltzal", $t1.number, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // the return address is behind the delay slot
    @ParameterizedTest(name = "[value={0}]")
    @ValueSource(ints = {
            -1, // taken
            0   // not taken, links nevertheless
    })
    void bltzalLinks(int value) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, value);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("bltzal", $t1.number, 2);
        assertEquals(0x00400008, cpu.getRegister($ra));
    }

    // without a condition code FCC0 is used, the lowest bit
    // only FCC0 is 0
    @Test
    void bc1fTaken() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, 0b11111110);
        simulate("bc1f", 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // without a condition code FCC0 is used, the lowest bit
    // only FCC0 is 1
    @Test
    void bc1fNotTaken() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, 0b00000001);
        simulate("bc1f", 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // cc | FCCR in binary
    @ParameterizedTest(name = "[cc={0}, fccr={1}]")
    @CsvSource(delimiter = '|', value = {
            "0 | 11111110", // smallest cc: only FCC0 is 0
            "7 | 01111111"  // largest cc: only FCC7 is 0
    })
    void bc1fNamedConditionCodeTaken(int cc, String fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("bc1f", cc, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // cc | FCCR in binary
    @ParameterizedTest(name = "[cc={0}, fccr={1}]")
    @CsvSource(delimiter = '|', value = {
            "0 | 00000001", // smallest cc: only FCC0 is 1
            "7 | 10000000"  // largest cc: only FCC7 is 1
    })
    void bc1fNamedConditionCodeNotTaken(int cc, String fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("bc1f", cc, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // without a condition code FCC0 is used, the lowest bit
    // only FCC0 is 1
    @Test
    void bc1tTaken() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, 0b00000001);
        simulate("bc1t", 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // without a condition code FCC0 is used, the lowest bit
    // only FCC0 is 0
    @Test
    void bc1tNotTaken() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, 0b11111110);
        simulate("bc1t", 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // cc | FCCR in binary
    @ParameterizedTest(name = "[cc={0}, fccr={1}]")
    @CsvSource(delimiter = '|', value = {
            "0 | 00000001", // smallest cc: only FCC0 is 1
            "7 | 10000000"  // largest cc: only FCC7 is 1
    })
    void bc1tNamedConditionCodeTaken(int cc, String fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("bc1t", cc, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // cc | FCCR in binary
    @ParameterizedTest(name = "[cc={0}, fccr={1}]")
    @CsvSource(delimiter = '|', value = {
            "0 | 11111110", // smallest cc: only FCC0 is 0
            "7 | 01111111"  // largest cc: only FCC7 is 0
    })
    void bc1tNamedConditionCodeNotTaken(int cc, String fccr) throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("bc1t", cc, 2);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    // target | pc | instr_index
    @ParameterizedTest(name = "[target={0}, pc={1}, instrIndex={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x0040000c | 0x00400004 | 0x00100003", // an ordinary case
            "0x00000000 | 0x00400004 | 0x00000000", // smallest instr_index
            "0x0ffffffc | 0x00400004 | 0x03ffffff", // largest instr_index
            "0xf040000c | 0xf0400004 | 0x00100003"  // the upper 4 bits come from the pc
    })
    void j(@Bits int target, @Bits int pc, int instrIndex) throws Exception {
        cpu.setRegister(PC, pc);
        simulate("j", instrIndex);
        assertEquals(pc, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(target), cpu.getBranchTarget());
    }

    @Test
    void jWithoutDelayedBranching() throws Exception {
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, false);
        cpu.setRegister(PC, 0x00400004);
        simulate("j", 0x00100003);
        assertEquals(0x0040000c, cpu.getRegister(PC));
        assertEquals(OptionalInt.empty(), cpu.getBranchTarget());
    }

    @Test
    void jDoesNotLink() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("j", 0x00100003);
        assertEquals(0xDEAD_BEEF, cpu.getRegister($ra));
    }

    // target | pc | instr_index
    @ParameterizedTest(name = "[target={0}, pc={1}, instrIndex={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x0040000c | 0x00400004 | 0x00100003", // an ordinary case
            "0x00000000 | 0x00400004 | 0x00000000", // smallest instr_index
            "0x0ffffffc | 0x00400004 | 0x03ffffff", // largest instr_index
            "0xf040000c | 0xf0400004 | 0x00100003"  // the upper 4 bits come from the pc
    })
    void jal(@Bits int target, @Bits int pc, int instrIndex) throws Exception {
        cpu.setRegister(PC, pc);
        simulate("jal", instrIndex);
        assertEquals(pc, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(target), cpu.getBranchTarget());
    }

    // the return address is behind the delay slot
    @Test
    void jalLinks() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("jal", 0x00100003);
        assertEquals(0x00400008, cpu.getRegister($ra));
    }

    @Test
    void jr() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0x0040000c);
        simulate("jr", $t1.number);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    @Test
    void jrDoesNotLink() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0x0040000c);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("jr", $t1.number);
        assertEquals(0xDEAD_BEEF, cpu.getRegister($ra));
    }

    @Test
    void jalr() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t2, 0x0040000c);
        simulate("jalr", $t1.number, $t2.number);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // the return address is behind the delay slot
    @Test
    void jalrLinksInTheNamedRegister() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x0040000c);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("jalr", $t1.number, $t2.number);
        assertEquals(0x00400008, cpu.getRegister($t1));
        assertEquals(0xDEAD_BEEF, cpu.getRegister($ra));
    }

    @Test
    void jalrWithImpliedRa() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0x0040000c);
        simulate("jalr", $t1.number);
        assertEquals(0x00400004, cpu.getRegister(PC));
        assertEquals(OptionalInt.of(0x0040000c), cpu.getBranchTarget());
    }

    // the return address is behind the delay slot
    @Test
    void jalrWithImpliedRaLinks() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        cpu.setRegister($t1, 0x0040000c);
        cpu.setRegister($ra, 0xDEAD_BEEF);
        simulate("jalr", $t1.number);
        assertEquals(0x00400008, cpu.getRegister($ra));
    }
}