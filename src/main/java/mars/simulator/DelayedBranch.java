package mars.simulator;

/*
Copyright (c) 2003-2007,  Pete Sanderson and Kenneth Vollmar

Developed by Pete Sanderson (psanderson@otterbein.edu)
and Kenneth Vollmar (kenvollmar@missouristate.edu)

Permission is hereby granted, free of charge, to any person obtaining 
a copy of this software and associated documentation files (the 
"Software"), to deal in the Software without restriction, including 
without limitation the rights to use, copy, modify, merge, publish, 
distribute, sublicense, and/or sell copies of the Software, and to 
permit persons to whom the Software is furnished to do so, subject 
to the following conditions:

The above copyright notice and this permission notice shall be 
included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, 
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF 
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. 
IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR 
ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF 
CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION 
WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

(MIT license, http://www.opensource.org/licenses/mit-license.html)
 */

/**
 * Represents a (potential) delayed branch.  Note it is necessary only when
 * delayed branching is enabled.  Here's the protocol for using it:
 *
 * (1) When a runtime decision to branch is made (by either a branch or jump
 * instruction's simulate() method in InstructionSet), then if delayed branching
 * is enabled, the register() method is called with the branch target address but
 * the program counter is NOT set to the branch target address.  A branch that is
 * not taken has a delay slot too, but no target: it calls registerDelay() instead.
 *
 * (2) At the end of that instruction cycle, the simulate() method in Simulator
 * will detect the registered branch, and set its trigger.  Don't do anything yet
 * because the next instruction cycle is the delay slot and needs to complete.
 *
 * (3) At the end of the next (delay slot) instruction cycle, the simulate()
 * method in Simulator will detect the triggered branch, set the program
 * counter to its target value if it has one, and clear the delayed branch.
 *
 * The only interesting situation is when the delay slot itself contains a
 * successful branch!  I tried this with SPIM (e.g. beq followed by b) 
 * and it treats it as if nothing was there and continues the delay slot 
 * into the next cycle.  The eventual branch taken is the original one (as one
 * would hope) but in the meantime the first statement following the sequence
 * of successful branches will constitute the delay slot and will be executed!
 *
 * Since only one pending delayed branch can be taken at a time, everything
 * here is done with statics.  The class itself represents the potential branch.
 * 
 * @author Pete Sanderson
 * @version June 2007
 **/

public class DelayedBranch {
   // Class states.
   private static final int CLEARED    = 0;
	private static final int REGISTERED = 1;
	private static final int TRIGGERED  = 2;
	private static final int REGISTERED_NO_TARGET  = 3; // a branch that is not taken
	private static final int TRIGGERED_NO_TARGET  = 4;

   // Initially nothing is happening.
	
	/** The state of the delayed branch, recorded before an instruction to restore it when the instruction is undone. */
	static public class State {
		private final int state;
		private final int branchTargetAddress;

        private State(int state, int branchTargetAddress) {
            this.state = state;
            this.branchTargetAddress = branchTargetAddress;
        }
    }

	private static int state = CLEARED;
	private static int branchTargetAddress = 0;
	private static State cache = null; // the recorded State while nothing changes; null after a change
	
	/**
    *  Register the fact that a successful branch is to occur.  This is called in
	 *  the instruction's simulated execution (its simulate() method in InstructionSet).
	 *  In the delay slot of a branch that is not taken, the target is taken over.  In the
	 *  delay slot of a branch or jump with a target, reset the state back to registered
	 *  (but not triggered) in order to carry over the delay slot for another execution cycle.
	 *
	 *  @param targetAddress The address to branch to after executing the next instruction
	 */
	public static void register(int targetAddress) {
		cache = null;

		// A branch or jump in the delay slot of a branch or jump with a target: UNPREDICTABLE before Release 6,
		// a Reserved Instruction exception in Release 6 (MIPS32 Instruction Set Manual, MD00086, Revision 6.06).
		// MARS behaviour: the new target is ignored and the first one is delayed by one instruction.
		if (state == TRIGGERED) {
			state = REGISTERED;
			return;
		}

		branchTargetAddress = targetAddress;
		state = REGISTERED;
	}

