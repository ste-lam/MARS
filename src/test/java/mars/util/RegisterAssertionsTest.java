package mars.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

import static mars.util.Cpu.Cp0.CAUSE;
import static mars.util.Cpu.Fpr.$f1;
import static mars.util.Cpu.Fpr.$f2;
import static mars.util.Cpu.Gpr.$t1;
import static mars.util.Cpu.Special.HI;
import static mars.util.RegisterAssertions.assertDouble;
import static mars.util.RegisterAssertions.assertRegister;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RegisterAssertionsTest {

    private final Cpu cpu = new Cpu();

    @BeforeEach
    void reset() {
        cpu.reset();
    }

    @Test
    void sameContent() {
        cpu.setRegister($t1, -2);
        assertRegister(-2, cpu, $t1);
    }

    @Test
    void differenceInAGeneralPurposeRegister() {
        cpu.setRegister($t1, -2);
        AssertionFailedError error = assertThrows(AssertionFailedError.class, () -> assertRegister(12, cpu, $t1));
        assertEquals("$t1 ==> expected: <0x0000000c (12)> but was: <0xfffffffe (-2)>", error.getMessage());
    }

    @Test
    void differenceInAFloatingPointRegister() {
        cpu.setRegister($f1, 0x3f800000);
        AssertionFailedError error = assertThrows(AssertionFailedError.class, () -> assertRegister(1, cpu, $f1));
        assertEquals("$f1 ==> expected: <0x00000001 (1)> but was: <0x3f800000 (1065353216)>", error.getMessage());
    }

    @Test
    void differenceInASpecialRegister() {
        cpu.setRegister(HI, 2);
        AssertionFailedError error = assertThrows(AssertionFailedError.class, () -> assertRegister(1, cpu, HI));
        assertEquals("HI ==> expected: <0x00000001 (1)> but was: <0x00000002 (2)>", error.getMessage());
    }

    @Test
    void differenceInACoprocessor0Register() {
        cpu.setRegister(CAUSE, 2);
        AssertionFailedError error = assertThrows(AssertionFailedError.class, () -> assertRegister(1, cpu, CAUSE));
        assertEquals("CAUSE ==> expected: <0x00000001 (1)> but was: <0x00000002 (2)>", error.getMessage());
    }

    @Test
    void sameDouble() {
        cpu.setDouble($f2, 0xbff80000_00000001L);
        assertDouble(0xbff80000_00000001L, cpu, $f2);
    }

    // only the low word is different
    @Test
    void differenceInADouble() {
        cpu.setDouble($f2, 0xbff80000_80000001L);
        AssertionFailedError error = assertThrows(AssertionFailedError.class, () -> assertDouble(0xbff80000_00000001L, cpu, $f2));
        assertEquals("double in $f2 ==> expected: <0xbff80000_00000001> but was: <0xbff80000_80000001>", error.getMessage());
    }
}