package mars;

import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static mars.util.Cpu.Cp0.BADVADDR;
import static mars.util.Cpu.Cp0.CAUSE;
import static mars.util.Cpu.Cp0.EPC;
import static mars.util.Cpu.Cp0.STATUS;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$v0;
import static mars.util.Cpu.Special.PC;
import static mars.util.InstructionSimulator.simulate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Instructions that raise or return from an exception, and the registers of coprocessor 0.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * All registers are 0xDEAD_BEEF before: this value in a failure means that the instruction did not write its result,
 * or that the test forgot an operand.
 * Expected values: MIPS32 specification, only the unknown syscall is behaviour of MARS.
 */
class BasicExceptionExecutionTest {

    // Cause register: ExcCode (bits 6..2) and two bits that are always 0; all higher bits are 0 here
    private static final int CAUSE_BREAKPOINT = 0b01001_00; // Bp, 9
    private static final int CAUSE_SYSCALL = 0b01000_00; // Sys, 8
    private static final int CAUSE_TRAP = 0b01101_00; // Tr, 13

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        cpu.fillRegisters(0xDEAD_BEEF);
    }

    @Test
    void breakRaisesAnException() {
        assertThrows(ProcessingException.class, () -> simulate("break"));
        assertEquals(CAUSE_BREAKPOINT, cpu.getRegister(CAUSE));
    }

    @Test
    void breakWithACodeRaisesAnException() {
        assertThrows(ProcessingException.class, () -> simulate("break", 100));
        assertEquals(CAUSE_BREAKPOINT, cpu.getRegister(CAUSE));
    }

    // MARS executes the services itself; there is none with the number 0
    @Test
    void syscallOfAnUnknownServiceRaisesAnException() {
        cpu.setRegister($v0, 0);
        assertThrows(ProcessingException.class, () -> simulate("syscall"));
        assertEquals(CAUSE_SYSCALL, cpu.getRegister(CAUSE));
    }

    @Test
    void mfc0() throws Exception {
        cpu.setRegister(BADVADDR, 0x12345678);
        simulate("mfc0", $t1.number, BADVADDR.number);
        assertEquals(0x12345678, cpu.getRegister($t1));
    }

    @Test
    void mtc0() throws Exception {
        cpu.setRegister($t1, 0x12345678);
        simulate("mtc0", $t1.number, BADVADDR.number);
        assertEquals(0x12345678, cpu.getRegister(BADVADDR));
    }

    @Test
    void eretContinuesAtEpc() throws Exception {
        cpu.setRegister(EPC, 0x00400010);
        simulate("eret");
        assertEquals(0x00400010, cpu.getRegister(PC));
    }

    // only EXL (bit 1) is cleared: once with all other bits 0, once with IM, UM and IE set
    @ParameterizedTest(name = "{0}  ->  {1}")
    @CsvSource(delimiter = '|', value = {
            "0x0002 | 0x0000",
            "0xff13 | 0xff11"
    })
    void eretClearsTheExceptionLevel(int before, int after) throws Exception {
        cpu.setRegister(STATUS, before);
        simulate("eret");
        assertEquals(after, cpu.getRegister(STATUS));
    }

    // what every exception sets, shown with teq: it traps if both values are equal

    @Test
    void exceptionReplacesTheOldCause() {
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        cpu.setRegister(CAUSE, 0b10010_00); // ExcCode 18: no bit in common with Tr
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        assertEquals(CAUSE_TRAP, cpu.getRegister(CAUSE));
    }

    @Test
    void epcIsTheAddressOfTheInstruction() {
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        cpu.setRegister(PC, 0x00400008); // during the execution it already points to the next instruction
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        assertEquals(0x00400004, cpu.getRegister(EPC));
    }

    @Test
    void exceptionLevelIsSet() {
        cpu.setRegister($t1, 5);
        cpu.setRegister($t2, 5);
        assertThrows(ProcessingException.class, () -> simulate("teq", $t1.number, $t2.number));
        // IM, 0, UM, 0, ERL, EXL, IE; after reset only EXL is different
        assertEquals(0b11111111_000_1_0_0_1_1, cpu.getRegister(STATUS));
    }
}