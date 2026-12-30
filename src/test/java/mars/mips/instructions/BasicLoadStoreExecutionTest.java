package mars.mips.instructions;

import mars.Globals;
import mars.ProcessingException;
import mars.util.Bits;
import mars.util.Cpu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static mars.Settings.DELAYED_BRANCHING_ENABLED;
import static mars.util.Cpu.Cp0.BADVADDR;
import static mars.util.Cpu.Cp0.CAUSE;
import static mars.util.Cpu.Cp0.EPC;
import static mars.util.Cpu.Cp0.STATUS;
import static mars.util.Cpu.Fpr.$f1;
import static mars.util.Cpu.Fpr.$f2;
import static mars.util.Cpu.Fpr.$f3;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Gpr.$t2;
import static mars.util.Cpu.Gpr.$t3;
import static mars.util.Cpu.Gpr.$zero;
import static mars.util.Cpu.Special.PC;
import static mars.util.InstructionSimulator.simulate;
import static mars.util.StateAssertions.assertMemory;
import static mars.util.StateAssertions.assertRegister;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Loads and stores, with their address errors.
 * The result of the simulation code in the InstructionSet, without assembler and simulator.
 * The tables have the result first, then the address. The offset is -100, the base register is
 * 100 above the address. The tests ...Offset have the limits of the offset.
 * The general purpose and floating point registers, hi and lo are 0xDEAD_BEEF before: this value in a failure means
 * that the instruction did not write its result, or that the test forgot an operand.
 * PC already points to the next instruction during the execution, EPC is the address of the instruction itself.
 * Expected values: MIPS32 specification, not MARS. Checked with qemu-mips, except for the registers of coprocessor 0.
 */
class BasicLoadStoreExecutionTest {

    // Cause register: ExcCode (bits 6..2) and two bits that are always 0; all higher bits are 0 here
    private static final int CAUSE_LOAD_ADDRESS = 0b00100_00;  // AdEL, 4
    private static final int CAUSE_STORE_ADDRESS = 0b00101_00; // AdES, 5
    // the same with BD (bit 31), for an instruction in a delay slot
    private static final int CAUSE_LOAD_ADDRESS_IN_A_DELAY_SLOT = 0b1_000000000000000000000000_00100_00;  // AdEL, 4
    private static final int CAUSE_STORE_ADDRESS_IN_A_DELAY_SLOT = 0b1_000000000000000000000000_00101_00; // AdES, 5

