package mars.simulator;

import java.util.OptionalInt;

/** Gives the tests access to {@link DelayedBranch}, which is visible only in this package. */
public final class DelayedBranchState {

    private DelayedBranchState() {
    }

    /** where the program continues after the delay slot, empty if the instruction has no delay slot */
    public static OptionalInt getTarget() {
        return DelayedBranch.isRegistered() ? OptionalInt.of(DelayedBranch.getBranchTargetAddress()) : OptionalInt.empty();
    }

    /** the registered jump or branch is executed after the next instruction, as the simulator does it */
    public static void enterDelaySlot() {
        if (!DelayedBranch.isRegistered())
            throw new IllegalStateException("no jump or branch before the delay slot");
        DelayedBranch.trigger();
    }
}