package mars.util;

import mars.Globals;
import mars.mips.hardware.AddressErrorException;
import mars.mips.hardware.InvalidRegisterAccessException;

import java.util.OptionalInt;

import static org.junit.jupiter.api.AssertionFailureBuilder.assertionFailure;

/**
 * Assertions for what an instruction has changed: registers, memory and the target of a branch.
 * A failure names the place and shows the bits, e.g.
 * "$t1 ==> expected: <0x0000000c (12)> but was: <0xdeadbeef (-559038737)>".
 */
public final class StateAssertions {

    private StateAssertions() {
    }

    public static void assertRegister(int expected, Cpu cpu, Cpu.Gpr register) {
        assertWord(expected, cpu.getRegister(register), register.name());
    }

    public static void assertRegister(int expected, Cpu cpu, Cpu.Fpr register) {
        assertWord(expected, cpu.getRegister(register), register.name());
    }

    public static void assertRegister(int expected, Cpu cpu, Cpu.Special register) {
        assertWord(expected, cpu.getRegister(register), register.name());
    }

    public static void assertRegister(int expected, Cpu cpu, Cpu.Cp0 register) {
        assertWord(expected, cpu.getRegister(register), register.name());
    }

    /**
     * What every exception leaves behind: Cause with ExcCode and BD, EPC, and the bit EXL of Status.
     * The other bits of Status have to be as after {@link Cpu#reset()}.
     */
    public static void assertExceptionState(int expectedCause, int expectedEpc, Cpu cpu) {
        assertRegister(expectedCause, cpu, Cpu.Cp0.CAUSE);
        assertRegister(expectedEpc, cpu, Cpu.Cp0.EPC);
        assertRegister(0b11111111_000_1_0_0_1_1, cpu, Cpu.Cp0.STATUS); // IM, 0, UM, 0, ERL, EXL, IE
    }

    /** The condition codes are shown as bits, FCC0 is the last one. */
    public static void assertRegister(int expected, Cpu cpu, Cpu.Fcr register) {
        int actual = cpu.getRegister(register);
        if (expected != actual)
            assertionFailure().message(register.name()).expected(conditionCodes(expected)).actual(conditionCodes(actual)).buildAndThrow();
    }

    /** The two registers of a double: the given one, which has an even number, and the next one. */
    public static void assertRegisterPair(long expectedBits, Cpu cpu, Cpu.Fpr register) throws InvalidRegisterAccessException {
        long actualBits = cpu.getRegisterPair(register);
        if (expectedBits != actualBits)
            assertionFailure().message("double in " + register)
                    .expected(doubleword(expectedBits)).actual(doubleword(actualBits)).buildAndThrow();
    }

    /** the word at an aligned address */
    public static void assertMemory(int expected, int address) throws AddressErrorException {
        assertWord(expected, Globals.memory.getWord(address), String.format("memory at 0x%08x", address));
    }

    /** The branch is taken, the program continues at the address after the delay slot. */
    public static void assertBranchTarget(int expectedAddress, Cpu cpu) {
        OptionalInt target = cpu.getBranchTarget();
        if (!target.isPresent())
            assertionFailure().message("branch target").expected(address(expectedAddress)).actual("no branch").buildAndThrow();
        if (expectedAddress != target.getAsInt())
            assertionFailure().message("branch target").expected(address(expectedAddress)).actual(address(target.getAsInt())).buildAndThrow();
    }

    public static void assertNoBranch(Cpu cpu) {
        OptionalInt target = cpu.getBranchTarget();
        if (target.isPresent())
            assertionFailure().message("branch target").expected("no branch").actual(address(target.getAsInt())).buildAndThrow();
    }

    private static void assertWord(int expected, int actual, String place) {
        if (expected != actual)
            assertionFailure().message(place).expected(word(expected)).actual(word(actual)).buildAndThrow();
    }

    private static String word(int bits) {
        return String.format("0x%08x (%s)", bits, Integer.toString(bits));
    }

    private static String address(int address) {
        return String.format("0x%08x", address);
    }

    private static String conditionCodes(int bits) {
        return "0b" + Integer.toBinaryString(bits);
    }

    // grouped by the registers
    private static String doubleword(long bits) {
        return String.format("0x%08x_%08x", (int) (bits >>> 32), (int) bits);
    }
}