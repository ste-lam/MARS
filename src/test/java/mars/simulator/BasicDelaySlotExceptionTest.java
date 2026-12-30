package mars.simulator;

import mars.ProcessingException;
import mars.util.MarsRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Cp0.CAUSE;
import static mars.util.Cpu.Cp0.EPC;
import static mars.util.Cpu.Gpr.$t0;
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

    // the branch is at 0x00400000
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "j next;           teq $0, $0; next: nop", // jump
            "beq $0, $0, next; teq $0, $0; next: nop"  // branch that is taken
    })
    void exceptionInADelaySlot(String program) throws Exception {
        runner.assemble(program.replace(";", "\n"));
        assertThrows(ProcessingException.class, () -> runner.run());
        assertRegister(0x00400000, runner.cpu(), EPC);
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, runner.cpu(), CAUSE);
    }

    // the branch is at 0x00400000, it is not taken but has a delay slot too
    @Disabled("MARS does not know a branch that is not taken: EPC is the instruction in the delay slot, BD is not set")
    @Test
    void exceptionInTheDelaySlotOfABranchNotTakenKnownDefect() throws Exception {
        runner.assemble("bne $0, $0, next\n"
                + "teq $0, $0\n"
                + "next: nop");
        assertThrows(ProcessingException.class, () -> runner.run());
        assertRegister(0x00400000, runner.cpu(), EPC);
        assertRegister(CAUSE_TRAP_IN_A_DELAY_SLOT, runner.cpu(), CAUSE);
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
}