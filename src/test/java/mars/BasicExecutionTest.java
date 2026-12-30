package mars;

import mars.assembler.TokenList;
import mars.assembler.TokenTypes;
import mars.mips.instructions.BasicInstruction;
import mars.mips.instructions.Instruction;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Cp0.BADVADDR;
import static mars.util.Cpu.Cp0.CAUSE;
import static mars.util.Cpu.Cp0.EPC;
import static mars.util.Cpu.Cp0.STATUS;
import static mars.util.Cpu.Fcr.FCCR;
import static mars.util.Cpu.Fpr.$f0;
import static mars.util.Cpu.Fpr.$f1;
import static mars.util.Cpu.Fpr.$f2;
import static mars.util.Cpu.Fpr.$f3;
import static mars.util.Cpu.Fpr.$f4;
import static mars.util.Cpu.Fpr.$f5;
import static mars.util.Cpu.Fpr.$f6;
import static mars.util.Cpu.Fpr.$f7;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.Cpu.Gpr.$v0;
import static mars.util.Cpu.Gpr.$zero;
import static mars.util.Cpu.Special.HI;
import static mars.util.Cpu.Special.LO;
import static mars.util.Cpu.Special.PC;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Real instructions without a delay slot: result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction: destination first, then the sources.
 * Values the instruction does not name, such as hi and lo of mult, come after them.
 * The destination is 0xDEAD_BEEF before: this value in a failure means that the instruction did not write its result.
 * Expected values: MIPS32 specification, checked with qemu-mips, not MARS.
 */
class BasicExecutionTest {

    // Cause register: ExcCode (bits 6..2) and two bits that are always 0; all higher bits are 0 here
    private static final int CAUSE_BREAKPOINT = 0b01001_00; // Bp, 9
    private static final int CAUSE_LOAD_ADDRESS = 0b00100_00;  // AdEL, 4
    private static final int CAUSE_STORE_ADDRESS = 0b00101_00; // AdES, 5
    private static final int CAUSE_SYSCALL = 0b01000_00;    // Sys, 8
    private static final int CAUSE_OVERFLOW = 0b01100_00;   // Ov, 12
    private static final int CAUSE_TRAP = 0b01101_00;       // Tr, 13

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        Globals.memory.clear();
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

