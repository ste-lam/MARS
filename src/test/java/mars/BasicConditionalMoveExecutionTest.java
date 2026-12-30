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
import static mars.util.Cpu.Fpr.$f3;
import static mars.util.Cpu.Fpr.$f4;
import static mars.util.Cpu.Fpr.$f5;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.InstructionSimulator.simulate;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Moves that depend on a register (movn, movz) or on a condition code (movf, movt).
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The columns of the tables follow the operands of the instruction: destination first, then the sources.
 * All registers are 0xDEAD_BEEF before: this value in a failure means that the instruction did not write its result,
 * or that the test forgot an operand.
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
            "0xDEADBEEF | 7 | 0",          // 0: not moved
            "0x7        | 7 | 1",          // lowest bit: moved
            "0x7        | 7 | -2147483648" // only the highest bit: moved
    })
    void movn(@Bits int result, int value, int condition) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, condition);
        simulate("movn", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
    }

    // result | value | condition
    @ParameterizedTest(name = "[result={0}  <-  value={1}, condition={2}]")
    @CsvSource(delimiter = '|', value = {
            "0x7        | 7 | 0",          // 0: moved
            "0xDEADBEEF | 7 | 1",          // lowest bit: not moved
            "0xDEADBEEF | 7 | -2147483648" // only the highest bit: not moved
    })
    void movz(@Bits int result, int value, int condition) throws Exception {
        cpu.setRegister($t1, 0xDEAD_BEEF);
        cpu.setRegister($t2, value);
        cpu.setRegister($t3, condition);
        simulate("movz", $t1.number, $t2.number, $t3.number);
        assertEquals(result, cpu.getRegister($t1));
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
        assertEquals(result, cpu.getRegister($t1));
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
        assertEquals(result, cpu.getRegister($t1));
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
        assertEquals(result, cpu.getRegister($t1));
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
        assertEquals(result, cpu.getRegister($t1));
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
        assertEquals(result, cpu.getRegister($f0));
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
        assertEquals(result, cpu.getRegister($f0));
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
        assertEquals(result, cpu.getRegister($f0));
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
        assertEquals(result, cpu.getRegister($f0));
    }

    // resultHigh | resultLow | FCCR in binary
    @ParameterizedTest(name = "[FCCR={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0x8        | 0x7        | 00000010", // moved
            "0xDEADBEEF | 0xDEADBEEF | 00000001"  // not moved
    })
    void movf_d(@Bits int resultHigh, @Bits int resultLow, String fccr) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.d", $f2.number, $f4.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | FCCR in binary
    @ParameterizedTest(name = "[FCCR={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0x8        | 0x7        | 00000001", // moved
            "0xDEADBEEF | 0xDEADBEEF | 00000010"  // not moved
    })
    void movf_dNamedConditionCode(@Bits int resultHigh, @Bits int resultLow, String fccr) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movf.d", $f2.number, $f4.number, 1);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | FCCR in binary
    @ParameterizedTest(name = "[FCCR={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0xDEADBEEF | 00000010", // not moved
            "0x8        | 0x7        | 00000001"  // moved
    })
    void movt_d(@Bits int resultHigh, @Bits int resultLow, String fccr) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.d", $f2.number, $f4.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | FCCR in binary
    @ParameterizedTest(name = "[FCCR={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0xDEADBEEF | 00000001", // not moved
            "0x8        | 0x7        | 00000010"  // moved
    })
    void movt_dNamedConditionCode(@Bits int resultHigh, @Bits int resultLow, String fccr) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister(FCCR, Integer.parseInt(fccr, 2));
        simulate("movt.d", $f2.number, $f4.number, 1);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // result | condition
    @ParameterizedTest(name = "[condition={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0",          // 0: not moved
            "0x7        | 1",          // lowest bit: moved
            "0x7        | -2147483648" // only the highest bit: moved
    })
    void movn_s(@Bits int result, int condition) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister($t3, condition);
        simulate("movn.s", $f0.number, $f1.number, $t3.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // result | condition
    @ParameterizedTest(name = "[condition={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x7        | 0",          // 0: moved
            "0xDEADBEEF | 1",          // lowest bit: not moved
            "0xDEADBEEF | -2147483648" // only the highest bit: not moved
    })
    void movz_s(@Bits int result, int condition) throws Exception {
        cpu.setRegister($f0, 0xDEAD_BEEF);
        cpu.setRegister($f1, 7);
        cpu.setRegister($t3, condition);
        simulate("movz.s", $f0.number, $f1.number, $t3.number);
        assertEquals(result, cpu.getRegister($f0));
    }

    // resultHigh | resultLow | condition
    @ParameterizedTest(name = "[condition={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0xDEADBEEF | 0xDEADBEEF | 0",          // 0: not moved
            "0x8        | 0x7        | 1",          // lowest bit: moved
            "0x8        | 0x7        | -2147483648" // only the highest bit: moved
    })
    void movn_d(@Bits int resultHigh, @Bits int resultLow, int condition) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister($t3, condition);
        simulate("movn.d", $f2.number, $f4.number, $t3.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }

    // resultHigh | resultLow | condition
    @ParameterizedTest(name = "[condition={2}]  ->  resultHigh={0}, resultLow={1}")
    @CsvSource(delimiter = '|', value = {
            "0x8        | 0x7        | 0",          // 0: moved
            "0xDEADBEEF | 0xDEADBEEF | 1",          // lowest bit: not moved
            "0xDEADBEEF | 0xDEADBEEF | -2147483648" // only the highest bit: not moved
    })
    void movz_d(@Bits int resultHigh, @Bits int resultLow, int condition) throws Exception {
        cpu.setRegister($f3, 0xDEAD_BEEF);
        cpu.setRegister($f2, 0xDEAD_BEEF);
        cpu.setRegister($f5, 8);
        cpu.setRegister($f4, 7);
        cpu.setRegister($t3, condition);
        simulate("movz.d", $f2.number, $f4.number, $t3.number);
        assertEquals(resultHigh, cpu.getRegister($f3));
        assertEquals(resultLow, cpu.getRegister($f2));
    }
}