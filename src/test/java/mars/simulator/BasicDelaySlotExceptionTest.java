package mars.simulator;

import mars.ProcessingException;
import mars.util.Bits;
import mars.util.MarsRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static mars.util.Cpu.Cp0.CAUSE;
import static mars.util.Cpu.Cp0.EPC;
import static mars.util.Cpu.Cp0.STATUS;
import static mars.util.Cpu.Fcr.FCCR;
import static mars.util.Cpu.Gpr.$t0;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.StateAssertions.assertRegister;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Exceptions in the delay slot of a branch or jump, with assembler and simulator.
 * Delayed branching is ON: without it MARS has no delay slot.
 * EPC is the address where the program continues after the exception. For an instruction in a delay slot this is the
 * branch before it, otherwise the branch would be lost. The bit BD of the Cause register shows this case.
 * Expected values: MIPS32 specification, not MARS.
 */
class BasicDelaySlotExceptionTest {

    // Cause register: BD (bit 31), 24 bits that are 0 here, ExcCode (bits 6..2) and two bits that are always 0
    private static final int CAUSE_TRAP                 = 0b0_000000000000000000000000_01101_00; // Tr, 13
    private static final int CAUSE_TRAP_IN_A_DELAY_SLOT = 0b1_000000000000000000000000_01101_00; // Tr, 13, with BD

    // Status register as after the reset, only EXL is set by the exception: IM, 0, UM, 0, ERL, EXL, IE
    private static final int STATUS_WITH_EXL = 0b11111111_000_1_0_0_1_1;

    private final MarsRunner runner = new MarsRunner();

    @BeforeEach
    void reset() {
        runner.setDelayedBranching(true);
        runner.reset();
    }

    // teq $0, $0 always traps
    // epc | program
    @ParameterizedTest(name = "{1}  ->  EPC={0}")
    @CsvSource(delimiter = '|', value = {
            "0x00400004 | nop;    teq $0, $0",         // no branch before it
            "0x00400008 | j next; nop; next: teq $0, $0" // target of the jump, behind the delay slot
    })
    void exceptionOutsideOfADelaySlot(int epc, String program) throws Exception {
        runner.assemble(program.replace(";", "\n"));
        assertThrows(ProcessingException.class, () -> runner.run());
        assertRegister(epc, runner.cpu(), EPC);
        assertRegister(CAUSE_TRAP, runner.cpu(), CAUSE);
    }

