package mars.simulator;

import java.util.OptionalInt;

/** Shows the tests the state of {@link DelayedBranch}, which is visible only in this package. */
public final class DelayedBranchState {

    private DelayedBranchState() {
    }

    /** where the program continues after the delay slot, empty if the instruction was not a taken branch */
    public static OptionalInt getTarget() {
        return DelayedBranch.isRegistered() ? OptionalInt.of(DelayedBranch.getBranchTargetAddress()) : OptionalInt.empty();
    }
}