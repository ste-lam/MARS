package mars.assembler;

import mars.util.MarsRunner;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.ErrorAssertions.assertErrorInLine;

/**
 * Numbers which do not fit into their field. Pseudo instructions are OFF, as they accept larger numbers for some instructions.
 * N is the place of the number. Each test also assembles the instruction with the last valid number: a mistake in the rest
 * of the instruction cannot be taken for the error of the number.
 */
class BasicIntegerRangeTest {

    private final MarsRunner runner = new MarsRunner();

    private void assemble(String instruction) throws Exception {
        runner.setPseudoInstructions(false);
        runner.reset();
        runner.assemble(instruction + "\nlabel: nop");
    }

    // instruction | last valid number | first invalid number
    @ParameterizedTest(name = "{0}  N={2}")
    @CsvSource(delimiter = '|', value = {
            "addi $t1, $t2, N   | -32768 | -32769",
            "addi $t1, $t2, N   | 32767  | 32768",
            "addiu $t1, $t2, N  | -32768 | -32769",
            "addiu $t1, $t2, N  | 32767  | 32768",
            "andi $t1, $t2, N   | 0      | -1",
            "andi $t1, $t2, N   | 65535  | 65536",
            "ori $t1, $t2, N    | 0      | -1",
            "ori $t1, $t2, N    | 65535  | 65536",
            "xori $t1, $t2, N   | 0      | -1",
            "xori $t1, $t2, N   | 65535  | 65536",
            "sll $t1, $t2, N    | 0      | -1",
            "sll $t1, $t2, N    | 31     | 32",
            "srl $t1, $t2, N    | 0      | -1",
            "srl $t1, $t2, N    | 31     | 32",
            "sra $t1, $t2, N    | 0      | -1",
            "sra $t1, $t2, N    | 31     | 32",
            "lw $t1, N($t2)     | -32768 | -32769",
            "lw $t1, N($t2)     | 32767  | 32768",
            "ll $t1, N($t2)     | -32768 | -32769",
            "ll $t1, N($t2)     | 32767  | 32768",
            "lwl $t1, N($t2)    | -32768 | -32769",
            "lwl $t1, N($t2)    | 32767  | 32768",
            "lwr $t1, N($t2)    | -32768 | -32769",
            "lwr $t1, N($t2)    | 32767  | 32768",
            "sw $t1, N($t2)     | -32768 | -32769",
            "sw $t1, N($t2)     | 32767  | 32768",
            "sc $t1, N($t2)     | -32768 | -32769",
            "sc $t1, N($t2)     | 32767  | 32768",
            "swl $t1, N($t2)    | -32768 | -32769",
            "swl $t1, N($t2)    | 32767  | 32768",
            "swr $t1, N($t2)    | -32768 | -32769",
            "swr $t1, N($t2)    | 32767  | 32768",
            "lui $t1, N         | 0      | -1",
            "lui $t1, N         | 65535  | 65536",
            "slti $t1, $t2, N   | -32768 | -32769",
            "slti $t1, $t2, N   | 32767  | 32768",
            "sltiu $t1, $t2, N  | -32768 | -32769",
            "sltiu $t1, $t2, N  | 32767  | 32768",
            "movf $t1, $t2, N   | 0      | -1",
            "movt $t1, $t2, N   | 0      | -1",
            "break N            | 0      | -1",
            "lb $t1, N($t2)     | -32768 | -32769",
            "lb $t1, N($t2)     | 32767  | 32768",
            "lh $t1, N($t2)     | -32768 | -32769",
            "lh $t1, N($t2)     | 32767  | 32768",
            "lhu $t1, N($t2)    | -32768 | -32769",
            "lhu $t1, N($t2)    | 32767  | 32768",
            "lbu $t1, N($t2)    | -32768 | -32769",
            "lbu $t1, N($t2)    | 32767  | 32768",
            "sb $t1, N($t2)     | -32768 | -32769",
            "sb $t1, N($t2)     | 32767  | 32768",
            "sh $t1, N($t2)     | -32768 | -32769",
            "sh $t1, N($t2)     | 32767  | 32768",
            "bc1t N, label      | 0      | -1",
            "bc1f N, label      | 0      | -1",
            "c.eq.s N, $f0, $f1 | 0      | -1",
            "c.le.s N, $f0, $f1 | 0      | -1",
            "c.lt.s N, $f0, $f1 | 0      | -1",
            "c.eq.d N, $f2, $f4 | 0      | -1",
            "c.le.d N, $f2, $f4 | 0      | -1",
            "c.lt.d N, $f2, $f4 | 0      | -1",
            "movf.d $f2, $f4, N | 0      | -1",
            "movt.d $f2, $f4, N | 0      | -1",
            "movf.s $f0, $f1, N | 0      | -1",
            "movt.s $f0, $f1, N | 0      | -1",
            "lwc1 $f1, N($t2)   | -32768 | -32769",
            "lwc1 $f1, N($t2)   | 32767  | 32768",
            "ldc1 $f2, N($t2)   | -32768 | -32769",
            "ldc1 $f2, N($t2)   | 32767  | 32768",
            "swc1 $f1, N($t2)   | -32768 | -32769",
            "swc1 $f1, N($t2)   | 32767  | 32768",
            "sdc1 $f2, N($t2)   | -32768 | -32769",
            "sdc1 $f2, N($t2)   | 32767  | 32768",
            "teqi $t1, N        | -32768 | -32769",
            "teqi $t1, N        | 32767  | 32768",
            "tnei $t1, N        | -32768 | -32769",
            "tnei $t1, N        | 32767  | 32768",
            "tgei $t1, N        | -32768 | -32769",
            "tgei $t1, N        | 32767  | 32768",
            "tgeiu $t1, N       | -32768 | -32769",
            "tgeiu $t1, N       | 32767  | 32768",
            "tlti $t1, N        | -32768 | -32769",
            "tlti $t1, N        | 32767  | 32768",
            "tltiu $t1, N       | -32768 | -32769",
            "tltiu $t1, N       | 32767  | 32768"
    })
    void numberDoesNotFitIntoTheField(String instruction, String valid, String invalid) throws Exception {
        assemble(instruction.replace("N", valid));
        assertErrorInLine(1, () -> assemble(instruction.replace("N", invalid)));
    }