	/**
	 *  Register a branch that is not taken: it has a delay slot but no target, so after the
	 *  delay slot the program continues with the next instruction.
	 */
	public static void registerDelay() {
		// A branch in the delay slot of a branch or jump with a target: UNPREDICTABLE before Release 6,
		// a Reserved Instruction exception in Release 6 (MIPS32 Instruction Set Manual, MD00086, Revision 6.06).
		// MARS behaviour: nothing changes.
		if (state == TRIGGERED) {
			return;
		}

		cache = null;
		branchTargetAddress = 0;
		state = REGISTERED_NO_TARGET;
	}

	/**
    *  Trigger a registered branch.  This is called at the end of the MIPS simulator
	 *  instruction execution cycle (simulate method in Simulator), so a registered 
	 *  branch will be triggered right away.  The next execution cycle will be the
	 *  delay slot and at the end of THAT cycle, the trigger will be detected and the
	 *  branch carried out.  This method has package visibility.
	 *
	 *  Precondition: DelayedBranch.isRegistered()
	 *
	 *  Postcondition: DelayedBranch.isTriggered() && !DelayedBranch.isRegistered()
	 *
	 */
	static void trigger() {
		switch (state) {
			case REGISTERED:
				cache = null;
				state = TRIGGERED;
				break;
			case REGISTERED_NO_TARGET:
				cache = null;
				state = TRIGGERED_NO_TARGET;
				break;
		}
	}

	/**
    *  Clear the delayed branch. This must be done immediately after setting the
	 *  program counter to the target address.  This method has package visibility.
	 */
	 public static void clear() {
	  cache = null;
	  state = CLEARED;
	  branchTargetAddress = 0; 
	}

   /**
	 *  Restore the state that an instruction started with, when that instruction is undone.
	 *
	 *  @param oldState the State that record() returned when the instruction started
	 */
	 static void restore(State oldState) {
		cache = oldState;
		state = oldState.state;
		branchTargetAddress = oldState.branchTargetAddress;
	}

	/**
	 *  Record the state, to restore it with restore(State) when the instruction that starts now is undone.
	 *  This method has package visibility.
	 */
	static State record() {
		if (cache == null)
			cache = new State(state, branchTargetAddress);
		return cache;
	}

	/**
	 *  Whether an instruction that started in the recorded state was in a delay slot; false for no state.
	 *  This method has package visibility.
	 */
	static boolean isInDelaySlot(State recorded) {
		return recorded != null && (recorded.state == TRIGGERED || recorded.state == TRIGGERED_NO_TARGET);
	}
	
   /**
	 *  Return registration status.  Is false initially, true after register() is called
	 *  but becomes false after trigger() or clear() are called.  This method has package
	 *  visibility.
	 *
	 *  @return true if branch is registered but not triggered, false otherwise.
	 */

    static boolean isRegistered() {
	   return state == REGISTERED || state == REGISTERED_NO_TARGET;
	}
	
   /**
	 *  Return trigger status.  Is false initially, true after trigger() is called
	 *  but becomes false after clear() is called.  This method has package visibility.
    *
    *  @return true if branch is registered but not triggered, false otherwise.
	 */

   static boolean isTriggered() {
	   return state == TRIGGERED || state == TRIGGERED_NO_TARGET;
	}

	/**
	 *  Whether the registered or triggered branch has a target; a branch that is not taken has none.
	 *  This method has package visibility.
	 */
	static boolean hasBranchTarget() {
		return state == REGISTERED || state == TRIGGERED;
	}	


  /**
   *  Return branch target address.  This should be retrieved only to set the program
	*  counter at the end of the delay slot.  This method has package visibility.
	*
	*  Precondition: DelayedBranch.isTriggered() && DelayedBranch.hasBranchTarget()
	*
	*  @return Target address of the delayed branch.
	*/
	 static int getBranchTargetAddress() {
	    return branchTargetAddress;
	}
	
}  // DelayedBranch