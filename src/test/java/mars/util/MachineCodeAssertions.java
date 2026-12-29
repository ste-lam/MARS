package mars.util;

import static org.junit.jupiter.api.AssertionFailureBuilder.assertionFailure;

public final class MachineCodeAssertions {

    /**
     * The expected bits are grouped by the fields of the instruction format, e.g. "000010 00000100000000000000000001".
     * A failure shows the actual bits in the same groups: in a plain number nobody sees which field is wrong.
     */
    public static void assertMachineCode(String expected, int actual) {
        assertMachineCode(expected, actual, null);
    }

    public static void assertMachineCode(String expected, int actual, String message) {
        String expectedBits = expected.replace(" ", "");
        if (expectedBits.length() != 32)
            throw new IllegalArgumentException("not 32 but " + expectedBits.length() + " bits: " + expected);
        if (Integer.parseUnsignedInt(expectedBits, 2) != actual)
            assertionFailure().message(message).expected(expected).actual(groupLike(expected, actual)).buildAndThrow();
    }

    private static String groupLike(String expected, int actual) {
        StringBuilder grouped = new StringBuilder();
        int bit = 31;
        for (char c : expected.toCharArray()) {
            if (c == ' ') {
                grouped.append(' ');
            } else {
                grouped.append((actual >>> bit) & 1);
                bit--;
            }
        }
        return grouped.toString();
    }
}