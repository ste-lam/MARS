package mars.util;

import static org.junit.jupiter.api.AssertionFailureBuilder.assertionFailure;

/**
 * Assertions for the content of a register. A failure names the register and shows the bits, e.g.
 * "$t1 ==> expected: <0x0000000c (12)> but was: <0xdeadbeef (-559038737)>".
 */
public final class RegisterAssertions {

    private RegisterAssertions() {
    }

    public static void assertRegister(int expected, Cpu cpu, Cpu.Gpr register) {
        assertWord(expected, cpu.getRegister(register), register);
    }

    public static void assertRegister(int expected, Cpu cpu, Cpu.Fpr register) {
        assertWord(expected, cpu.getRegister(register), register);
    }

    public static void assertRegister(int expected, Cpu cpu, Cpu.Special register) {
        assertWord(expected, cpu.getRegister(register), register);
    }

    public static void assertRegister(int expected, Cpu cpu, Cpu.Cp0 register) {
        assertWord(expected, cpu.getRegister(register), register);
    }

    /** The double is in the given register, which has an even number, and in the next one. */
    public static void assertDouble(long expectedBits, Cpu cpu, Cpu.Fpr register) {
        long actualBits = cpu.getDouble(register);
        if (expectedBits != actualBits)
            assertionFailure().message("double in " + register)
                    .expected(doubleword(expectedBits)).actual(doubleword(actualBits)).buildAndThrow();
    }

    private static void assertWord(int expected, int actual, Enum<?> register) {
        if (expected != actual)
            assertionFailure().message(register.name()).expected(word(expected)).actual(word(actual)).buildAndThrow();
    }

    private static String word(int bits) {
        return String.format("0x%08x (%d)", bits, bits);
    }

    // grouped by the registers
    private static String doubleword(long bits) {
        return String.format("0x%08x_%08x", (int) (bits >>> 32), (int) bits);
    }
}