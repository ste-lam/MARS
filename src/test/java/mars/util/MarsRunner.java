package mars.util;

import mars.ErrorList;
import mars.ErrorMessage;
import mars.Globals;
import mars.MIPSprogram;
import mars.ProcessingException;
import mars.ProgramStatement;
import mars.Settings;
import mars.assembler.SourceLine;
import mars.simulator.Simulator;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static mars.util.Cpu.Special.PC;

/**
 * Assembles and runs MIPS source code.
 *
 * <pre>
 * MarsRunner runner = new MarsRunner();
 * runner.reset();
 * runner.assemble("addiu $t0, $t1, 1");
 * runner.cpu().setRegister($t1, 5);
 * runner.run();
 * runner.cpu().getRegister($t0);  // 6
 * </pre>
 *
 * Assembler and runtime errors are the {@link ProcessingException} of MARS.
 * MARS has only one machine, its state is static: all runners share it, tests must not run in parallel.
 */
public final class MarsRunner {
    private static final int MAX_STEPS = 1_000_000;

    static {
        Globals.initialize(false); // creates the settings
    }

    private boolean delayedBranching = false;
    private boolean pseudoInstructions = true;
    private boolean selfModifyingCode = false;
    private boolean resetNeeded = true;

    private Cpu cpu;
    private String source; // of the assembled program
    private boolean sourceHasPseudoInstructions;
    private MIPSprogram program;
    private List<ProgramStatement> statements = Collections.emptyList();
    private List<ErrorMessage> warnings = Collections.emptyList();
    private String output;

    public void setDelayedBranching(boolean delayedBranching) {
        this.delayedBranching = delayedBranching;
        resetNeeded = true;
    }

    public void setPseudoInstructions(boolean pseudoInstructions) {
        this.pseudoInstructions = pseudoInstructions;
    }

    public void setSelfModifyingCode(boolean selfModifyingCode) {
        this.selfModifyingCode = selfModifyingCode;
        resetNeeded = true;
    }

    public Cpu cpu() {
        if (cpu == null)
            throw new IllegalStateException("no cpu before the first reset()");
        return cpu;
    }

    /**
     * Applies delayed branching and self-modifying code and provides a new cpu, which can run one program.
     * A program that is already assembled can run again, its data has the initial values.
     */
    public void reset() {
        resetSettings();
        cpu = new Cpu();
        cpu.reset();
        resetNeeded = false;
        if (source != null)
            assembleAgain();
    }

    public void assemble(String source) throws ProcessingException {
        checkReset();
        // forget the previous program, also if this one has an error
        this.source = null;
        statements = Collections.emptyList();
        warnings = Collections.emptyList();
        load(source, pseudoInstructions);
        this.source = source;
        sourceHasPseudoInstructions = pseudoInstructions;
    }

    /** the assembled statements in address order */
    public List<ProgramStatement> statements() {
        return statements;
    }

    public List<ErrorMessage> warnings() {
        return warnings;
    }

    /** runs the assembled program from the current pc until it exits or ends */
    public void run() throws ProcessingException {
        PrintStream console = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true));
        try {
            checkReadyToRun();
            boolean ended = simulate(MAX_STEPS);
            if (!ended)
                throw new IllegalStateException("still running after " + MAX_STEPS + " steps");
        } finally {
            System.setOut(console);
            output = printed.toString();
            resetNeeded = true;
        }
    }

    public void executeNextInstruction() throws ProcessingException {
        checkReadyToRun();
        simulate(1);
    }

    /** what the last run printed */
    public String output() {
        return output;
    }

    private void resetSettings() {
        // Settings.reset cannot be used, as it loads the settings the user has saved in MARS
        for (int i = 0; i < Settings.defaultBooleanSettingsValues.length; i++)
            Globals.getSettings().setBooleanSettingNonPersistent(i, Settings.defaultBooleanSettingsValues[i]);
        Globals.getSettings().setBooleanSettingNonPersistent(Settings.DELAYED_BRANCHING_ENABLED, delayedBranching);
        Globals.getSettings().setBooleanSettingNonPersistent(Settings.SELF_MODIFYING_CODE_ENABLED, selfModifyingCode);
    }

    private void load(String source, boolean pseudoInstructions) throws ProcessingException {
        program = read(source);
        program.tokenize();
        List<MIPSprogram> allFiles = Collections.singletonList(program);
        ErrorList assemblerWarnings = program.assemble(allFiles, pseudoInstructions);
        warnings = assemblerWarnings.getErrorMessages();
        statements = program.getMachineList();
    }

    // MARS has no other way to restore the memory a program has changed
    private void assembleAgain() {
        try {
            load(source, sourceHasPseudoInstructions);
        } catch (ProcessingException e) {
            throw new IllegalStateException("the program was assembled without an error before", e);
        }
    }

    private void checkReset() {
        if (resetNeeded)
            throw new IllegalStateException("reset() is missing: the runner is new, a setting was changed or the cpu has already run a program");
    }

    private boolean hasInstructionAt(int address) {
        for (ProgramStatement statement : statements)
            if (statement.getAddress() == address)
                return true;
        return false;
    }

    private void checkReadyToRun() {
        checkReset();
        // MARS ends without an error here, a test would read the registers of a program that never ran
        if (!hasInstructionAt(cpu.getRegister(PC)))
            throw new IllegalStateException("no instruction at " + Binary.intToHexString(cpu.getRegister(PC)));
    }

    private boolean simulate(int maxSteps) throws ProcessingException {
        return Simulator.getInstance().simulate(program, cpu.getRegister(PC), maxSteps, new int[0], null);
    }

    /**
     * The tests keep their programs as strings, so that source and expected result can be read in one place.
     * MARS can only load a program from a file, a temporary file per test would be slower and could be left behind.
     */
    private static MIPSprogram read(String source) {
        // never read as a file: without a name the error report of MARS fails with a NullPointerException
        MIPSprogram program = new MIPSprogram() {
            @Override
            public String getFilename() {
                return "test.asm";
            }
        };
        List<SourceLine> lines = new ArrayList<>();
        for (String line : source.split("\n"))
            lines.add(new SourceLine(line, program, lines.size() + 1));
        program.setSourceLineList(lines);
        return program;
    }
}