    // some instructions have two forms, e.g. movf with and without a condition code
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
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("add", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // value1 | value2
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "2147483647  | 1", // first result beyond the largest
            "-2147483648 | -2147483648", // both smallest: the sum is cut to 0
            "-2147483648 | -1" // first result below the smallest
    })
    void addOverflow(int value1, int value2) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        assertThrows(ProcessingException.class, () -> simulate("add", $t1.number, $t2.number, $t3.number));
        assertEquals(CAUSE_OVERFLOW, cpu.getRegister(CAUSE));
        assertEquals(0xDEAD_BEEF, cpu.getRegister($t1));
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
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("addu", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // $zero is always 0
    @Test
    void resultInZeroIsDiscarded() throws Exception {
        cpu.setRegister($t2, 5);
        cpu.setRegister($t3, 7);
        simulate("addu", $zero.number, $t2.number, $t3.number);
        assertEquals(0, cpu.getRegister($zero));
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
            "0           | 0           | 0",           // smallest difference that is not negative
            "2147483647  | -1          | -2147483648" // both negative, positive difference
    })
    void sub(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("sub", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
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
        assertThrows(ProcessingException.class, () -> simulate("sub", $t1.number, $t2.number, $t3.number));
        assertEquals(CAUSE_OVERFLOW, cpu.getRegister(CAUSE));
        assertEquals(0xDEAD_BEEF, cpu.getRegister($t1));
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "-2          | 5           | 7", // an ordinary case
            "2147483647  | -2147483648 | 1", // no overflow where sub has one
            "-2147483648 | 2147483647  | -1" // the same at the other end
    })
    void subu(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("subu", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | value1 | value2
    @ParameterizedTest(name = "[result={0}  <-  value1={1}, value2={2}]")
    @CsvSource(delimiter = '|', value = {
            "-42 | 6          | -7",   // an ordinary case with a sign
            "-2  | 2147483647 | 2",    // the sign of the low 32 bits is not the sign of the product
            "0   | 65536      | 65536" // first power of 2 beyond the low 32 bits
    })
    void mul(int result, int value1, int value2) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("mul", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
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
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("addi", $t1.number, $t2.number, immediate);
        assertEquals(result, cpu.getRegister($t1));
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
        assertThrows(ProcessingException.class, () -> simulate("addi", $t1.number, $t2.number, immediate));
        assertEquals(CAUSE_OVERFLOW, cpu.getRegister(CAUSE));
        assertEquals(0xDEAD_BEEF, cpu.getRegister($t1));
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
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("addiu", $t1.number, $t2.number, immediate);
        assertEquals(result, cpu.getRegister($t1));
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
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("slt", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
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
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value1);
        cpu.setRegister($t3, value2);
        simulate("sltu", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | value | condition
    @ParameterizedTest(name = "[result={0}  <-  value={1}, condition={2}]")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 7 | 0",          // 0: not moved
            "7          | 7 | 1",          // lowest bit: moved
            "7          | 7 | -2147483648" // only the highest bit: moved
    })
    void movn(long result, int value, int condition) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, condition);
        simulate("movn", $t1.number, $t2.number, $t3.number);
        assertEquals((int) result, cpu.getRegister($t1));
    }

    // result | value | condition
    @ParameterizedTest(name = "[result={0}  <-  value={1}, condition={2}]")
    @CsvSource(delimiter = '|', value = {
            "7          | 7 | 0",          // 0: moved
            "0xDEADBEEF | 7 | 1",          // lowest bit: not moved
            "0xDEADBEEF | 7 | -2147483648" // only the highest bit: not moved
    })
    void movz(long result, int value, int condition) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, condition);
        simulate("movz", $t1.number, $t2.number, $t3.number);
        assertEquals((int) result, cpu.getRegister($t1));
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
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("slti", $t1.number, $t2.number, immediate);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | value | immediate
    @ParameterizedTest(name = "[result={0}  <-  value={1}, immediate={2}]")
    @CsvSource(delimiter = '|', value = {
            "1 | 5     | 6",  // smaller
            "0 | 0     | 0",  // equal
            "0 | 6     | 5",  // greater
            "0 | -1    | 0",  // signs differ: -1 is smaller if signed, greater if unsigned
            "1 | 0     | -1", // the same the other way round
            "1 | -2    | -1", // both negative
            "1 | 65536 | -1"  // extended with its sign, -1 is the largest value; with zeros it would be 65535
    })
    void sltiu(int result, int value, int immediate) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        simulate("sltiu", $t1.number, $t2.number, immediate);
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
        cpu.setRegister(HI, 0xDEAD_BEEF);
        cpu.setRegister(LO, 0xDEAD_BEEF);
        simulate("mult", $t1.number, $t2.number);
        assertEquals(hi, cpu.getRegister(HI));
        assertEquals(lo, cpu.getRegister(LO));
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
        cpu.setRegister(HI, 0xDEAD_BEEF);
        cpu.setRegister(LO, 0xDEAD_BEEF);
        simulate("multu", $t1.number, $t2.number);
        assertEquals(hi, cpu.getRegister(HI));
        assertEquals(lo, cpu.getRegister(LO));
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
        cpu.setRegister(HI, 0xDEAD_BEEF);
        cpu.setRegister(LO, 0xDEAD_BEEF);
        simulate("div", $t1.number, $t2.number);
        assertEquals(hi, cpu.getRegister(HI));
        assertEquals(lo, cpu.getRegister(LO));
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
        cpu.setRegister(HI, 0xDEAD_BEEF);
        cpu.setRegister(LO, 0xDEAD_BEEF);
        simulate("divu", $t1.number, $t2.number);
        assertEquals(hi, cpu.getRegister(HI));
        assertEquals(lo, cpu.getRegister(LO));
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
        assertEquals(hi, cpu.getRegister(HI));
        assertEquals(lo, cpu.getRegister(LO));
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
        assertEquals(hi, cpu.getRegister(HI));
        assertEquals(lo, cpu.getRegister(LO));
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
        assertEquals(hi, cpu.getRegister(HI));
        assertEquals(lo, cpu.getRegister(LO));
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
        assertEquals(hi, cpu.getRegister(HI));
        assertEquals(lo, cpu.getRegister(LO));
    }

    @Test
    void mthi() throws Exception {
        cpu.setRegister($t1, 9);
        cpu.setRegister(HI, 11);
        cpu.setRegister(LO, 22);
        simulate("mthi", $t1.number);
        assertEquals(9, cpu.getRegister(HI));
        assertEquals(22, cpu.getRegister(LO));
    }

    @Test
    void mtlo() throws Exception {
        cpu.setRegister($t1, 9);
        cpu.setRegister(HI, 11);
        cpu.setRegister(LO, 22);
        simulate("mtlo", $t1.number);
        assertEquals(11, cpu.getRegister(HI));
        assertEquals(9, cpu.getRegister(LO));
    }

    @Test
    void mfhi() throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister(HI, 11);
        cpu.setRegister(LO, 22);
        simulate("mfhi", $t1.number);
        assertEquals(11, cpu.getRegister($t1));
    }

    @Test
    void mflo() throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister(HI, 11);
        cpu.setRegister(LO, 22);
        simulate("mflo", $t1.number);
        assertEquals(22, cpu.getRegister($t1));
    }

    // equal
    @Test
    void teqTraps() throws Exception {
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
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
        assertThrows(ProcessingException.class, () -> simulate("tne", $t1.number, $t2.number));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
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
        assertThrows(ProcessingException.class, () -> simulate("tge", $t1.number, $t2.number));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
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
        assertThrows(ProcessingException.class, () -> simulate("tgeu", $t1.number, $t2.number));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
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
        assertThrows(ProcessingException.class, () -> simulate("tlt", $t1.number, $t2.number));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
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
        assertThrows(ProcessingException.class, () -> simulate("tltu", $t1.number, $t2.number));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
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
            "5  | 5", // equal
            "-1 | -1" // extended with its sign, -1 is equal to -1
    })
    void teqiTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertThrows(ProcessingException.class, () -> simulate("teqi", $t1.number, immediate));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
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
        assertThrows(ProcessingException.class, () -> simulate("tnei", $t1.number, immediate));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5  | 5", // equal
            "-1 | -1" // extended with its sign, -1 is equal to -1
    })
    void tneiDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tnei", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0 | 0", // equal
            "6 | 5", // greater
            "0 | -1" // the same the other way round
    })
    void tgeiTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertThrows(ProcessingException.class, () -> simulate("tgei", $t1.number, immediate));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5  | 6", // smaller
            "-1 | 0", // signs differ: -1 is smaller if signed, greater if unsigned
            "-2 | -1" // both negative
    })
    void tgeiDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tgei", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0  | 0", // equal
            "6  | 5", // greater
            "-1 | 0"  // signs differ: -1 is smaller if signed, greater if unsigned
    })
    void tgeiuTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertThrows(ProcessingException.class, () -> simulate("tgeiu", $t1.number, immediate));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5     | 6",  // smaller
            "0     | -1", // the same the other way round
            "-2    | -1", // both negative
            "65536 | -1"  // extended with its sign, -1 is the largest value; with zeros it would be 65535
    })
    void tgeiuDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tgeiu", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5  | 6", // smaller
            "-1 | 0", // signs differ: -1 is smaller if signed, greater if unsigned
            "-2 | -1" // both negative
    })
    void tltiTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertThrows(ProcessingException.class, () -> simulate("tlti", $t1.number, immediate));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0 | 0", // equal
            "6 | 5", // greater
            "0 | -1" // the same the other way round
    })
    void tltiDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tlti", $t1.number, immediate));
    }

    // value compared with the immediate
    // value | immediate
    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "5     | 6",  // smaller
            "0     | -1", // the same the other way round
            "-2    | -1", // both negative
            "65536 | -1"  // extended with its sign, -1 is the largest value; with zeros it would be 65535
    })
    void tltiuTraps(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertThrows(ProcessingException.class, () -> simulate("tltiu", $t1.number, immediate));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
    }

    @ParameterizedTest(name = "[value={0}, immediate={1}]")
    @CsvSource(delimiter = '|', value = {
            "0  | 0", // equal
            "6  | 5", // greater
            "-1 | 0"  // signs differ: -1 is smaller if signed, greater if unsigned
    })
    void tltiuDoesNotTrap(int value, int immediate) throws Exception {
        cpu.setRegister($t1, value);
        assertDoesNotThrow(() -> simulate("tltiu", $t1.number, immediate));
    }

    @Test
    void breakRaisesAnException() {
        assertThrows(ProcessingException.class, () -> simulate("break"));
        assertEquals(CAUSE_BREAKPOINT, cpu.getRegister(CAUSE));
    }

    @Test
    void breakWithACodeRaisesAnException() {
        assertThrows(ProcessingException.class, () -> simulate("break", 100));
        assertEquals(CAUSE_BREAKPOINT, cpu.getRegister(CAUSE));
    }

    // MARS executes the services itself; there is none with the number 0
    @Test
    void syscallOfAnUnknownServiceRaisesAnException() {
        cpu.setRegister($v0, 0);
        assertThrows(ProcessingException.class, () -> simulate("syscall"));
        assertEquals(CAUSE_SYSCALL, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "1    | 0x10010004", // smallest byte
            "127  | 0x10010005", // largest positive byte
            "-128 | 0x10010006", // first byte with the sign bit
            "-1   | 0x10010007"  // all bits set
    })
    void lb(int result, int address) throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, address + 100);
        simulate("lb", $t1.number, -100, $t2.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void lbFromAKernelAddress() {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lb", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
        assertEquals(0xDEAD_BEEF, cpu.getRegister($t1));
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "1   | 0x10010004", // smallest byte
            "127 | 0x10010005", // largest positive byte
            "128 | 0x10010006", // first byte with the sign bit
            "255 | 0x10010007"  // all bits set
    })
    void lbu(int result, int address) throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, address + 100);
        simulate("lbu", $t1.number, -100, $t2.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void lbuFromAKernelAddress() {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lbu", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
        assertEquals(0xDEAD_BEEF, cpu.getRegister($t1));
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "32513 | 0x10010004", // lower half, without the sign bit
            "-128  | 0x10010006"  // upper half, with the sign bit
    })
    void lh(int result, int address) throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, address + 100);
        simulate("lh", $t1.number, -100, $t2.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // address
    // only bit 0 set
    @Test
    void lhFromAMisalignedAddress() throws Exception {
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lh", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "32513 | 0x10010004", // lower half, without the sign bit
            "65408 | 0x10010006"  // upper half, with the sign bit
    })
    void lhu(int result, int address) throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, address + 100);
        simulate("lhu", $t1.number, -100, $t2.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // address
    // only bit 0 set
    @Test
    void lhuFromAMisalignedAddress() throws Exception {
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lhu", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    @Test
    void lw() throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("lw", $t1.number, -100, $t2.number);
        assertEquals(-8356095, cpu.getRegister($t1));
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void lwFromAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        assertThrows(ProcessingException.class, () -> simulate("lw", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    @Test
    void ll() throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("ll", $t1.number, -100, $t2.number);
        assertEquals(-8356095, cpu.getRegister($t1));
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void llFromAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        assertThrows(ProcessingException.class, () -> simulate("ll", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
    }

    // $t1 is 0x55667788 before, each position in the word
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x44667788 | 0x10010004", // only the highest byte is loaded
            "0x33447788 | 0x10010005", // two bytes
            "0x22334488 | 0x10010006", // three bytes
            "0x11223344 | 0x10010007"  // the whole word
    })
    void lwl(int result, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667788);
        cpu.setRegister($t2, address + 100);
        simulate("lwl", $t1.number, -100, $t2.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void lwlFromAKernelAddress() {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lwl", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
        assertEquals(0xDEAD_BEEF, cpu.getRegister($t1));
    }

    // $t1 is 0x55667788 before, each position in the word
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x11223344 | 0x10010004", // the whole word
            "0x55112233 | 0x10010005", // three bytes
            "0x55661122 | 0x10010006", // two bytes
            "0x55667711 | 0x10010007"  // only the lowest byte is loaded
    })
    void lwr(int result, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667788);
        cpu.setRegister($t2, address + 100);
        simulate("lwr", $t1.number, -100, $t2.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void lwrFromAKernelAddress() {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lwr", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
        assertEquals(0xDEAD_BEEF, cpu.getRegister($t1));
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    // word | address
    @ParameterizedTest(name = "[address={1}]  ->  {0}")
    @CsvSource(delimiter = '|', value = {
            "0x11223378 | 0x10010004", // byte 0
            "0x11227844 | 0x10010005", // byte 1
            "0x11783344 | 0x10010006", // byte 2
            "0x78223344 | 0x10010007"  // byte 3
    })
    void sb(int word, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, address + 100);
        simulate("sb", $t1.number, -100, $t2.number);
        assertEquals(word, Globals.memory.getWord(0x10010004));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void sbToAKernelAddress() {
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sb", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    // word | address
    @ParameterizedTest(name = "[address={1}]  ->  {0}")
    @CsvSource(delimiter = '|', value = {
            "0x11227778 | 0x10010004", // lower half
            "0x77783344 | 0x10010006"  // upper half
    })
    void sh(int word, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, address + 100);
        simulate("sh", $t1.number, -100, $t2.number);
        assertEquals(word, Globals.memory.getWord(0x10010004));
    }

    // address
    // only bit 0 set
    @Test
    void shToAMisalignedAddress() throws Exception {
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sh", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    @Test
    void sw() throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("sw", $t1.number, -100, $t2.number);
        assertEquals(0x55667778, Globals.memory.getWord(0x10010004));
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void swToAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        assertThrows(ProcessingException.class, () -> simulate("sw", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    @Test
    void sc() throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("sc", $t1.number, -100, $t2.number);
        assertEquals(0x55667778, Globals.memory.getWord(0x10010004));
    }

    // MARS has only one processor, so nothing can come between ll and sc
    @Test
    void scReportsSuccess() throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("sc", $t1.number, -100, $t2.number);
        assertEquals(1, cpu.getRegister($t1));
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void scToAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        assertThrows(ProcessingException.class, () -> simulate("sc", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    // word | address
    @ParameterizedTest(name = "[address={1}]  ->  {0}")
    @CsvSource(delimiter = '|', value = {
            "0x11223355 | 0x10010004", // only the highest byte of the register
            "0x11225566 | 0x10010005", // two bytes
            "0x11556677 | 0x10010006", // three bytes
            "0x55667778 | 0x10010007"  // the whole register
    })
    void swl(int word, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, address + 100);
        simulate("swl", $t1.number, -100, $t2.number);
        assertEquals(word, Globals.memory.getWord(0x10010004));
    }

    // only one byte is stored, three more would reach the word below
    @Test
    void swlLeavesTheWordBelowUnchanged() throws Exception {
        Globals.memory.setWord(0x10010000, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("swl", $t1.number, -100, $t2.number);
        assertEquals(0x11223344, Globals.memory.getWord(0x10010000));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void swlToAKernelAddress() {
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("swl", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    // word | address
    @ParameterizedTest(name = "[address={1}]  ->  {0}")
    @CsvSource(delimiter = '|', value = {
            "0x55667778 | 0x10010004", // the whole register
            "0x66777844 | 0x10010005", // three bytes
            "0x77783344 | 0x10010006", // two bytes
            "0x78223344 | 0x10010007"  // only the lowest byte of the register
    })
    void swr(int word, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, address + 100);
        simulate("swr", $t1.number, -100, $t2.number);
        assertEquals(word, Globals.memory.getWord(0x10010004));
    }

    // only one byte is stored, three more would reach the word above
    @Test
    void swrLeavesTheWordAboveUnchanged() throws Exception {
        Globals.memory.setWord(0x10010008, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010007 + 100);
        simulate("swr", $t1.number, -100, $t2.number);
        assertEquals(0x11223344, Globals.memory.getWord(0x10010008));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void swrToAKernelAddress() {
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("swr", $t1.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void lwc1FromAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        assertThrows(ProcessingException.class, () -> simulate("lwc1", $f1.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the bits are not changed: as a float this value is a signaling NaN
    @Test
    void lwc1() throws Exception {
        Globals.memory.setWord(0x10010000, 0x7f800001);
        cpu.setRegister($t2, 0x10010000 + 100);
        simulate("lwc1", $f1.number, -100, $t2.number);
        assertEquals(0x7f800001, cpu.getRegister($f1));
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002", // only bit 1 set
            "0x10010004"  // only bit 2 set: aligned for a word, not for a doubleword
    })
    void ldc1FromAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        assertThrows(ProcessingException.class, () -> simulate("ldc1", $f2.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the register with the even number gets the low word (little endian)
    @Test
    void ldc1() throws Exception {
        Globals.memory.setWord(0x10010000, 0x11223344);
        Globals.memory.setWord(0x10010004, 0x55667788);
        cpu.setRegister($t2, 0x10010000 + 100);
        simulate("ldc1", $f2.number, -100, $t2.number);
        assertEquals(0x11223344, cpu.getRegister($f2));
        assertEquals(0x55667788, cpu.getRegister($f3));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void ldc1FromAKernelAddress() {
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("ldc1", $f2.number, -100, $t2.number));
        assertEquals(CAUSE_LOAD_ADDRESS, cpu.getRegister(CAUSE));
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void swc1ToAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        assertThrows(ProcessingException.class, () -> simulate("swc1", $f1.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the bits are not changed: as a float this value is a signaling NaN
    @Test
    void swc1() throws Exception {
        cpu.setRegister($f1, 0x7f800001);
        cpu.setRegister($t2, 0x10010000 + 100);
        simulate("swc1", $f1.number, -100, $t2.number);
        assertEquals(0x7f800001, Globals.memory.getWord(0x10010000));
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002", // only bit 1 set
            "0x10010004"  // only bit 2 set: aligned for a word, not for a doubleword
    })
    void sdc1ToAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        assertThrows(ProcessingException.class, () -> simulate("sdc1", $f2.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    // the low word is in the register with the even number (little endian)
    @Test
    void sdc1() throws Exception {
        cpu.setRegister($f2, 0x11223344);
        cpu.setRegister($f3, 0x55667788);
        cpu.setRegister($t2, 0x10010000 + 100);
        simulate("sdc1", $f2.number, -100, $t2.number);
        assertEquals(0x11223344, Globals.memory.getWord(0x10010000));
        assertEquals(0x55667788, Globals.memory.getWord(0x10010004));
    }

    // 0x80000000 is the first address of the kernel, the program runs in user mode
    @Test
    void sdc1ToAKernelAddress() {
        cpu.setRegister($t2, 0x80000000 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sdc1", $f2.number, -100, $t2.number));
        assertEquals(CAUSE_STORE_ADDRESS, cpu.getRegister(CAUSE));
    }

    @Test
    void mfc0() throws Exception {
        cpu.setRegister(BADVADDR, 0x12345678);
        simulate("mfc0", $t1.number, BADVADDR.number);
        assertEquals(0x12345678, cpu.getRegister($t1));
    }

    @Test
    void mtc0() throws Exception {
        cpu.setRegister($t1, 0x12345678);
        simulate("mtc0", $t1.number, BADVADDR.number);
        assertEquals(0x12345678, cpu.getRegister(BADVADDR));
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
    void add_s(long result, long value1, long value2) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value1);
        cpu.setRegister($f3, (int) value2);
        simulate("add.s", $f0.number, $f1.number, $f3.number);
        assertEquals((int) result, cpu.getRegister($f0));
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
    void sub_s(long result, long value1, long value2) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value1);
        cpu.setRegister($f3, (int) value2);
        simulate("sub.s", $f0.number, $f1.number, $f3.number);
        assertEquals((int) result, cpu.getRegister($f0));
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
    void mul_s(long result, long value1, long value2) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value1);
        cpu.setRegister($f3, (int) value2);
        simulate("mul.s", $f0.number, $f1.number, $f3.number);
        assertEquals((int) result, cpu.getRegister($f0));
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
    void div_s(long result, long value1, long value2) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value1);
        cpu.setRegister($f3, (int) value2);
        simulate("div.s", $f0.number, $f1.number, $f3.number);
        assertEquals((int) result, cpu.getRegister($f0));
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
    void add_d(long resultHigh, long resultLow, long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, (int) value1High);
        cpu.setRegister($f4, (int) value1Low);
        cpu.setRegister($f7, (int) value2High);
        cpu.setRegister($f6, (int) value2Low);
        simulate("add.d", $f2.number, $f4.number, $f6.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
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
    void sub_d(long resultHigh, long resultLow, long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, (int) value1High);
        cpu.setRegister($f4, (int) value1Low);
        cpu.setRegister($f7, (int) value2High);
        cpu.setRegister($f6, (int) value2Low);
        simulate("sub.d", $f2.number, $f4.number, $f6.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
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
    void mul_d(long resultHigh, long resultLow, long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, (int) value1High);
        cpu.setRegister($f4, (int) value1Low);
        cpu.setRegister($f7, (int) value2High);
        cpu.setRegister($f6, (int) value2Low);
        simulate("mul.d", $f2.number, $f4.number, $f6.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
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
    void div_d(long resultHigh, long resultLow, long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, (int) value1High);
        cpu.setRegister($f4, (int) value1Low);
        cpu.setRegister($f7, (int) value2High);
        cpu.setRegister($f6, (int) value2Low);
        simulate("div.d", $f2.number, $f4.number, $f6.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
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
    void abs_s(long result, long value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("abs.s", $f0.number, $f1.number);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // result | value, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0xbfc00000 | 0x3fc00000", // 1.5 changes its sign
            "0x3fc00000 | 0xbfc00000", // -1.5 too
            "0x80000000 | 0x00000000"  // 0 too
    })
    void neg_s(long result, long value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("neg.s", $f0.number, $f1.number);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // result | value, the bits of the registers
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3fc00000 | 0x40100000", // 2.25: exact
            "0x3fb504f3 | 0x40000000", // 2: rounded
            "0x80000000 | 0x80000000"  // -0: the only negative value with a root
    })
    void sqrt_s(long result, long value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("sqrt.s", $f0.number, $f1.number);
        assertEquals((int) result, cpu.getRegister($f0));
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
    void abs_d(long resultHigh, long resultLow, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, (int) valueHigh);
        cpu.setRegister($f4, (int) valueLow);
        simulate("abs.d", $f2.number, $f4.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | valueHigh | valueLow, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0xbff80000 | 0x00000000 | 0x3ff80000 | 0x00000000", // 1.5 changes its sign
            "0x3ff80000 | 0x00000000 | 0xbff80000 | 0x00000000", // -1.5 too
            "0x80000000 | 0x00000000 | 0x00000000 | 0x00000000"  // 0 too
    })
    void neg_d(long resultHigh, long resultLow, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, (int) valueHigh);
        cpu.setRegister($f4, (int) valueLow);
        simulate("neg.d", $f2.number, $f4.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | valueHigh | valueLow, the bits of the registers
    @ParameterizedTest(name = "[result={0},{1}  <-  value={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff80000 | 0x00000000 | 0x40020000 | 0x00000000", // 2.25: exact
            "0x3ff6a09e | 0x667f3bcd | 0x40000000 | 0x00000000", // 2: rounded
            "0x3fd43d13 | 0x6248490f | 0x3fb99999 | 0x9999999a", // 0.1: the low word counts
            "0x80000000 | 0x00000000 | 0x80000000 | 0x00000000"  // -0: the only negative value with a root
    })
    void sqrt_d(long resultHigh, long resultLow, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, (int) valueHigh);
        cpu.setRegister($f4, (int) valueLow);
        // the simulation code reads a third operand, which sqrt.d does not have
        instruction("sqrt.d", 2).getSimulationCode().simulate(new StatementWithOperands($f2.number, $f4.number, 0));
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // an invalid operation creates the quiet NaN 0x7ff7ffffffffffff
    @Disabled("MARS creates the NaN of Java, 0x7ff8000000000000, which is a signaling NaN on MIPS")
    @Test
    void sqrt_dNewNaNKnownDefect() throws Exception {
        cpu.setRegister($f5, 0xbff00000); // -1
        cpu.setRegister($f4, 0);
        // the simulation code reads a third operand, which sqrt.d does not have
        instruction("sqrt.d", 2).getSimulationCode().simulate(new StatementWithOperands($f2.number, $f4.number, 0));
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

    // the result of an invalid operation is 2147483647
    // result | bits of value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "3           | 0x40100000", // 2.25: below one half
            "3           | 0x40200000", // 2.5: the even neighbour is below
            "4           | 0x40600000", // 3.5: the even neighbour is above
            "3           | 0x40300000", // 2.75: above one half
            "-2          | 0xc0100000", // -2.25: negative, below one half
            "-2          | 0xc0300000", // -2.75: negative, above one half
            "2147483647  | 0x4f000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xcf000000", // smallest word
            "2147483647  | 0xcf000001", // next single below the smallest word
            "2147483647  | 0x7fbfffff"  // NaN
    })
    void ceil_w_s(int result, long value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("ceil.w.s", $f0.number, $f1.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // the result of an invalid operation is 2147483647
    // result | bits of value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "2           | 0x40100000", // 2.25: below one half
            "2           | 0x40200000", // 2.5: the even neighbour is below
            "3           | 0x40600000", // 3.5: the even neighbour is above
            "2           | 0x40300000", // 2.75: above one half
            "-3          | 0xc0100000", // -2.25: negative, below one half
            "-3          | 0xc0300000", // -2.75: negative, above one half
            "2147483647  | 0x4f000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xcf000000", // smallest word
            "2147483647  | 0xcf000001", // next single below the smallest word
            "2147483647  | 0x7fbfffff"  // NaN
    })
    void floor_w_s(int result, long value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("floor.w.s", $f0.number, $f1.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // the result of an invalid operation is 2147483647
    // result | bits of value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "2           | 0x40100000", // 2.25: below one half
            "2           | 0x40200000", // 2.5: the even neighbour is below
            "4           | 0x40600000", // 3.5: the even neighbour is above
            "3           | 0x40300000", // 2.75: above one half
            "-2          | 0xc0100000", // -2.25: negative, below one half
            "-3          | 0xc0300000", // -2.75: negative, above one half
            "-2          | 0xc0200000", // -2.5: negative, the even neighbour is above
            "-4          | 0xc0600000", // -3.5: negative, the even neighbour is below
            "2147483647  | 0x4f000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xcf000000", // smallest word
            "2147483647  | 0xcf000001", // next single below the smallest word
            "2147483647  | 0x7fbfffff"  // NaN
    })
    void round_w_s(int result, long value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("round.w.s", $f0.number, $f1.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // the result of an invalid operation is 2147483647
    // result | bits of value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "2           | 0x40100000", // 2.25: below one half
            "2           | 0x40200000", // 2.5: the even neighbour is below
            "3           | 0x40600000", // 3.5: the even neighbour is above
            "2           | 0x40300000", // 2.75: above one half
            "-2          | 0xc0100000", // -2.25: negative, below one half
            "-2          | 0xc0300000", // -2.75: negative, above one half
            "2147483647  | 0x4f000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xcf000000", // smallest word
            "2147483647  | 0xcf000001", // next single below the smallest word
            "2147483647  | 0x7fbfffff"  // NaN
    })
    void trunc_w_s(int result, long value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("trunc.w.s", $f0.number, $f1.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // cvt.w rounds like round.w; the result of an invalid operation is 2147483647
    // result | bits of value
    @ParameterizedTest(name = "[result={0}  <-  value={1}]")
    @CsvSource(delimiter = '|', value = {
            "2           | 0x40100000", // 2.25: below one half
            "2           | 0x40200000", // 2.5: the even neighbour is below
            "4           | 0x40600000", // 3.5: the even neighbour is above
            "3           | 0x40300000", // 2.75: above one half
            "-2          | 0xc0100000", // -2.25: negative, below one half
            "-3          | 0xc0300000", // -2.75: negative, above one half
            "2147483647  | 0x4f000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xcf000000", // smallest word
            "2147483647  | 0xcf000001", // next single below the smallest word
            "2147483647  | 0x7fbfffff"  // NaN
    })
    void cvt_w_s(int result, long value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("cvt.w.s", $f0.number, $f1.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // the result of an invalid operation is 2147483647
    // result | bits of valueHigh | bits of valueLow
    @ParameterizedTest(name = "[result={0}  <-  value={1},{2}]")
    @CsvSource(delimiter = '|', value = {
            "3           | 0x40020000 | 0x00000000", // 2.25: below one half
            "3           | 0x40040000 | 0x00000000", // 2.5: the even neighbour is below
            "4           | 0x400c0000 | 0x00000000", // 3.5: the even neighbour is above
            "3           | 0x40060000 | 0x00000000", // 2.75: above one half
            "-2          | 0xc0020000 | 0x00000000", // -2.25: negative, below one half
            "-2          | 0xc0060000 | 0x00000000", // -2.75: negative, above one half
            "2147483647  | 0x41dfffff | 0xffc00000", // largest word
            "2147483647  | 0x41e00000 | 0x00000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xc1e00000 | 0x00000000", // smallest word
            "-2147483648 | 0xc1e00000 | 0x001fffff", // just above -2147483649: rounded up to the smallest word
            "2147483647  | 0xc1e00000 | 0x00200000", // below the smallest word
            "2147483647  | 0x7ff7ffff | 0xffffffff"  // NaN
    })
    void ceil_w_d(int result, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f1, 0xDEAD_BEEF);
        cpu.setRegister($f3, (int) valueHigh);
        cpu.setRegister($f2, (int) valueLow);
        simulate("ceil.w.d", $f1.number, $f2.number);
        assertEquals(result, cpu.getRegister($f1));
    }

    // the result of an invalid operation is 2147483647
    // result | bits of valueHigh | bits of valueLow
    @ParameterizedTest(name = "[result={0}  <-  value={1},{2}]")
    @CsvSource(delimiter = '|', value = {
            "2           | 0x40020000 | 0x00000000", // 2.25: below one half
            "2           | 0x40040000 | 0x00000000", // 2.5: the even neighbour is below
            "3           | 0x400c0000 | 0x00000000", // 3.5: the even neighbour is above
            "2           | 0x40060000 | 0x00000000", // 2.75: above one half
            "-3          | 0xc0020000 | 0x00000000", // -2.25: negative, below one half
            "-3          | 0xc0060000 | 0x00000000", // -2.75: negative, above one half
            "2147483647  | 0x41dfffff | 0xffc00000", // largest word
            "2147483647  | 0x41e00000 | 0x00000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xc1e00000 | 0x00000000", // smallest word
            "2147483647  | 0xc1e00000 | 0x00000001", // just below the smallest word: rounded down
            "2147483647  | 0xc1e00000 | 0x00200000", // below the smallest word
            "2147483647  | 0x7ff7ffff | 0xffffffff"  // NaN
    })
    void floor_w_d(int result, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f1, 0xDEAD_BEEF);
        cpu.setRegister($f3, (int) valueHigh);
        cpu.setRegister($f2, (int) valueLow);
        simulate("floor.w.d", $f1.number, $f2.number);
        assertEquals(result, cpu.getRegister($f1));
    }

    // the result of an invalid operation is 2147483647
    // result | bits of valueHigh | bits of valueLow
    @ParameterizedTest(name = "[result={0}  <-  value={1},{2}]")
    @CsvSource(delimiter = '|', value = {
            "2           | 0x40020000 | 0x00000000", // 2.25: below one half
            "2           | 0x40040000 | 0x00000000", // 2.5: the even neighbour is below
            "4           | 0x400c0000 | 0x00000000", // 3.5: the even neighbour is above
            "3           | 0x40060000 | 0x00000000", // 2.75: above one half
            "-2          | 0xc0020000 | 0x00000000", // -2.25: negative, below one half
            "-3          | 0xc0060000 | 0x00000000", // -2.75: negative, above one half
            "2147483647  | 0x41dfffff | 0xffc00000", // largest word
            "2147483647  | 0x41e00000 | 0x00000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xc1e00000 | 0x00000000", // smallest word
            "-2147483648 | 0xc1e00000 | 0x00100000", // -2147483648.5: the even neighbour is the smallest word
            "2147483647  | 0xc1e00000 | 0x00100001", // just below -2147483648.5: rounded down
            "2147483647  | 0xc1e00000 | 0x00200000", // below the smallest word
            "2147483647  | 0x7ff7ffff | 0xffffffff"  // NaN
    })
    void round_w_d(int result, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f1, 0xDEAD_BEEF);
        cpu.setRegister($f3, (int) valueHigh);
        cpu.setRegister($f2, (int) valueLow);
        simulate("round.w.d", $f1.number, $f2.number);
        assertEquals(result, cpu.getRegister($f1));
    }

    // the result of an invalid operation is 2147483647
    // result | bits of valueHigh | bits of valueLow
    @ParameterizedTest(name = "[result={0}  <-  value={1},{2}]")
    @CsvSource(delimiter = '|', value = {
            "2           | 0x40020000 | 0x00000000", // 2.25: below one half
            "2           | 0x40040000 | 0x00000000", // 2.5: the even neighbour is below
            "3           | 0x400c0000 | 0x00000000", // 3.5: the even neighbour is above
            "2           | 0x40060000 | 0x00000000", // 2.75: above one half
            "-2          | 0xc0020000 | 0x00000000", // -2.25: negative, below one half
            "-2          | 0xc0060000 | 0x00000000", // -2.75: negative, above one half
            "2147483647  | 0x41dfffff | 0xffc00000", // largest word
            "2147483647  | 0x41e00000 | 0x00000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xc1e00000 | 0x00000000", // smallest word
            "-2147483648 | 0xc1e00000 | 0x001fffff", // just above -2147483649: rounded towards 0 to the smallest word
            "2147483647  | 0xc1e00000 | 0x00200000", // below the smallest word
            "2147483647  | 0x7ff7ffff | 0xffffffff"  // NaN
    })
    void trunc_w_d(int result, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f1, 0xDEAD_BEEF);
        cpu.setRegister($f3, (int) valueHigh);
        cpu.setRegister($f2, (int) valueLow);
        simulate("trunc.w.d", $f1.number, $f2.number);
        assertEquals(result, cpu.getRegister($f1));
    }

    // cvt.w rounds like round.w; the result of an invalid operation is 2147483647
    // result | bits of valueHigh | bits of valueLow
    @ParameterizedTest(name = "[result={0}  <-  value={1},{2}]")
    @CsvSource(delimiter = '|', value = {
            "2           | 0x40020000 | 0x00000000", // 2.25: below one half
            "2           | 0x40040000 | 0x00000000", // 2.5: the even neighbour is below
            "4           | 0x400c0000 | 0x00000000", // 3.5: the even neighbour is above
            "3           | 0x40060000 | 0x00000000", // 2.75: above one half
            "-2          | 0xc0020000 | 0x00000000", // -2.25: negative, below one half
            "-3          | 0xc0060000 | 0x00000000", // -2.75: negative, above one half
            "2147483647  | 0x41dfffff | 0xffc00000", // largest word
            "2147483647  | 0x41e00000 | 0x00000000", // 2147483648: first value beyond the largest word
            "-2147483648 | 0xc1e00000 | 0x00000000", // smallest word
            "-2147483648 | 0xc1e00000 | 0x00100000", // -2147483648.5: the even neighbour is the smallest word
            "2147483647  | 0xc1e00000 | 0x00100001", // just below -2147483648.5: rounded down
            "2147483647  | 0xc1e00000 | 0x00200000", // below the smallest word
            "2147483647  | 0x7ff7ffff | 0xffffffff"  // NaN
    })
    void cvt_w_d(int result, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f1, 0xDEAD_BEEF);
        cpu.setRegister($f3, (int) valueHigh);
        cpu.setRegister($f2, (int) valueLow);
        simulate("cvt.w.d", $f1.number, $f2.number);
        assertEquals(result, cpu.getRegister($f1));
    }

    // bits of result | value
    @ParameterizedTest(name = "result={0}  <-  value={1}")
    @CsvSource(delimiter = '|', value = {
            "0xc0a00000 | -5",      // exact, with a sign
            "0x4b800000 | 16777217" // first word a single cannot represent
    })
    void cvt_s_w(long result, int value) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, value);
        simulate("cvt.s.w", $f0.number, $f1.number);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // bits of resultHigh | bits of resultLow | value
    @ParameterizedTest(name = "result={0},{1}  <-  value={2}")
    @CsvSource(delimiter = '|', value = {
            "0x41dfffff | 0xffc00000 | 2147483647", // largest word
            "0xc1e00000 | 0x00000000 | -2147483648" // smallest word
    })
    void cvt_d_w(long resultHigh, long resultLow, int value) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f1, value);
        simulate("cvt.d.w", $f2.number, $f1.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // bits of resultHigh | bits of resultLow | bits of value
    @ParameterizedTest(name = "result={0},{1}  <-  value={2}")
    @CsvSource(delimiter = '|', value = {
            "0xbff80000 | 0x00000000 | 0xbfc00000", // -1.5: exact, with a sign
            "0x3fb99999 | 0xa0000000 | 0x3dcccccd", // 0.1: keeps the error of the single
            "0x7ff00000 | 0x00000000 | 0x7f800000"  // infinity stays
    })
    void cvt_d_s(long resultHigh, long resultLow, long value) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f1, (int) value);
        simulate("cvt.d.s", $f2.number, $f1.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // bits of result | bits of valueHigh | bits of valueLow
    @ParameterizedTest(name = "result={0}  <-  value={1},{2}")
    @CsvSource(delimiter = '|', value = {
            "0xbfc00000 | 0xbff80000 | 0x00000000", // -1.5: exact, with a sign
            "0x3dcccccd | 0x3fb99999 | 0x9999999a", // 0.1: rounded
            "0x7f800000 | 0x7e37e43c | 0x8800759c"  // 1E300: too large, infinity
    })
    void cvt_s_d(long result, long valueHigh, long valueLow) throws Exception {
        cpu.setRegister($f1, 0xDEAD_BEEF);
        cpu.setRegister($f3, (int) valueHigh);
        cpu.setRegister($f2, (int) valueLow);
        simulate("cvt.s.d", $f1.number, $f2.number);
        assertEquals((int) result, cpu.getRegister($f1));
    }

    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3f800000 | 0x3f800000", // 1 and 1: equal
            "0x00000000 | 0x80000000"  // 0 and -0 are equal
    })
    void c_eq_sTrue(long value1, long value2) throws Exception {
        cpu.setRegister($f0, (int) value1);
        cpu.setRegister($f1, (int) value2);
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
    void c_eq_sFalse(long value1, long value2) throws Exception {
        cpu.setRegister($f0, (int) value1);
        cpu.setRegister($f1, (int) value2);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.eq.s", $f0.number, $f1.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // all registers are 0
    @Test
    void c_eq_sSetsOnlyTheNamedConditionCode() throws Exception {
        simulate("c.eq.s", 1, $f0.number, $f1.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // FCC1 is set before, so it has to be cleared
    // value1 | value2, the bits of the registers
    @ParameterizedTest(name = "[value1={0}, value2={1}]")
    @CsvSource(delimiter = '|', value = {
            "0x3f800000 | 0x40000000", // 1 and 2: smaller
            "0x40000000 | 0x3f800000", // 2 and 1: greater
            "0x7fbfffff | 0x3f800000"  // NaN is not comparable
    })
    void c_eq_sNamedConditionCodeFalse(long value1, long value2) throws Exception {
        cpu.setRegister($f0, (int) value1);
        cpu.setRegister($f1, (int) value2);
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
    void c_lt_sFalse(long value1, long value2) throws Exception {
        cpu.setRegister($f0, (int) value1);
        cpu.setRegister($f1, (int) value2);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.lt.s", $f0.number, $f1.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    @Test
    void c_lt_sClearsOnlyTheNamedConditionCode() throws Exception {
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
            "0x7fbfffff | 0x3f800000"  // NaN is not comparable
    })
    void c_lt_sNamedConditionCodeFalse(long value1, long value2) throws Exception {
        cpu.setRegister($f0, (int) value1);
        cpu.setRegister($f1, (int) value2);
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
    void c_le_sTrue(long value1, long value2) throws Exception {
        cpu.setRegister($f0, (int) value1);
        cpu.setRegister($f1, (int) value2);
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
    void c_le_sFalse(long value1, long value2) throws Exception {
        cpu.setRegister($f0, (int) value1);
        cpu.setRegister($f1, (int) value2);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.le.s", $f0.number, $f1.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // all registers are 0
    @Test
    void c_le_sSetsOnlyTheNamedConditionCode() throws Exception {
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
            "0x7fbfffff | 0x3f800000"  // NaN is not comparable
    })
    void c_le_sNamedConditionCodeFalse(long value1, long value2) throws Exception {
        cpu.setRegister($f0, (int) value1);
        cpu.setRegister($f1, (int) value2);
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
    void c_eq_dTrue(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
        simulate("c.eq.d", $f2.number, $f4.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // FCC0 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x3ff00000 | 0x00000000 | 0x40000000 | 0x00000000", // 1 and 2: smaller
            "0x40000000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 2 and 1: greater
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000001 | 0x3ff00000 | 0x00000002", // smaller, only in the low word
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_eq_dFalse(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.eq.d", $f2.number, $f4.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // all registers are 0
    @Test
    void c_eq_dSetsOnlyTheNamedConditionCode() throws Exception {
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
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000"  // NaN is not comparable
    })
    void c_eq_dNamedConditionCodeFalse(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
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
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_lt_dFalse(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.lt.d", $f2.number, $f4.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    @Test
    void c_lt_dClearsOnlyTheNamedConditionCode() throws Exception {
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
    void c_lt_dNamedConditionCodeTrue(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
        simulate("c.lt.d", 1, $f2.number, $f4.number);
        assertEquals(0b10, cpu.getRegister(FCCR));
    }

    // FCC1 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x40000000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 2 and 1: greater, only in the high word
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000"  // NaN is not comparable
    })
    void c_lt_dNamedConditionCodeFalse(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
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
    void c_le_dTrue(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
        simulate("c.le.d", $f2.number, $f4.number);
        assertEquals(0b1, cpu.getRegister(FCCR));
    }

    // FCC0 is set before, so it has to be cleared
    // value1High | value1Low | value2High | value2Low, the bits of the registers
    @ParameterizedTest(name = "[value1={0},{1}  value2={2},{3}]")
    @CsvSource(delimiter = '|', value = {
            "0x40000000 | 0x00000000 | 0x3ff00000 | 0x00000000", // 2 and 1: greater
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000", // NaN is not comparable
            "0x3ff00000 | 0x00000002 | 0x3ff00000 | 0x00000001", // greater, only in the low word
            "0x3ff00000 | 0x00000000 | 0x7ff7ffff | 0xffffffff"  // on both sides
    })
    void c_le_dFalse(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
        cpu.setRegister(FCCR, 0b1);
        simulate("c.le.d", $f2.number, $f4.number);
        assertEquals(0b0, cpu.getRegister(FCCR));
    }

    // all registers are 0
    @Test
    void c_le_dSetsOnlyTheNamedConditionCode() throws Exception {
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
            "0x7ff7ffff | 0xffffffff | 0x3ff00000 | 0x00000000"  // NaN is not comparable
    })
    void c_le_dNamedConditionCodeFalse(long value1High, long value1Low, long value2High, long value2Low) throws Exception {
        cpu.setRegister($f3, (int) value1High);
        cpu.setRegister($f2, (int) value1Low);
        cpu.setRegister($f5, (int) value2High);
        cpu.setRegister($f4, (int) value2Low);
        cpu.setRegister(FCCR, 0b11);
        simulate("c.le.d", 1, $f2.number, $f4.number);
        assertEquals(0b01, cpu.getRegister(FCCR));
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "7          | 00000010", // moved
            "0xDEADBEEF | 00000001"  // not moved
    })
    void movf(long result, String fccr) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf", $t1.number, $t2.number);
        assertEquals((int) result, cpu.getRegister($t1));
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "7          | 00000001", // moved
            "0xDEADBEEF | 00000010"  // not moved
    })
    void movfNamedConditionCode(long result, String fccr) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf", $t1.number, $t2.number, 1);
        assertEquals((int) result, cpu.getRegister($t1));
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 00000010", // not moved
            "7          | 00000001"  // moved
    })
    void movt(long result, String fccr) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt", $t1.number, $t2.number);
        assertEquals((int) result, cpu.getRegister($t1));
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 00000001", // not moved
            "7          | 00000010"  // moved
    })
    void movtNamedConditionCode(long result, String fccr) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt", $t1.number, $t2.number, 1);
        assertEquals((int) result, cpu.getRegister($t1));
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "7          | 00000010", // moved
            "0xDEADBEEF | 00000001"  // not moved
    })
    void movf_s(long result, String fccr) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.s", $f0.number, $f1.number);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "7          | 00000001", // moved
            "0xDEADBEEF | 00000010"  // not moved
    })
    void movf_sNamedConditionCode(long result, String fccr) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.s", $f0.number, $f1.number, 1);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 00000010", // not moved
            "7          | 00000001"  // moved
    })
    void movt_s(long result, String fccr) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.s", $f0.number, $f1.number);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 00000001", // not moved
            "7          | 00000010"  // moved
    })
    void movt_sNamedConditionCode(long result, String fccr) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.s", $f0.number, $f1.number, 1);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // resultHigh | resultLow | FCCR in binary
    @ParameterizedTest(name = "[FCCR={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "8          | 7          | 00000010", // moved
            "0xDEADBEEF | 0xDEADBEEF | 00000001"  // not moved
    })
    void movf_d(long resultHigh, long resultLow, String fccr) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.d", $f2.number, $f4.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | FCCR in binary
    @ParameterizedTest(name = "[FCCR={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "8          | 7          | 00000001", // moved
            "0xDEADBEEF | 0xDEADBEEF | 00000010"  // not moved
    })
    void movf_dNamedConditionCode(long resultHigh, long resultLow, String fccr) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.d", $f2.number, $f4.number, 1);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | FCCR in binary
    @ParameterizedTest(name = "[FCCR={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0xDEADBEEF | 00000010", // not moved
            "8          | 7          | 00000001"  // moved
    })
    void movt_d(long resultHigh, long resultLow, String fccr) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.d", $f2.number, $f4.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | FCCR in binary
    @ParameterizedTest(name = "[FCCR={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0xDEADBEEF | 00000001", // not moved
            "8          | 7          | 00000010"  // moved
    })
    void movt_dNamedConditionCode(long resultHigh, long resultLow, String fccr) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.d", $f2.number, $f4.number, 1);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // result | condition
    @ParameterizedTest(name = "[condition={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0",          // 0: not moved
            "7          | 1",          // lowest bit: moved
            "7          | -2147483648" // only the highest bit: moved
    })
    void movn_s(long result, int condition) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister($t3, condition);
        simulate("movn.s", $f0.number, $f1.number, $t3.number);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // result | condition
    @ParameterizedTest(name = "[condition={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "7          | 0",          // 0: moved
            "0xDEADBEEF | 1",          // lowest bit: not moved
            "0xDEADBEEF | -2147483648" // only the highest bit: not moved
    })
    void movz_s(long result, int condition) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister($t3, condition);
        simulate("movz.s", $f0.number, $f1.number, $t3.number);
        assertEquals((int) result, cpu.getRegister($f0));
    }

    // resultHigh | resultLow | condition
    @ParameterizedTest(name = "[condition={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0xDEADBEEF | 0",          // 0: not moved
            "8          | 7          | 1",          // lowest bit: moved
            "8          | 7          | -2147483648" // only the highest bit: moved
    })
    void movn_d(long resultHigh, long resultLow, int condition) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister($t3, condition);
        simulate("movn.d", $f2.number, $f4.number, $t3.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | condition
    @ParameterizedTest(name = "[condition={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "8          | 7          | 0",          // 0: moved
            "0xDEADBEEF | 0xDEADBEEF | 1",          // lowest bit: not moved
            "0xDEADBEEF | 0xDEADBEEF | -2147483648" // only the highest bit: not moved
    })
    void movz_d(long resultHigh, long resultLow, int condition) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister($t3, condition);
        simulate("movz.d", $f2.number, $f4.number, $t3.number);
        assertEquals((int) resultHigh, cpu.getRegister($f3));
        assertEquals((int) resultLow, cpu.getRegister($f2));
    }

    // A double is in a register with an even number and the next one. Odd numbers are UNPREDICTABLE in the MIPS32
    // specification (GNU as warns), MARS reports them as an error when the instruction is executed.

    // operator | operands, one of them is the odd register
    @ParameterizedTest(name = "{0}  {1}, {2}")
    @CsvSource(delimiter = '|', value = {
            "abs.d     | 3 | 4",
            "abs.d     | 2 | 5",
            "neg.d     | 3 | 4",
            "neg.d     | 2 | 5",
            "mov.d     | 3 | 4",
            "mov.d     | 2 | 5",
            "movf.d    | 3 | 4",
            "movf.d    | 2 | 5",
            "movt.d    | 3 | 4",
            "movt.d    | 2 | 5",
            "c.eq.d    | 3 | 4",
            "c.eq.d    | 2 | 5",
            "c.lt.d    | 3 | 4",
            "c.lt.d    | 2 | 5",
            "c.le.d    | 3 | 4",
            "c.le.d    | 2 | 5",
            "cvt.d.s   | 3 | 4",
            "cvt.d.w   | 3 | 4",
            "cvt.s.d   | 2 | 5",
            "cvt.w.d   | 2 | 5",
            "ceil.w.d  | 2 | 5",
            "floor.w.d | 2 | 5",
            "round.w.d | 2 | 5",
            "trunc.w.d | 2 | 5"
    })
    void oddRegisterForADoubleWithTwoOperands(String operator, int operand1, int operand2) {
        assertThrows(ProcessingException.class, () -> simulate(operator, operand1, operand2));
    }

    // operator | operands, one of the registers for a double is odd
    @ParameterizedTest(name = "{0}  {1}, {2}, {3}")
    @CsvSource(delimiter = '|', value = {
            "add.d     | 3 | 4 | 6",
            "add.d     | 2 | 5 | 6",
            "add.d     | 2 | 4 | 7",
            "sub.d     | 3 | 4 | 6",
            "sub.d     | 2 | 5 | 6",
            "sub.d     | 2 | 4 | 7",
            "mul.d     | 3 | 4 | 6",
            "mul.d     | 2 | 5 | 6",
            "mul.d     | 2 | 4 | 7",
            "div.d     | 3 | 4 | 6",
            "div.d     | 2 | 5 | 6",
            "div.d     | 2 | 4 | 7",
            "movf.d    | 3 | 4 | 1", // fd, fs, cc
            "movf.d    | 2 | 5 | 1",
            "movt.d    | 3 | 4 | 1", // fd, fs, cc
            "movt.d    | 2 | 5 | 1",
            "movn.d    | 3 | 4 | 8", // fd, fs, rt
            "movn.d    | 2 | 5 | 8",
            "movz.d    | 3 | 4 | 8", // fd, fs, rt
            "movz.d    | 2 | 5 | 8",
            "c.eq.d    | 1 | 3 | 4", // cc, fs, ft
            "c.eq.d    | 1 | 2 | 5",
            "c.lt.d    | 1 | 3 | 4", // cc, fs, ft
            "c.lt.d    | 1 | 2 | 5",
            "c.le.d    | 1 | 3 | 4", // cc, fs, ft
            "c.le.d    | 1 | 2 | 5"
    })
    void oddRegisterForADoubleWithThreeOperands(String operator, int operand1, int operand2, int operand3) {
        assertThrows(ProcessingException.class, () -> simulate(operator, operand1, operand2, operand3));
    }

    // the simulation code reads a third operand, which sqrt.d does not have
    // result | value, one of them is the odd register
    @ParameterizedTest(name = "sqrt.d  {0}, {1}")
    @CsvSource(delimiter = '|', value = {
            "3 | 4",
            "2 | 5"
    })
    void oddRegisterForSqrt_d(int result, int value) {
        assertThrows(ProcessingException.class, () ->
                instruction("sqrt.d", 2).getSimulationCode().simulate(new StatementWithOperands(result, value, 0)));
    }

    // the address is valid, so only the register can be the reason
    @Test
    void oddRegisterForLdc1() {
        cpu.setRegister($t2, 0x10010000);
        assertThrows(ProcessingException.class, () -> simulate("ldc1", $f3.number, 0, $t2.number));
    }

    // the address is valid, so only the register can be the reason
    @Test
    void oddRegisterForSdc1() {
        cpu.setRegister($t2, 0x10010000);
        assertThrows(ProcessingException.class, () -> simulate("sdc1", $f3.number, 0, $t2.number));
    }

    @Test
    void eretContinuesAtEpc() throws Exception {
        cpu.setRegister(EPC, 0x00400010);
        simulate("eret");
        assertEquals(0x00400010, cpu.getRegister(PC));
    }

    // only EXL (bit 1) is cleared: once with all other bits 0, once with IM, UM and IE set
    @ParameterizedTest(name = "{0}  ->  {1}")
    @CsvSource(delimiter = '|', value = {
            "0x0002 | 0x0000",
            "0xff13 | 0xff11"
    })
    void eretClearsTheExceptionLevel(int before, int after) throws Exception {
        cpu.setRegister(STATUS, before);
        simulate("eret");
        assertEquals(after, cpu.getRegister(STATUS));
    }

    // what every exception sets, shown with teq: $t1 and $t2 are both 0 after the reset, so it traps

    @Test
    void exceptionReplacesTheOldCause() {
        cpu.setRegister(CAUSE, 0b10010_00); // ExcCode 18: no bit in common with Tr
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
    }

    @Test
    void epcIsTheAddressOfTheInstruction() {
        cpu.setRegister(PC, 0x00400008); // during the execution it already points to the next instruction
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        assertEquals(0x00400004, cpu.getRegister(EPC));
    }

    @Test
    void exceptionLevelIsSet() {
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        // IM, 0, UM, 0, ERL, EXL, IE; after reset only EXL is different
        assertEquals(0b11111111_000_1_0_0_1_1, cpu.getRegister(STATUS));
    }

    // an address error also sets BadVAddr, shown with a misaligned address; ldc1 and sdc1 check the alignment themselves

    @Test
    void lwSetsBadVAddr() {
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lw", $t1.number, -100, $t2.number));
        assertEquals(0x10010001, cpu.getRegister(BADVADDR));
    }

    @Test
    void ldc1SetsBadVAddr() {
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("ldc1", $f2.number, -100, $t2.number));
        assertEquals(0x10010001, cpu.getRegister(BADVADDR));
    }

    @Test
    void swSetsBadVAddr() {
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sw", $t1.number, -100, $t2.number));
        assertEquals(0x10010001, cpu.getRegister(BADVADDR));
    }

    @Test
    void sdc1SetsBadVAddr() {
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sdc1", $f2.number, -100, $t2.number));
        assertEquals(0x10010001, cpu.getRegister(BADVADDR));
    }
}