package mars.simulator;

import java.util.OptionalInt;

/** Gives the tests access to {@link DelayedBranch}, which is visible only in this package. */
public final class DelayedBranchState {

    private DelayedBranchState() {
    }

    /** where the program goes after the delay slot, empty if the instruction registers no jump */
    public static OptionalInt getTarget() {
        return DelayedBranch.isRegistered() && DelayedBranch.hasBranchTarget() ? OptionalInt.of(DelayedBranch.getBranchTargetAddress()) : OptionalInt.empty();
    }

    /** the instruction registered a delay slot without a target, as a branch that is not taken does */
    public static boolean hasDelaySlotWithoutTarget() {
        return DelayedBranch.isRegistered() && !DelayedBranch.hasBranchTarget();
    }

    /** the next instruction is in the delay slot of a branch that is not taken, which has no target */
    public static void setInDelaySlotWithoutTarget() {
        DelayedBranch.registerDelay();
        DelayedBranch.trigger();
    }

    /** the next instruction is in the delay slot of a jump, the target of the jump is 0 */
    public static void setInDelaySlot() {
        DelayedBranch.register(0);
        DelayedBranch.trigger();
    }
}