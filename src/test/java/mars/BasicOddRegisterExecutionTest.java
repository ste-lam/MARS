package mars;

import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Fpr.$f2;
import static mars.util.Cpu.Fpr.$f3;
import static mars.util.Cpu.Fpr.$f4;
import static mars.util.Cpu.Fpr.$f5;
import static mars.util.Cpu.Fpr.$f6;
import static mars.util.Cpu.Fpr.$f7;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.InstructionSimulator.simulate;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A double in a register with an odd number.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * A double is in a register with an even number and the next one. Odd numbers are UNPREDICTABLE in the MIPS32
 * specification (GNU as warns), MARS reports them as an error when the instruction is executed.
 * The general purpose and floating point registers, hi and lo are 0xDEAD_BEEF before: this value in a failure means
 * that the instruction did not write its result, or that the test forgot an operand.
 */
class BasicOddRegisterExecutionTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        cpu.fillRegisters(0xDEAD_BEEF);
    }

    // the messages differ in the beginning: "both registers", "all registers", "first register", "second register"
    private void assertOddRegisterIsReported(Executable executable) {
        ProcessingException exception = assertThrows(ProcessingException.class, executable);
        String message = exception.errors().generateErrorReport();
        assertTrue(message.contains("must be even-numbered"), message);
    }

    // operator | two registers, one of them is odd
    @ParameterizedTest(name = "{0}  {1}, {2}")
    @CsvSource(delimiter = '|', value = {
            "abs.d     | $f3 | $f4",
            "abs.d     | $f2 | $f5",
            "neg.d     | $f3 | $f4",
            "neg.d     | $f2 | $f5",
            "sqrt.d    | $f3 | $f4",
            "sqrt.d    | $f2 | $f5",
            "mov.d     | $f3 | $f4",
            "mov.d     | $f2 | $f5",
            "movf.d    | $f3 | $f4",
            "movf.d    | $f2 | $f5",
            "movt.d    | $f3 | $f4",
            "movt.d    | $f2 | $f5",
            "c.eq.d    | $f3 | $f4",
            "c.eq.d    | $f2 | $f5",
            "c.lt.d    | $f3 | $f4",
            "c.lt.d    | $f2 | $f5",
            "c.le.d    | $f3 | $f4",
            "c.le.d    | $f2 | $f5",
            "cvt.d.s   | $f3 | $f4",
            "cvt.d.w   | $f3 | $f4",
            "cvt.s.d   | $f2 | $f5",
            "cvt.w.d   | $f2 | $f5",
            "ceil.w.d  | $f2 | $f5",
            "floor.w.d | $f2 | $f5",
            "round.w.d | $f2 | $f5",
            "trunc.w.d | $f2 | $f5"
    })
    void oddRegisterOfTwo(String operator, Cpu.Fpr register1, Cpu.Fpr register2) {
        assertOddRegisterIsReported(() -> simulate(operator, register1.number, register2.number));
    }

    // operator | three registers, one of them is odd
    @ParameterizedTest(name = "{0}  {1}, {2}, {3}")
    @CsvSource(delimiter = '|', value = {
            "add.d | $f3 | $f4 | $f6",
            "add.d | $f2 | $f5 | $f6",
            "add.d | $f2 | $f4 | $f7",
            "sub.d | $f3 | $f4 | $f6",
            "sub.d | $f2 | $f5 | $f6",
            "sub.d | $f2 | $f4 | $f7",
            "mul.d | $f3 | $f4 | $f6",
            "mul.d | $f2 | $f5 | $f6",
            "mul.d | $f2 | $f4 | $f7",
            "div.d | $f3 | $f4 | $f6",
            "div.d | $f2 | $f5 | $f6",
            "div.d | $f2 | $f4 | $f7"
    })
    void oddRegisterOfThree(String operator, Cpu.Fpr register1, Cpu.Fpr register2, Cpu.Fpr register3) {
        assertOddRegisterIsReported(() -> simulate(operator, register1.number, register2.number, register3.number));
    }

    // operator | result | value, one of them is odd
    @ParameterizedTest(name = "{0}  {1}, {2}, 1")
    @CsvSource(delimiter = '|', value = {
            "movf.d | $f3 | $f4",
            "movf.d | $f2 | $f5",
            "movt.d | $f3 | $f4",
            "movt.d | $f2 | $f5"
    })
    void oddRegisterOfAMoveOnANamedConditionCode(String operator, Cpu.Fpr result, Cpu.Fpr value) {
        assertOddRegisterIsReported(() -> simulate(operator, result.number, value.number, 1));
    }

    // operator | result | value, one of them is odd
    @ParameterizedTest(name = "{0}  {1}, {2}, $t3")
    @CsvSource(delimiter = '|', value = {
            "movn.d | $f3 | $f4",
            "movn.d | $f2 | $f5",
            "movz.d | $f3 | $f4",
            "movz.d | $f2 | $f5"
    })
    void oddRegisterOfAMoveOnARegister(String operator, Cpu.Fpr result, Cpu.Fpr value) {
        assertOddRegisterIsReported(() -> simulate(operator, result.number, value.number, $t3.number));
    }

    // operator | value1 | value2, one of them is odd
    @ParameterizedTest(name = "{0}  1, {1}, {2}")
    @CsvSource(delimiter = '|', value = {
            "c.eq.d | $f3 | $f4",
            "c.eq.d | $f2 | $f5",
            "c.lt.d | $f3 | $f4",
            "c.lt.d | $f2 | $f5",
            "c.le.d | $f3 | $f4",
            "c.le.d | $f2 | $f5"
    })
    void oddRegisterOfAComparisonWithANamedConditionCode(String operator, Cpu.Fpr value1, Cpu.Fpr value2) {
        assertOddRegisterIsReported(() -> simulate(operator, 1, value1.number, value2.number));
    }

    @Test
    void oddRegisterOfLdc1() {
        cpu.setRegister($t2, 0x10010000);
        assertOddRegisterIsReported(() -> simulate("ldc1", $f3.number, 0, $t2.number));
    }

    @Test
    void oddRegisterOfSdc1() {
        cpu.setRegister($t2, 0x10010000);
        assertOddRegisterIsReported(() -> simulate("sdc1", $f3.number, 0, $t2.number));
    }
}