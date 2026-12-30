package mars.util;

import java.util.Arrays;

/**
 * The instruction formats of MIPS32, given by the widths of their fields.
 * MIPS32 has names only for J, I and R. The others are variants for a few instructions and are named after them.
 */
public enum InstructionFormat {
    J(6, 26),                                 // opcode instr_index
    I(6, 5, 5, 16),                           // opcode rs rt immediate
    R(6, 5, 5, 5, 5, 6),                      // opcode rs rt rd sa function, opcode fmt ft fs fd function
    TRAP(6, 5, 5, 10, 6),                     // opcode rs rt code function
    BREAK(6, 20, 6),                          // opcode code function
    ERET(6, 1, 19, 6),                        // opcode CO 0 function
    BC1(6, 5, 3, 1, 1, 16),                   // opcode BC cc nd tf offset
    CONDITIONAL_MOVE(6, 5, 3, 1, 1, 5, 5, 6), // opcode rs/fmt cc 0 tf rd/fs 0/fd function
    COMPARE(6, 5, 5, 5, 3, 2, 2, 4),          // opcode fmt ft fs cc 0 FC cond
    COPROCESSOR_0_MOVE(6, 5, 5, 5, 8, 3),     // opcode operation rt rd 0 sel
    COPROCESSOR_1_MOVE(6, 5, 5, 5, 11);       // opcode operation rt fs 0

    private final int[] widths;

    InstructionFormat(int... widths) {
        this.widths = widths;
    }

    boolean matches(String fields) {
        int[] actual = Arrays.stream(fields.split(" ")).mapToInt(String::length).toArray();
        return Arrays.equals(widths, actual);
    }

    /** e.g. "I with fields of [6, 5, 5, 16] bits" */
    @Override
    public String toString() {
        return name() + " with fields of " + Arrays.toString(widths) + " bits";
    }
}