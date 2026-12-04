// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.ui;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.SwingUtilities;

import team.riscv.cpu.Processor;
import team.riscv.memory.DataMemory;
import team.riscv.model.Instruction;
import team.riscv.model.Instruction.Operation;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.model.ProcessorSnapshot.Status;
import team.riscv.parser.AssemblyParser;
import team.riscv.parser.ExamplePrograms;
import team.riscv.ui.CustomDatapathPanel.Focus;

/**
 * Member 2 checks for the XWSUM datapath view. Runs headless:
 * java -Djava.awt.headless=true -cp build/classes;build/test-classes team.riscv.ui.DatapathChecks
 */
public final class DatapathChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            idleViews();
            followsTheExample();
            exStepsPlayInOrder();
            picksTheMostInterestingStage();
            followsMac();
            zeroDestinationsDiscardResults();
            painting();
        });
        System.out.println("PASS: " + checks + " datapath checks.");
    }

    private static void idleViews() {
        CustomDatapathPanel panel = new CustomDatapathPanel();
        check(panel.focus() == Focus.NONE, "Nothing is highlighted before a program runs");
        Instruction template = panel.shownInstruction();
        check(template.operation() == Operation.XWSUM && template.rd() == 3 && template.rs1() == 1 && template.rs2() == 2,
                "With no program, the encoding shows xwsum x3, x1, x2");

        panel.setProgram(parse("addi x1, x0, 1"));
        check(panel.explanationText().contains("has no custom instruction"), "Explains that the program has no custom instruction");

        panel.setProgram(parse("addi x1, x0, 1\nxwsum x7, x5, x6"));
        Instruction first = panel.shownInstruction();
        check(first.rd() == 7 && first.rs1() == 5 && first.rs2() == 6, "Shows the program's own XWSUM before running");
        check(panel.explanationText().contains("XWSUM x7, x5, x6"), "Names the instruction to watch");
    }

    /** Follow the comparison example cycle by cycle, as the app does. */
    private static void followsTheExample() {
        List<Focus> seen = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        CustomDatapathPanel panel = new CustomDatapathPanel();
        boolean sawStall = false;
        boolean[] stall = {false};
        run(ExamplePrograms.ALL.get(5).source(), panel, s -> {
            if (seen.isEmpty() || seen.get(seen.size() - 1) != panel.focus()) seen.add(panel.focus());
            texts.add(panel.explanationText());
            if (panel.focus() == Focus.ID && s.stages().get(1).stalled()) {
                stall[0] = true;
                check(panel.explanationText().contains("Waiting for x2"), "Stall explanation names the register");
            }
        });
        sawStall = stall[0];
        check(seen.equals(List.of(Focus.NONE, Focus.IF, Focus.ID, Focus.EX, Focus.MEM, Focus.WB)),
                "XWSUM is followed through IF, ID, EX, MEM, WB in order: " + seen);
        check(sawStall, "The ID stall is shown");
        String all = String.join("\n", texts);
        check(all.contains("0x0020818B"), "IF shows the machine word");
        check(all.contains("0001011") && all.contains("CustomSel = 1"), "ID explains the custom-0 decode");
        check(all.contains("x1 = 20") && all.contains("x2 = 10"), "ID shows the values read");
        check(all.contains("10 → 20") && all.contains("20 + 10 = 30") && all.contains("20 + 30 = 50"),
                "EX shows shift, triple and sum with real values");
        check(all.contains("does not read or write data memory"), "MEM explains the pass-through");
        check(all.contains("x3 ← 50"), "WB shows the register write");
    }

    private static void exStepsPlayInOrder() {
        CustomDatapathPanel panel = new CustomDatapathPanel();
        Processor cpu = new Processor(new DataMemory());
        List<Instruction> program = parse("xwsum x3, x1, x2");
        cpu.loadProgram(program);
        panel.setProgram(program);
        ProcessorSnapshot s = cpu.step();          // IF
        panel.showSnapshot(s);
        s = cpu.step();                            // ID
        panel.showSnapshot(s);
        s = cpu.step();                            // EX
        panel.showSnapshot(s);
        check(panel.focus() == Focus.EX, "Focus is EX");
        // The panel is not on screen in this test, so the steps complete immediately.
        check(panel.exPhase() == 3, "Off-screen, EX shows all three steps at once");
        panel.finishAnimation();
        check(panel.explanationText().contains("1)") && panel.explanationText().contains("3)"), "All three EX steps listed");
        s = cpu.step();
        panel.showSnapshot(s);
        check(panel.focus() == Focus.MEM && panel.exPhase() == 3, "Leaving EX ends the animation");
        panel.setProgram(program);
        check(panel.focus() == Focus.NONE, "Loading a program clears the view");
    }

    private static void picksTheMostInterestingStage() {
        // Two independent XWSUMs: when one is in EX and the other in ID, EX is shown.
        CustomDatapathPanel panel = new CustomDatapathPanel();
        boolean[] overlap = {false};
        run("xwsum x3, x1, x2\nxwsum x4, x1, x2", panel, s -> {
            boolean exHasX = isXwsum(s, 2), idHasX = isXwsum(s, 1);
            if (exHasX && idHasX) {
                overlap[0] = true;
                check(panel.focus() == Focus.EX && panel.shownInstruction().rd() == 3, "EX is preferred over ID");
            }
        });
        check(overlap[0], "Two XWSUMs overlap in the pipeline");
    }

    /** MAC: three register reads, multiply, accumulate; the accumulator note only when it is the cause. */
    private static void followsMac() {
        CustomDatapathPanel panel = new CustomDatapathPanel();
        panel.setProgram(parse("addi x1, x0, 1\nmac x10, x5, x6"));
        check(panel.shownInstruction().operation() == Operation.MAC, "A MAC program shows MAC before running");

        List<String> texts = new ArrayList<>();
        List<Focus> seen = new ArrayList<>();
        run("addi x5, x0, 6\naddi x6, x0, 7\naddi x10, x0, 8\nmac x10, x5, x6", panel, s -> {
            if (seen.isEmpty() || seen.get(seen.size() - 1) != panel.focus()) seen.add(panel.focus());
            texts.add(panel.explanationText());
        });
        check(seen.equals(List.of(Focus.NONE, Focus.IF, Focus.ID, Focus.EX, Focus.MEM, Focus.WB)), "MAC followed in order");
        String all = String.join("\n", texts);
        check(all.contains("funct3 = 001 selects MAC"), "ID explains funct3 selects MAC");
        check(all.contains("x10 is MAC's accumulator"), "Accumulator stall is explained when x10 is the cause");
        check(all.contains("accumulator x10 = 8"), "ID shows the third register read");
        check(all.contains("6 × 7 = 42") && all.contains("8 + 42 = 50"), "EX shows multiply and accumulate");
        check(all.contains("x10 ← 50"), "WB writes the accumulator");

        // Waiting for rs2, not the accumulator: no accumulator note.
        List<String> other = new ArrayList<>();
        run("addi x6, x0, 7\nmac x10, x5, x6", panel, s -> other.add(panel.explanationText()));
        String joined = String.join("\n", other);
        check(joined.contains("Waiting for x6") && !joined.contains("MAC's accumulator"),
                "No accumulator note when MAC waits for x6");

        // The chooser switches the idle view between the two instructions.
        panel.setProgram(parse("addi x1, x0, 1"));
        panel.prefer(Operation.MAC);
        check(panel.shownInstruction().operation() == Operation.MAC, "Show: MAC");
        panel.prefer(Operation.XWSUM);
        check(panel.shownInstruction().operation() == Operation.XWSUM, "Show: XWSUM");
    }

    private static void painting() {
        CustomDatapathPanel panel = new CustomDatapathPanel();
        panel.setSize(1200, 760);
        layout(panel);
        BufferedImage image = new BufferedImage(1200, 760, BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());                       // idle
        run(ExamplePrograms.ALL.get(5).source(), panel,
                s -> panel.paint(image.getGraphics()));          // every stage, including the stall
        run(ExamplePrograms.ALL.get(7).source(), panel,
                s -> panel.paint(image.getGraphics()));          // MAC dot product, every cycle
        // Large and odd values must not break the drawing.
        panel.setProgram(parse("xwsum x31, x30, x29"));
        panel.paint(image.getGraphics());
        panel.setProgram(parse("mac x31, x30, x29"));
        panel.paint(image.getGraphics());
        check(true, "Painting every state works");
    }

    /** x0 suppresses register-write control for both custom operations, but they still retire. */
    private static void zeroDestinationsDiscardResults() {
        for (String operation : new String[] {"xwsum", "mac"}) {
            CustomDatapathPanel panel = new CustomDatapathPanel();
            List<String> descriptions = new ArrayList<>();
            int expected = operation.equals("xwsum") ? 20 : 25;
            run("addi x1, x0, 5\n" + operation + " x0, x1, x1", panel, state -> {
                if (panel.focus() != Focus.NONE) {
                    check(!panel.registerWriteEnabled(), operation + " disables the register-write path to x0");
                    descriptions.add(panel.explanationText());
                }
                check(state.registers()[0] == 0 && !state.registerWrites().containsKey(0), operation + " never writes x0");
                if (state.status() == Status.FINISHED) {
                    check(state.completedInstructions() == 2, "Discarding the result still retires the instruction");
                    check(panel.focus() == Focus.WB, "Custom result is displayed at write-back");
                    check(panel.explanationText().contains("Result " + expected + " discarded; x0 remains 0"),
                            operation + " explains the discarded computed result");
                    check(!panel.explanationText().contains("x0 ←"), "No false claim that x0 changed");
                    panel.setSize(1200, 760);
                    layout(panel);
                    BufferedImage image = new BufferedImage(1200, 760, BufferedImage.TYPE_INT_RGB);
                    java.awt.Graphics2D graphics = image.createGraphics();
                    panel.paint(graphics);
                    graphics.dispose();
                }
            });
            check(String.join("\n", descriptions).contains("register write off because the destination is x0"),
                    operation + " explains x0 suppression during decode too");
        }
    }

    // ---- helpers ----

    private static boolean isXwsum(ProcessorSnapshot s, int stage) {
        Instruction i = s.stages().get(stage).instruction();
        return i != null && i.operation() == Operation.XWSUM;
    }

    /** Runs the program, showing each snapshot on the panel and then calling afterEach. */
    private static void run(String source, CustomDatapathPanel panel,
                            java.util.function.Consumer<ProcessorSnapshot> afterEach) {
        Processor cpu = new Processor(new DataMemory());
        List<Instruction> program = parse(source);
        cpu.loadProgram(program);
        panel.setProgram(program);
        ProcessorSnapshot s = cpu.snapshot();
        panel.showSnapshot(s);
        afterEach.accept(s);
        while (s.status() != Status.FINISHED) {
            s = cpu.step();
            if (s.status() == Status.ERROR) throw new AssertionError(s.message());
            panel.showSnapshot(s);
            afterEach.accept(s);
        }
    }

    private static List<Instruction> parse(String source) {
        return AssemblyParser.parse(source).instructions();
    }

    private static void layout(java.awt.Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof java.awt.Container c) layout(c);
        }
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError("FAILED: " + name);
    }
}
