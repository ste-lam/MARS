package mars;

import mars.util.Bits;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Fcr.FCCR;
import static mars.util.Cpu.Fpr.$f0;
import static mars.util.Cpu.Fpr.$f1;
import static mars.util.Cpu.Fpr.$f2;
import static mars.util.Cpu.Fpr.$f4;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.InstructionSimulator.simulate;
import static mars.util.StateAssertions.assertRegister;
import static mars.util.StateAssertions.assertRegisterPair;

/**
 * Moves that depend on a register (movn, movz) or on a condition code (movf, movt).
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction: destination first, then the sources.
 * The general purpose and floating point registers, hi and lo are 0xDEAD_BEEF before: this value in a failure means
 * that the instruction did not write its result, or that the test forgot an operand.
 * Expected values: MIPS32 specification, checked with qemu-mips, not MARS.
 */
class BasicConditionalMoveExecutionTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        cpu.fillRegisters(0xDEAD_BEEF);
    }

    // result | value | condition
    @ParameterizedTest(name = "[result={0}  <-  value={1}, condition={2}]")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 7 | 0x00000000", // 0: not moved
            "0x7        | 7 | 0x00000001", // lowest bit: moved
            "0x7        | 7 | 0x80000000"  // only the highest bit: moved
    })
    void movn(@Bits int result, int value, @Bits int condition) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, condition);
        simulate("movn", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // result | value | condition
    @ParameterizedTest(name = "[result={0}  <-  value={1}, condition={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x7        | 7 | 0x00000000", // 0: moved
            "0xDEADBEEF | 7 | 0x00000001", // lowest bit: not moved
            "0xDEADBEEF | 7 | 0x80000000"  // only the highest bit: not moved
    })
    void movz(@Bits int result, int value, @Bits int condition) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, condition);
        simulate("movz", $t1.number, $t2.number, $t3.number);
        assertRegister(result, cpu, $t1);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x7        | 00000010", // moved
            "0xDEADBEEF | 00000001"  // not moved
    })
    void movf(@Bits int result, String fccr) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf", $t1.number, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x7        | 00000001", // moved
            "0xDEADBEEF | 00000010"  // not moved
    })
    void movfNamedConditionCode(@Bits int result, String fccr) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf", $t1.number, $t2.number, 1);
        assertRegister(result, cpu, $t1);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 00000010", // not moved
            "0x7        | 00000001"  // moved
    })
    void movt(@Bits int result, String fccr) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt", $t1.number, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 00000001", // not moved
            "0x7        | 00000010"  // moved
    })
    void movtNamedConditionCode(@Bits int result, String fccr) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt", $t1.number, $t2.number, 1);
        assertRegister(result, cpu, $t1);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x7        | 00000010", // moved
            "0xDEADBEEF | 00000001"  // not moved
    })
    void movf_s(@Bits int result, String fccr) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.s", $f0.number, $f1.number);
        assertRegister(result, cpu, $f0);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x7        | 00000001", // moved
            "0xDEADBEEF | 00000010"  // not moved
    })
    void movf_sNamedConditionCode(@Bits int result, String fccr) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.s", $f0.number, $f1.number, 1);
        assertRegister(result, cpu, $f0);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 00000010", // not moved
            "0x7        | 00000001"  // moved
    })
    void movt_s(@Bits int result, String fccr) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.s", $f0.number, $f1.number);
        assertRegister(result, cpu, $f0);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 00000001", // not moved
            "0x7        | 00000010"  // moved
    })
    void movt_sNamedConditionCode(@Bits int result, String fccr) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.s", $f0.number, $f1.number, 1);
        assertRegister(result, cpu, $f0);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x00000008_00000007 | 00000010", // moved
            "0xdeadbeef_deadbeef | 00000001"  // not moved
    })
    void movf_d(@Bits long result, String fccr) throws Exception {
        cpu.setRegisterPair($f2, 0xdeadbeef_deadbeefL);
        cpu.setRegisterPair($f4, 0x00000008_00000007L);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.d", $f2.number, $f4.number);
        assertRegisterPair(result, cpu, $f2);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x00000008_00000007 | 00000001", // moved
            "0xdeadbeef_deadbeef | 00000010"  // not moved
    })
    void movf_dNamedConditionCode(@Bits long result, String fccr) throws Exception {
        cpu.setRegisterPair($f2, 0xdeadbeef_deadbeefL);
        cpu.setRegisterPair($f4, 0x00000008_00000007L);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.d", $f2.number, $f4.number, 1);
        assertRegisterPair(result, cpu, $f2);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xdeadbeef_deadbeef | 00000010", // not moved
            "0x00000008_00000007 | 00000001"  // moved
    })
    void movt_d(@Bits long result, String fccr) throws Exception {
        cpu.setRegisterPair($f2, 0xdeadbeef_deadbeefL);
        cpu.setRegisterPair($f4, 0x00000008_00000007L);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.d", $f2.number, $f4.number);
        assertRegisterPair(result, cpu, $f2);
    }

    // result | FCCR in binary
    @ParameterizedTest(name = "[FCCR={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xdeadbeef_deadbeef | 00000001", // not moved
            "0x00000008_00000007 | 00000010"  // moved
    })
    void movt_dNamedConditionCode(@Bits long result, String fccr) throws Exception {
        cpu.setRegisterPair($f2, 0xdeadbeef_deadbeefL);
        cpu.setRegisterPair($f4, 0x00000008_00000007L);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.d", $f2.number, $f4.number, 1);
        assertRegisterPair(result, cpu, $f2);
    }

    // only the named condition code fulfils the condition
    // operator | cc | FCCR in binary
    @ParameterizedTest(name = "{0} with cc {1}")
    @CsvSource(delimiter = '|', value = {
            "movf | 0 | 11111110",
            "movf | 7 | 01111111",
            "movt | 0 | 00000001",
            "movt | 7 | 10000000"
    })
    void moveOnTheFirstAndTheLastConditionCode(String operator, int cc, String fccr) throws Exception {
        cpu.setRegister($t2, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate(operator, $t1.number, $t2.number, cc);
        assertRegister(7, cpu, $t1);
    }

    // only the named condition code fulfils the condition
    // operator | cc | FCCR in binary
    @ParameterizedTest(name = "{0} with cc {1}")
    @CsvSource(delimiter = '|', value = {
            "movf.s | 0 | 11111110",
            "movf.s | 7 | 01111111",
            "movt.s | 0 | 00000001",
            "movt.s | 7 | 10000000"
    })
    void moveOfASingleOnTheFirstAndTheLastConditionCode(String operator, int cc, String fccr) throws Exception {
        cpu.setRegister($f1, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate(operator, $f0.number, $f1.number, cc);
        assertRegister(7, cpu, $f0);
    }

    // only the named condition code fulfils the condition
    // operator | cc | FCCR in binary
    @ParameterizedTest(name = "{0} with cc {1}")
    @CsvSource(delimiter = '|', value = {
            "movf.d | 0 | 11111110",
            "movf.d | 7 | 01111111",
            "movt.d | 0 | 00000001",
            "movt.d | 7 | 10000000"
    })
    void moveOfADoubleOnTheFirstAndTheLastConditionCode(String operator, int cc, String fccr) throws Exception {
        cpu.setRegisterPair($f4, 0x00000008_00000007L);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate(operator, $f2.number, $f4.number, cc);
        assertRegisterPair(0x00000008_00000007L, cpu, $f2);
    }

    // result | condition
    @ParameterizedTest(name = "[condition={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0x00000000", // 0: not moved
            "0x7        | 0x00000001", // lowest bit: moved
            "0x7        | 0x80000000"  // only the highest bit: moved
    })
    void movn_s(@Bits int result, @Bits int condition) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister($t3, condition);
        simulate("movn.s", $f0.number, $f1.number, $t3.number);
        assertRegister(result, cpu, $f0);
    }

    // result | condition
    @ParameterizedTest(name = "[condition={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x7        | 0x00000000", // 0: moved
            "0xDEADBEEF | 0x00000001", // lowest bit: not moved
            "0xDEADBEEF | 0x80000000"  // only the highest bit: not moved
    })
    void movz_s(@Bits int result, @Bits int condition) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister($t3, condition);
        simulate("movz.s", $f0.number, $f1.number, $t3.number);
        assertRegister(result, cpu, $f0);
    }

    // result | condition
    @ParameterizedTest(name = "[condition={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xdeadbeef_deadbeef | 0x00000000", // 0: not moved
            "0x00000008_00000007 | 0x00000001", // lowest bit: moved
            "0x00000008_00000007 | 0x80000000"  // only the highest bit: moved
    })
    void movn_d(@Bits long result, @Bits int condition) throws Exception {
        cpu.setRegisterPair($f2, 0xdeadbeef_deadbeefL);
        cpu.setRegisterPair($f4, 0x00000008_00000007L);
        cpu.setRegister($t3, condition);
        simulate("movn.d", $f2.number, $f4.number, $t3.number);
        assertRegisterPair(result, cpu, $f2);
    }

    // result | condition
    @ParameterizedTest(name = "[condition={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x00000008_00000007 | 0x00000000", // 0: moved
            "0xdeadbeef_deadbeef | 0x00000001", // lowest bit: not moved
            "0xdeadbeef_deadbeef | 0x80000000"  // only the highest bit: not moved
    })
    void movz_d(@Bits long result, @Bits int condition) throws Exception {
        cpu.setRegisterPair($f2, 0xdeadbeef_deadbeefL);
        cpu.setRegisterPair($f4, 0x00000008_00000007L);
        cpu.setRegister($t3, condition);
        simulate("movz.d", $f2.number, $f4.number, $t3.number);
        assertRegisterPair(result, cpu, $f2);
    }
}