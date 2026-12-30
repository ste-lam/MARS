package mars.util;

import static org.junit.jupiter.api.AssertionFailureBuilder.assertionFailure;

public final class MachineCodeAssertions {

    /** A failure shows the actual bits in the fields of the expected ones: in a plain number nobody sees which field is wrong. */
    public static void assertMachineCode(MachineCode expected, int actual) {
        assertMachineCode(expected, actual, null);
    }

    public static void assertMachineCode(MachineCode expected, int actual, String message) {
        if (expected.bits() != actual)
            assertionFailure().message(message).expected(expected).actual(expected.groupLikeThis(actual)).buildAndThrow();
    }
}