    // Status register as after the reset, only EXL is set by the exception: IM, 0, UM, 0, ERL, EXL, IE
    private static final int STATUS_WITH_EXL = 0b11111111_000_1_0_0_1_1;

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
        cpu.fillRegisters(0xDEAD_BEEF);
        // a MIPS processor always has a delay slot, in MARS it is a setting
        Globals.getSettings().setBooleanSettingNonPersistent(DELAYED_BRANCHING_ENABLED, true);
        Globals.memory.clear();
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x00000001 | 0x10010004", // smallest positive byte
            "0x0000007f | 0x10010005", // largest positive byte
            "0xffffff80 | 0x10010006", // first byte with the sign bit
            "0xffffffff | 0x10010007"  // all bits set
    })
    void lb(@Bits int result, int address) throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t2, address + 100);
        simulate("lb", $t1.number, -100, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void lbOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("lb", $t1.number, offset, $t2.number);
        assertRegister(0x00000044, cpu, $t1);
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x00000001 | 0x10010004", // smallest positive byte
            "0x0000007f | 0x10010005", // largest positive byte
            "0x00000080 | 0x10010006", // first byte with the sign bit
            "0x000000ff | 0x10010007"  // all bits set
    })
    void lbu(@Bits int result, int address) throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t2, address + 100);
        simulate("lbu", $t1.number, -100, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void lbuOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("lbu", $t1.number, offset, $t2.number);
        assertRegister(0x00000044, cpu, $t1);
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x00007f01 | 0x10010004", // lower half, without the sign bit
            "0xffffff80 | 0x10010006"  // upper half, with the sign bit
    })
    void lh(@Bits int result, int address) throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t2, address + 100);
        simulate("lh", $t1.number, -100, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    // only bit 0 set
    @Test
    void lhFromAMisalignedAddress() throws Exception {
        cpu.setRegister($t2, 0x10010001 + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("lh", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(0x10010001, cpu, BADVADDR);
    }

    @Test
    void lhFromAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lh", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void lhOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("lh", $t1.number, offset, $t2.number);
        assertRegister(0x00003344, cpu, $t1);
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x00007f01 | 0x10010004", // lower half, without the sign bit
            "0x0000ff80 | 0x10010006"  // upper half, with the sign bit
    })
    void lhu(@Bits int result, int address) throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t2, address + 100);
        simulate("lhu", $t1.number, -100, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    // only bit 0 set
    @Test
    void lhuFromAMisalignedAddress() throws Exception {
        cpu.setRegister($t2, 0x10010001 + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("lhu", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(0x10010001, cpu, BADVADDR);
    }

    @Test
    void lhuFromAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lhu", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void lhuOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("lhu", $t1.number, offset, $t2.number);
        assertRegister(0x00003344, cpu, $t1);
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    @Test
    void lw() throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("lw", $t1.number, -100, $t2.number);
        assertRegister(0xff807f01, cpu, $t1);
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void lwFromAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("lw", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(address, cpu, BADVADDR);
    }

    @Test
    void lwFromAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lw", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void lwOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("lw", $t1.number, offset, $t2.number);
        assertRegister(0x11223344, cpu, $t1);
    }

    // the word at 0x10010004 has the bytes 01 7f 80 ff (little endian)
    @Test
    void ll() throws Exception {
        Globals.memory.setWord(0x10010000, 0x11111111);
        Globals.memory.setWord(0x10010004, 0xff807f01);
        Globals.memory.setWord(0x10010008, 0x22222222);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("ll", $t1.number, -100, $t2.number);
        assertRegister(0xff807f01, cpu, $t1);
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void llFromAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("ll", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(address, cpu, BADVADDR);
    }

    @Test
    void llFromAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("ll", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void llOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("ll", $t1.number, offset, $t2.number);
        assertRegister(0x11223344, cpu, $t1);
    }

    // $t1 is 0x55667788 before, each position in the word
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x44667788 | 0x10010004", // only the highest byte is loaded
            "0x33447788 | 0x10010005", // two bytes
            "0x22334488 | 0x10010006", // three bytes
            "0x11223344 | 0x10010007"  // the whole word
    })
    void lwl(int result, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667788);
        cpu.setRegister($t2, address + 100);
        simulate("lwl", $t1.number, -100, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    // the address of the highest byte: the whole word is loaded
    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void lwlOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010007 - offset);
        simulate("lwl", $t1.number, offset, $t2.number);
        assertRegister(0x11223344, cpu, $t1);
    }

    // $t1 is 0x55667788 before, each position in the word
    // result | address
    @ParameterizedTest(name = "[address={1}]  ->  result={0}")
    @CsvSource(delimiter = '|', value = {
            "0x11223344 | 0x10010004", // the whole word
            "0x55112233 | 0x10010005", // three bytes
            "0x55661122 | 0x10010006", // two bytes
            "0x55667711 | 0x10010007"  // only the lowest byte is loaded
    })
    void lwr(int result, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667788);
        cpu.setRegister($t2, address + 100);
        simulate("lwr", $t1.number, -100, $t2.number);
        assertRegister(result, cpu, $t1);
    }

    // the address of the lowest byte: the whole word is loaded
    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void lwrOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("lwr", $t1.number, offset, $t2.number);
        assertRegister(0x11223344, cpu, $t1);
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    // word | address
    @ParameterizedTest(name = "[address={1}]  ->  {0}")
    @CsvSource(delimiter = '|', value = {
            "0x11223378 | 0x10010004", // byte 0
            "0x11227844 | 0x10010005", // byte 1
            "0x11783344 | 0x10010006", // byte 2
            "0x78223344 | 0x10010007"  // byte 3
    })
    void sb(int word, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, address + 100);
        simulate("sb", $t1.number, -100, $t2.number);
        assertMemory(word, 0x10010004);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void sbOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("sb", $t1.number, offset, $t2.number);
        assertMemory(0x11223378, 0x10010004);
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    // word | address
    @ParameterizedTest(name = "[address={1}]  ->  {0}")
    @CsvSource(delimiter = '|', value = {
            "0x11227778 | 0x10010004", // lower half
            "0x77783344 | 0x10010006"  // upper half
    })
    void sh(int word, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, address + 100);
        simulate("sh", $t1.number, -100, $t2.number);
        assertMemory(word, 0x10010004);
    }

    // only bit 0 set
    @Test
    void shToAMisalignedAddress() throws Exception {
        cpu.setRegister($t2, 0x10010001 + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("sh", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(0x10010001, cpu, BADVADDR);
    }

    @Test
    void shToAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sh", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void shOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("sh", $t1.number, offset, $t2.number);
        assertMemory(0x11227778, 0x10010004);
    }

    // the word at 0x10010004 is 0x11223344 before
    @Test
    void sw() throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("sw", $t1.number, -100, $t2.number);
        assertMemory(0x55667778, 0x10010004);
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void swToAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("sw", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(address, cpu, BADVADDR);
    }

    @Test
    void swToAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sw", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void swOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("sw", $t1.number, offset, $t2.number);
        assertMemory(0x55667778, 0x10010004);
    }

    // the word at 0x10010004 is 0x11223344 before; without ll the result of sc is UNPREDICTABLE
    @Test
    void scAfterLl() throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("ll", $t3.number, -100, $t2.number);
        simulate("sc", $t1.number, -100, $t2.number);
        assertMemory(0x55667778, 0x10010004);
    }

    // MARS has only one processor, so nothing can come between ll and sc
    @Test
    void scAfterLlReportsSuccess() throws Exception {
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("ll", $t3.number, -100, $t2.number);
        simulate("sc", $t1.number, -100, $t2.number);
        assertRegister(1, cpu, $t1);
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void scToAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("sc", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(address, cpu, BADVADDR);
    }

    @Test
    void scToAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sc", $t1.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void scOffset(int offset) throws Exception {
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("ll", $t3.number, offset, $t2.number);
        simulate("sc", $t1.number, offset, $t2.number);
        assertMemory(0x55667778, 0x10010004);
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    // word | address
    @ParameterizedTest(name = "[address={1}]  ->  {0}")
    @CsvSource(delimiter = '|', value = {
            "0x11223355 | 0x10010004", // only the highest byte of the register
            "0x11225566 | 0x10010005", // two bytes
            "0x11556677 | 0x10010006", // three bytes
            "0x55667778 | 0x10010007"  // the whole register
    })
    void swl(int word, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, address + 100);
        simulate("swl", $t1.number, -100, $t2.number);
        assertMemory(word, 0x10010004);
    }

    // only one byte is stored, three more would reach the word below
    @Test
    void swlLeavesTheWordBelowUnchanged() throws Exception {
        Globals.memory.setWord(0x10010000, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 + 100);
        simulate("swl", $t1.number, -100, $t2.number);
        assertMemory(0x11223344, 0x10010000);
    }

    // the address of the highest byte: the whole register is stored
    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void swlOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010007 - offset);
        simulate("swl", $t1.number, offset, $t2.number);
        assertMemory(0x55667778, 0x10010004);
    }

    // the word at 0x10010004 is 0x11223344 before; bytes that are not stored keep their value
    // word | address
    @ParameterizedTest(name = "[address={1}]  ->  {0}")
    @CsvSource(delimiter = '|', value = {
            "0x55667778 | 0x10010004", // the whole register
            "0x66777844 | 0x10010005", // three bytes
            "0x77783344 | 0x10010006", // two bytes
            "0x78223344 | 0x10010007"  // only the lowest byte of the register
    })
    void swr(int word, int address) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, address + 100);
        simulate("swr", $t1.number, -100, $t2.number);
        assertMemory(word, 0x10010004);
    }

    // only one byte is stored, three more would reach the word above
    @Test
    void swrLeavesTheWordAboveUnchanged() throws Exception {
        Globals.memory.setWord(0x10010008, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010007 + 100);
        simulate("swr", $t1.number, -100, $t2.number);
        assertMemory(0x11223344, 0x10010008);
    }

    // the address of the lowest byte: the whole register is stored
    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void swrOffset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t1, 0x55667778);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("swr", $t1.number, offset, $t2.number);
        assertMemory(0x55667778, 0x10010004);
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void lwc1FromAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("lwc1", $f1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(address, cpu, BADVADDR);
    }

    @Test
    void lwc1FromAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("lwc1", $f1.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    // the bits are not changed: this value is a NaN, a conversion to float and back could replace it by 0x7fc00000
    @Test
    void lwc1() throws Exception {
        Globals.memory.setWord(0x10010000, 0x7f800001);
        cpu.setRegister($t2, 0x10010000 + 100);
        simulate("lwc1", $f1.number, -100, $t2.number);
        assertRegister(0x7f800001, cpu, $f1);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void lwc1Offset(int offset) throws Exception {
        Globals.memory.setWord(0x10010004, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("lwc1", $f1.number, offset, $t2.number);
        assertRegister(0x11223344, cpu, $f1);
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002", // only bit 1 set
            "0x10010004"  // only bit 2 set: aligned for a word, not for a doubleword
    })
    void ldc1FromAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("ldc1", $f2.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(address, cpu, BADVADDR);
    }

    @Test
    void ldc1FromAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("ldc1", $f2.number, -100, $t2.number));
        assertRegister(CAUSE_LOAD_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    // the register with the even number gets the low word (little endian)
    @Test
    void ldc1() throws Exception {
        Globals.memory.setWord(0x10010000, 0x11223344);
        Globals.memory.setWord(0x10010004, 0x55667788);
        cpu.setRegister($t2, 0x10010000 + 100);
        simulate("ldc1", $f2.number, -100, $t2.number);
        assertRegister(0x11223344, cpu, $f2);
        assertRegister(0x55667788, cpu, $f3);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void ldc1Offset(int offset) throws Exception {
        Globals.memory.setWord(0x10010008, 0x11223344);
        Globals.memory.setWord(0x1001000c, 0x55667788);
        cpu.setRegister($t2, 0x10010008 - offset);
        simulate("ldc1", $f2.number, offset, $t2.number);
        assertRegister(0x11223344, cpu, $f2);
        assertRegister(0x55667788, cpu, $f3);
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002"  // only bit 1 set
    })
    void swc1ToAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("swc1", $f1.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(address, cpu, BADVADDR);
    }

    @Test
    void swc1ToAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("swc1", $f1.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    // the bits are not changed: this value is a NaN, a conversion to float and back could replace it by 0x7fc00000
    @Test
    void swc1() throws Exception {
        cpu.setRegister($f1, 0x7f800001);
        cpu.setRegister($t2, 0x10010000 + 100);
        simulate("swc1", $f1.number, -100, $t2.number);
        assertMemory(0x7f800001, 0x10010000);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void swc1Offset(int offset) throws Exception {
        cpu.setRegister($f1, 0x11223344);
        cpu.setRegister($t2, 0x10010004 - offset);
        simulate("swc1", $f1.number, offset, $t2.number);
        assertMemory(0x11223344, 0x10010004);
    }

    // address
    @ParameterizedTest(name = "[address={0}]")
    @CsvSource(delimiter = '|', value = {
            "0x10010001", // only bit 0 set
            "0x10010002", // only bit 1 set
            "0x10010004"  // only bit 2 set: aligned for a word, not for a doubleword
    })
    void sdc1ToAMisalignedAddress(int address) throws Exception {
        cpu.setRegister($t2, address + 100);
        cpu.setRegister(PC, 0x00400008);
        assertThrows(ProcessingException.class, () -> simulate("sdc1", $f2.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS, cpu, CAUSE);
        assertRegister(0x00400004, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
        assertRegister(address, cpu, BADVADDR);
    }

    @Test
    void sdc1ToAMisalignedAddressInADelaySlot() throws Exception {
        cpu.setRegister(PC, 0x00400004);
        simulate("beq", $zero.number, $zero.number, 2);
        cpu.enterDelaySlot(); // PC is 0x00400008
        cpu.setRegister($t2, 0x10010001 + 100);
        assertThrows(ProcessingException.class, () -> simulate("sdc1", $f2.number, -100, $t2.number));
        assertRegister(CAUSE_STORE_ADDRESS_IN_A_DELAY_SLOT, cpu, CAUSE);
        assertRegister(0x00400000, cpu, EPC);
        assertRegister(STATUS_WITH_EXL, cpu, STATUS);
    }

    // the low word is in the register with the even number (little endian)
    @Test
    void sdc1() throws Exception {
        cpu.setRegister($f2, 0x11223344);
        cpu.setRegister($f3, 0x55667788);
        cpu.setRegister($t2, 0x10010000 + 100);
        simulate("sdc1", $f2.number, -100, $t2.number);
        assertMemory(0x11223344, 0x10010000);
        assertMemory(0x55667788, 0x10010004);
    }

    @ParameterizedTest(name = "[offset={0}]")
    @ValueSource(ints = {
            -32768, // smallest offset
            32767   // largest offset
    })
    void sdc1Offset(int offset) throws Exception {
        cpu.setRegister($f2, 0x11223344);
        cpu.setRegister($f3, 0x55667788);
        cpu.setRegister($t2, 0x10010008 - offset);
        simulate("sdc1", $f2.number, offset, $t2.number);
        assertMemory(0x11223344, 0x10010008);
        assertMemory(0x55667788, 0x1001000c);
    }
}