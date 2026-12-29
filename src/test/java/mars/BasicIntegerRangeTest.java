package mars;

import mars.util.MarsRunner;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static mars.util.ErrorAssertions.assertErrorInLine;

/**
 * Numbers which do not fit into their field. Pseudo instructions are OFF, as they accept larger numbers for some instructions.
 */
class BasicIntegerRangeTest {

    private final MarsRunner runner = new MarsRunner();

    private void assemble(String instruction) throws Exception {
        runner.setPseudoInstructions(false);
        runner.reset();
        runner.assemble(instruction + "\nlabel: nop");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "addi $t1, $t2, -32769",
            "addi $t1, $t2, 32768",
            "addiu $t1, $t2, -32769",
            "addiu $t1, $t2, 32768",
            "andi $t1, $t2, -1",
            "andi $t1, $t2, 65536",
            "ori $t1, $t2, -1",
            "ori $t1, $t2, 65536",
            "xori $t1, $t2, -1",
            "xori $t1, $t2, 65536",
            "sll $t1, $t2, -1",
            "sll $t1, $t2, 32",
            "srl $t1, $t2, -1",
            "srl $t1, $t2, 32",
            "sra $t1, $t2, -1",
            "sra $t1, $t2, 32",
            "lw $t1, -32769($t2)",
            "lw $t1, 32768($t2)",
            "ll $t1, -32769($t2)",
            "ll $t1, 32768($t2)",
            "lwl $t1, -32769($t2)",
            "lwl $t1, 32768($t2)",
            "lwr $t1, -32769($t2)",
            "lwr $t1, 32768($t2)",
            "sw $t1, -32769($t2)",
            "sw $t1, 32768($t2)",
            "sc $t1, -32769($t2)",
            "sc $t1, 32768($t2)",
            "swl $t1, -32769($t2)",
            "swl $t1, 32768($t2)",
            "swr $t1, -32769($t2)",
            "swr $t1, 32768($t2)",
            "lui $t1, -1",
            "lui $t1, 65536",
            "slti $t1, $t2, -32769",
            "slti $t1, $t2, 32768",
            "sltiu $t1, $t2, -32769",
            "sltiu $t1, $t2, 32768",
            "movf $t1, $t2, -1",
            "movt $t1, $t2, -1",
            "break -1",
            "lb $t1, -32769($t2)",
            "lb $t1, 32768($t2)",
            "lh $t1, -32769($t2)",
            "lh $t1, 32768($t2)",
            "lhu $t1, -32769($t2)",
            "lhu $t1, 32768($t2)",
            "lbu $t1, -32769($t2)",
            "lbu $t1, 32768($t2)",
            "sb $t1, -32769($t2)",
            "sb $t1, 32768($t2)",
            "sh $t1, -32769($t2)",
            "sh $t1, 32768($t2)",
            "bc1t -1, label",
            "bc1f -1, label",
            "c.eq.s -1, $f0, $f1",
            "c.le.s -1, $f0, $f1",
            "c.lt.s -1, $f0, $f1",
            "c.eq.d -1, $f2, $f4",
            "c.le.d -1, $f2, $f4",
            "c.lt.d -1, $f2, $f4",
            "movf.d $f2, $f4, -1",
            "movt.d $f2, $f4, -1",
            "movf.s $f0, $f1, -1",
            "movt.s $f0, $f1, -1",
            "lwc1 $f1, -32769($t2)",
            "lwc1 $f1, 32768($t2)",
            "ldc1 $f2, -32769($t2)",
            "ldc1 $f2, 32768($t2)",
            "swc1 $f1, -32769($t2)",
            "swc1 $f1, 32768($t2)",
            "sdc1 $f2, -32769($t2)",
            "sdc1 $f2, 32768($t2)",
            "teqi $t1, -32769",
            "teqi $t1, 32768",
            "tnei $t1, -32769",
            "tnei $t1, 32768",
            "tgei $t1, -32769",
            "tgei $t1, 32768",
            "tgeiu $t1, -32769",
            "tgeiu $t1, 32768",
            "tlti $t1, -32769",
            "tlti $t1, 32768",
            "tltiu $t1, -32769",
            "tltiu $t1, 32768"
    })
    void numberDoesNotFitIntoTheField(String instruction) {
        assertErrorInLine(1, () -> assemble(instruction));
    }

    @Disabled("known defect: condition flags 8 to 31 are accepted and cut to 3 bits, so 8 becomes flag 0")
    @ParameterizedTest
    @ValueSource(strings = {
            "movf $t1, $t2, 8",
            "movt $t1, $t2, 8",
            "bc1t 8, label",
            "bc1f 8, label",
            "c.eq.s 8, $f0, $f1",
            "c.le.s 8, $f0, $f1",
            "c.lt.s 8, $f0, $f1",
            "c.eq.d 8, $f2, $f4",
            "c.le.d 8, $f2, $f4",
            "c.lt.d 8, $f2, $f4",
            "movf.d $f2, $f4, 8",
            "movt.d $f2, $f4, 8",
            "movf.s $f0, $f1, 8",
            "movt.s $f0, $f1, 8"
    })
    void conditionFlagKnownDefect(String instruction) {
        assertErrorInLine(1, () -> assemble(instruction));
    }
}