    // instruction | last valid number | first invalid number
    @Disabled("known defect: condition codes 8 to 31 are accepted and cut to 3 bits, so 8 becomes 0")
    @ParameterizedTest(name = "{0}  N={2}")
    @CsvSource(delimiter = '|', value = {
            "movf $t1, $t2, N   | 7 | 8",
            "movt $t1, $t2, N   | 7 | 8",
            "bc1t N, label      | 7 | 8",
            "bc1f N, label      | 7 | 8",
            "c.eq.s N, $f0, $f1 | 7 | 8",
            "c.le.s N, $f0, $f1 | 7 | 8",
            "c.lt.s N, $f0, $f1 | 7 | 8",
            "c.eq.d N, $f2, $f4 | 7 | 8",
            "c.le.d N, $f2, $f4 | 7 | 8",
            "c.lt.d N, $f2, $f4 | 7 | 8",
            "movf.d $f2, $f4, N | 7 | 8",
            "movt.d $f2, $f4, N | 7 | 8",
            "movf.s $f0, $f1, N | 7 | 8",
            "movt.s $f0, $f1, N | 7 | 8"
    })
    void conditionCodeKnownDefect(String instruction, String valid, String invalid) throws Exception {
        assemble(instruction.replace("N", valid));
        assertErrorInLine(1, () -> assemble(instruction.replace("N", invalid)));
    }

    // The number is no operand of the processor, but fills 20 free bits. How it is written is not part of MIPS32.
    @Disabled("MARS accepts only 16 of the 20 bits")
    @Test
    void breakCodeKnownLimitation() throws Exception {
        assemble("break 1048575");
        assertErrorInLine(1, () -> assemble("break 1048576"));
    }
}