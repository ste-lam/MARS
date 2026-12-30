package mars.util;

/**
 * The 32 bits of an instruction, grouped by the fields of its format, e.g. "000010 00000100000000000000000001".
 * JUnit creates it from the text in the table of a parameterized test.
 */
public final class MachineCode {

    private final String fields;
    private final int bits;

    public MachineCode(String fields) {
        String digits = fields.replace(" ", "");
        if (digits.length() != 32)
            throw new IllegalArgumentException("not 32 but " + digits.length() + " bits: " + fields);
        this.fields = fields;
        this.bits = Integer.parseUnsignedInt(digits, 2);
    }

    int bits() {
        return bits;
    }

    /** other bits in the same groups */
    String groupLikeThis(int otherBits) {
        StringBuilder grouped = new StringBuilder();
        int bit = 31;
        for (char c : fields.toCharArray()) {
            if (c == ' ') {
                grouped.append(' ');
            } else {
                grouped.append((otherBits >>> bit) & 1);
                bit--;
            }
        }
        return grouped.toString();
    }

    @Override
    public String toString() {
        return fields;
    }
}