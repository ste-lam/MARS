package mars.util;

import static org.junit.jupiter.api.AssertionFailureBuilder.assertionFailure;

public final class MachineCodeAssertions {

    /** A failure names the different fields and shows the bits in the fields: in a plain number nobody sees what is wrong. */
    public static void assertMachineCode(MachineCode expected, int actual) {
        assertMachineCode(expected, actual, "");
    }

    public static void assertMachineCode(MachineCode expected, int actual, String message) {
        if (expected.bits() != actual) {
            String fields = String.join(", ", expected.differentFields(actual));
            assertionFailure().message(message.isEmpty() ? fields : message + ": " + fields)
                    .expected(expected).actual(expected.groupLikeThis(actual)).buildAndThrow();
        }
    }
}