package mars.simulator;

import mars.util.MarsRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static mars.util.Cpu.Gpr.$s0;
import static mars.util.Cpu.Gpr.$t0;
import static mars.util.StateAssertions.assertRegister;

/**
 * Back steps over a branch and its delay slot. Whole programs, with assembler and simulator, delayed branching is ON.
 * A back step undoes exactly the latest instruction, so the program then goes on as if there had been no back step.
 */
class BasicBackStepTest {

    private final MarsRunner runner = new MarsRunner();

    @BeforeEach
    void reset() {
        runner.setDelayedBranching(true);
        runner.reset();
    }

    // before the branch there is no jump to come: the second time the branch is not taken, so a jump left over from
    // the first time would be the only one
    @Test
    void backStepOverATakenBranch() throws Exception {
        runner.assemble("beq $t0, $0, target\n" // taken, $t0 is 0
                + "addiu $s0, $s0, 1\n" // delay slot
                + "addiu $s0, $s0, 10\n"
                + "target: addiu $s0, $s0, 100\n"
                + "li $v0, 10\n"
                + "syscall");
        runner.step();
        runner.backStep();
        runner.cpu().setRegister($t0, 1);
        runner.run();
        assertRegister(111, runner.cpu(), $s0);
    }

    // back in the delay slot, the jump is still to come
    @Test
    void backStepIntoTheDelaySlotOfATakenBranch() throws Exception {
        runner.assemble("beq $0, $0, target\n"
                + "addiu $s0, $s0, 1\n" // delay slot
                + "addiu $s0, $s0, 10\n"
                + "target: addiu $s0, $s0, 100\n"
                + "li $v0, 10\n"
                + "syscall");
        runner.step();
        runner.step();
        runner.backStep();
        runner.run();
        assertRegister(101, runner.cpu(), $s0);
    }

    // back in the delay slot, the program goes on with the next instruction after it
    @Test
    void backStepIntoTheDelaySlotOfABranchNotTaken() throws Exception {
        runner.assemble("bne $0, $0, target\n"
                + "addiu $s0, $s0, 1\n" // delay slot
                + "addiu $s0, $s0, 10\n"
                + "target: addiu $s0, $s0, 100\n"
                + "li $v0, 10\n"
                + "syscall");
        runner.step();
        runner.step();
        runner.backStep();
        runner.run();
        assertRegister(111, runner.cpu(), $s0);
    }
}