    // a branch that is not taken has a delay slot too
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "j next", // jumps
            "jal next",
            "jr $t3",
            "jalr $t3",
            "beq $0, $0, next", // taken
            "bne $t1, $0, next",
            "bgez $0, next",
            "bgezal $0, next",
            "bgtz $t1, next",
            "blez $0, next",
            "bltz $t2, next",
            "bltzal $t2, next",
            "beq $t1, $0, next", // not taken
            "bne $0, $0, next",
            "bgez $t2, next",
            "bgezal $t2, next",
            "bgtz $0, next",
            "blez $t1, next",
            "bltz $0, next",
            "bltzal $0, next"
    })
    void delaySlotOfAJumpOrBranch(String instruction) throws Exception {
        runner.assemble(instruction + "\n"
                + "teq $0, $0\n"
                + "next: nop");
        runner.cpu().setRegister($t1, 1);
        runner.cpu().setRegister($t2, -1);
        runner.cpu().setRegister($t3, 0x00400008); // next
        assertThrows(ProcessingException.class, () -> runner.run());
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, runner.cpu(), CAUSE);
        assertRegister(0x00400000, runner.cpu(), EPC);
        assertRegister(STATUS_WITH_EXL, runner.cpu(), STATUS);
    }

    // instruction | FCCR
    @ParameterizedTest(name = "[{0}, fccr={1}]")
    @CsvSource(delimiter = '|', value = {
            "bc1f next    | 0b00000000", // taken
            "bc1f 1, next | 0b00000000",
            "bc1t next    | 0b11111111",
            "bc1t 1, next | 0b11111111",
            "bc1f next    | 0b11111111", // not taken
            "bc1f 1, next | 0b11111111",
            "bc1t next    | 0b00000000",
            "bc1t 1, next | 0b00000000"
    })
    void delaySlotOfAFloatingPointBranch(String instruction, @Bits int fccr) throws Exception {
        runner.assemble(instruction + "\n"
                + "teq $0, $0\n"
                + "next: nop");
        runner.cpu().setRegister(FCCR, fccr);
        assertThrows(ProcessingException.class, () -> runner.run());
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, runner.cpu(), CAUSE);
        assertRegister(0x00400000, runner.cpu(), EPC);
        assertRegister(STATUS_WITH_EXL, runner.cpu(), STATUS);
    }

    // the instructions whose exceptions are checked in the execution tests, here in the delay slot of the jump at 0x00400000
    // instruction | Cause: BD, 24 bits that are 0 here, ExcCode and two bits that are always 0
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "teq $t1, $t1      | 0b1_000000000000000000000000_01101_00", // Tr, 13
            "tne $t1, $0       | 0b1_000000000000000000000000_01101_00",
            "tge $t1, $0       | 0b1_000000000000000000000000_01101_00",
            "tgeu $t1, $0      | 0b1_000000000000000000000000_01101_00",
            "tlt $0, $t1       | 0b1_000000000000000000000000_01101_00",
            "tltu $0, $t1      | 0b1_000000000000000000000000_01101_00",
            "teqi $0, 0        | 0b1_000000000000000000000000_01101_00",
            "tnei $t1, 0       | 0b1_000000000000000000000000_01101_00",
            "tgei $0, 0        | 0b1_000000000000000000000000_01101_00",
            "tgeiu $0, 0       | 0b1_000000000000000000000000_01101_00",
            "tlti $0, 1        | 0b1_000000000000000000000000_01101_00",
            "tltiu $0, 1       | 0b1_000000000000000000000000_01101_00",
            "break             | 0b1_000000000000000000000000_01001_00", // Bp, 9
            "add $t4, $t1, $t1 | 0b1_000000000000000000000000_01100_00", // Ov, 12
            "sub $t4, $t2, $t1 | 0b1_000000000000000000000000_01100_00",
            "addi $t4, $t1, 1  | 0b1_000000000000000000000000_01100_00",
            "lh $t4, 0($t3)    | 0b1_000000000000000000000000_00100_00", // AdEL, 4
            "lhu $t4, 0($t3)   | 0b1_000000000000000000000000_00100_00",
            "lw $t4, 0($t3)    | 0b1_000000000000000000000000_00100_00",
            "ll $t4, 0($t3)    | 0b1_000000000000000000000000_00100_00",
            "lwc1 $f1, 0($t3)  | 0b1_000000000000000000000000_00100_00",
            "ldc1 $f2, 0($t3)  | 0b1_000000000000000000000000_00100_00",
            "sh $t1, 0($t3)    | 0b1_000000000000000000000000_00101_00", // AdES, 5
            "sw $t1, 0($t3)    | 0b1_000000000000000000000000_00101_00",
            "sc $t1, 0($t3)    | 0b1_000000000000000000000000_00101_00",
            "swc1 $f1, 0($t3)  | 0b1_000000000000000000000000_00101_00",
            "sdc1 $f2, 0($t3)  | 0b1_000000000000000000000000_00101_00"
    })
    void instructionInADelaySlot(String instruction, @Bits int cause) throws Exception {
        runner.assemble("j next\n"
                + instruction + "\n"
                + "next: nop");
        runner.cpu().setRegister($t1, 0x7fffffff); // largest word
        runner.cpu().setRegister($t2, 0x80000000); // smallest word
        runner.cpu().setRegister($t3, 0x10010001); // misaligned address
        assertThrows(ProcessingException.class, () -> runner.run());
        assertRegister(cause, runner.cpu(), CAUSE);
        assertRegister(0x00400000, runner.cpu(), EPC);
        assertRegister(STATUS_WITH_EXL, runner.cpu(), STATUS);
    }

    // BD is still set by an earlier exception
    @Test
    void exceptionOutsideOfADelaySlotClearsBd() throws Exception {
        runner.assemble("teq $0, $0");
        runner.cpu().setRegister(CAUSE, CAUSE_TRAP_IN_A_DELAY_SLOT);
        assertThrows(ProcessingException.class, () -> runner.run());
        assertRegister(CAUSE_TRAP, runner.cpu(), CAUSE);
    }

    // the jump before the delay slot is pending, but the program continues in the handler
    @Test
    void handlerIsExecutedAfterAnExceptionInADelaySlot() throws Exception {
        runner.assemble("j target\n"
                + "teq $0, $0\n"
                + "target: li $t0, 1\n" // not reached
                + "li $v0, 10\n" // exit
                + "syscall\n"
                + ".ktext 0x80000180\n"
                + "nop\n"
                + "li $t0, 2\n"
                + "li $v0, 10\n" // exit
                + "syscall");
        runner.run();
        assertRegister(2, runner.cpu(), $t0);
    }

    // the handler removes the reason of the trap and returns: the jump is repeated and reaches its target
    @Test
    void jumpIsRepeatedAfterTheExceptionHandler() throws Exception {
        runner.assemble("li $t1, 1\n"
                + "j target\n"
                + "tne $t1, $0\n"
                + "li $t0, 1\n" // not reached
                + "target: addiu $t0, $t0, 2\n"
                + "li $v0, 10\n" // exit
                + "syscall\n"
                + ".ktext 0x80000180\n"
                + "li $t1, 0\n"
                + "eret");
        runner.run();
        assertRegister(2, runner.cpu(), $t0);
    }

    // the handler removes the reason of the trap and returns: the branch is repeated and is not taken again
    @Test
    void branchNotTakenIsRepeatedAfterTheExceptionHandler() throws Exception {
        runner.assemble("li $t1, 1\n"
                + "bne $0, $0, target\n"
                + "tne $t1, $0\n"
                + "li $t0, 1\n"
                + "target: addiu $t0, $t0, 2\n"
                + "li $v0, 10\n" // exit
                + "syscall\n"
                + ".ktext 0x80000180\n"
                + "li $t1, 0\n"
                + "eret");
        runner.run();
        assertRegister(3, runner.cpu(), $t0);
    }
}