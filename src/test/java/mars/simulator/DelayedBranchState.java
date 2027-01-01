package mars.simulator;

import java.util.OptionalInt;

/** Gives the tests access to {@link DelayedBranch}, which is visible only in this package. */
public final class DelayedBranchState {

    private DelayedBranchState() {
    }

    /** the registered target, whether its delay slot is registered or the next instruction is in it; empty if none */
    public static OptionalInt getRegisteredTarget() {
        return DelayedBranch.hasBranchTarget() ? OptionalInt.of(DelayedBranch.getBranchTargetAddress()) : OptionalInt.empty();
    }

    /** the instruction registered a delay slot, with or without a target */
    public static boolean isDelaySlotRegistered() {
        return DelayedBranch.isRegistered();
    }

    /** the next instruction is in the delay slot of a branch that is not taken: no target is registered */
    public static void setInDelaySlot() {
        DelayedBranch.registerDelay();
        DelayedBranch.trigger();
    }

    /** the next instruction is in the delay slot of a taken branch or jump, which registered the target */
    public static void setInDelaySlot(int registeredTarget) {
        DelayedBranch.register(registeredTarget);
        DelayedBranch.trigger();
    }
}