// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.ui;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.SwingUtilities;

import team.riscv.cpu.Processor;
import team.riscv.memory.DataMemory;
import team.riscv.model.Instruction;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.model.ProcessorSnapshot.Status;
import team.riscv.parser.AssemblyParser;
import team.riscv.parser.ExamplePrograms;
import team.riscv.parser.ExamplePrograms.Example;

/**
 * Member 2 editor checks. Runs headless:
 * java -Djava.awt.headless=true -cp build/classes;build/test-classes team.riscv.ui.EditorChecks
 */
public final class EditorChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            examples();
            highlighting();
            errorsBlockLoading();
            loadingSendsTheProgram();
            stageTagsFollowThePipeline();
            undoAndWorkloads();
            painting();
        });
        automaticTyping();
        System.out.println("PASS: " + checks + " editor checks.");
    }

    /** Drive document events rather than setText's immediate parse to exercise the real typing timer. */
    private static void automaticTyping() throws Exception {
        java.util.concurrent.atomic.AtomicReference<AssemblyEditorPanel> panel = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger loads = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger immediate = new java.util.concurrent.atomic.AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            AssemblyEditorPanel editor = new AssemblyEditorPanel();
            panel.set(editor);
            editor.setLoadListener((program, workload) -> {
                check(SwingUtilities.isEventDispatchThread(), "Automatic load callback runs on EDT");
                loads.incrementAndGet();
                immediate.set(program.get(0).immediate());
            });
            editor.editorComponent().setText("addi x1, x0,");
        });
        Thread.sleep(250);
        SwingUtilities.invokeAndWait(() -> {
            check(loads.get() == 0 && panel.get().errorRows() > 0, "Typing invalid code never loads it");
            panel.get().editorComponent().setText("addi x1, x0, 4");
            panel.get().editorComponent().setText("addi x1, x0, 9");
            check(loads.get() == 0, "Typing waits for the debounce timer");
        });
        long deadline = System.nanoTime() + 3_000_000_000L;
        while (loads.get() == 0 && System.nanoTime() < deadline) Thread.sleep(20);
        SwingUtilities.invokeAndWait(() -> {
            check(loads.get() == 1 && immediate.get() == 9, "Typing loads only the latest valid program once");
            panel.get().refreshNow();
            check(loads.get() == 1, "Unchanged refresh does not reset execution");
        });
    }

    private static void examples() {
        List<String> names = new ArrayList<>();
        for (Example example : ExamplePrograms.ALL) {
            check(AssemblyParser.parse(example.source()).ok(), "Example parses: " + example.name());
            check(!names.contains(example.name()), "Example names are unique");
            names.add(example.name());
            check(AssemblyEditorPanel.workloadFor(example.source()).equals(example.id()), "Example workload id");
        }
        int[] baseline = run(ExamplePrograms.ALL.get(4).source());
        int[] improved = run(ExamplePrograms.ALL.get(5).source());
        check(baseline[3] == 50 && improved[3] == 50, "Comparison examples both give x3 = 50");
        check(ExamplePrograms.ALL.get(4).id().equals(ExamplePrograms.ALL.get(5).id()),
                "Comparison examples share one workload id");
        check(run(ExamplePrograms.ALL.get(2).source())[2] == 3, "Branch loop example runs three times");
        check(run(ExamplePrograms.ALL.get(3).source())[3] == 42, "Memory example loads 42");
    }

    private static void highlighting() {
        AssemblyEditorPanel editor = new AssemblyEditorPanel();
        String code = "loop: addi x1, x1, -1   # count down\n      xwsum t0, x1, x2\n      bne x1, x0, loop";
        editor.setText(code);
        check(editor.colourAt(code.indexOf("loop")).equals(UiTheme.INK), "Label definition is ink");
        check(editor.colourAt(code.indexOf("addi")).equals(AssemblyEditorPanel.MNEMONIC), "Instruction is blue");
        check(editor.colourAt(code.indexOf("x1")).equals(AssemblyEditorPanel.REGISTER), "Register colour");
        check(editor.colourAt(code.indexOf("-1")).equals(AssemblyEditorPanel.NUMBER), "Number colour");
        check(editor.colourAt(code.indexOf("# count")).equals(AssemblyEditorPanel.COMMENT), "Comment colour");
        check(editor.colourAt(code.indexOf("down")).equals(AssemblyEditorPanel.COMMENT), "Words inside comments");
        check(editor.colourAt(code.indexOf("xwsum")).equals(AssemblyEditorPanel.CUSTOM), "XWSUM has its own colour");
        check(editor.colourAt(code.indexOf("t0")).equals(AssemblyEditorPanel.REGISTER), "ABI register colour");
        check(editor.colourAt(code.lastIndexOf("loop")).equals(UiTheme.INK), "Branch target label is ink");
    }

    private static void errorsBlockLoading() {
        AssemblyEditorPanel editor = new AssemblyEditorPanel();
        List<Integer> loads = new ArrayList<>();
        editor.setLoadListener((program, workload) -> loads.add(program.size()));

        editor.setText("");
        check(!editor.loadEnabled() && editor.statusText().contains("Write"), "Empty editor cannot load");
        check(!editor.loadProgram() && loads.isEmpty(), "Empty program is not sent");

        editor.setText("addi x1, x0, 5\nadd x2, x1, x99\nmul x3, x1, x1");
        check(editor.result().errors().size() == 2 && editor.errorRows() == 2, "Both errors are listed");
        check(!editor.loadEnabled() && editor.statusText().startsWith("2 errors"), "Errors disable Load");
        check(!editor.loadProgram() && loads.isEmpty(), "A broken program is never sent");

        editor.setText("addi x1, x0, 5\nadd x2, x1, x1");
        check(editor.loadEnabled() && editor.errorRows() == 0, "Fixing the code enables Load");
        check(editor.statusText().startsWith("Loaded: 2 instructions"), "Valid edits load automatically");
    }

    private static void loadingSendsTheProgram() {
        AssemblyEditorPanel editor = new AssemblyEditorPanel();
        List<List<Instruction>> programs = new ArrayList<>();
        List<String> workloads = new ArrayList<>();
        editor.setLoadListener((program, workload) -> { programs.add(program); workloads.add(workload); });

        editor.setText("addi x1, x0, 5\nadd x2, x1, x1");
        check(editor.loadProgram(), "Valid code loads");
        check(programs.get(0).equals(AssemblyParser.parse(editor.text()).instructions()), "Parsed program is sent");
        check(workloads.get(0).equals(AssemblyEditorPanel.EDITOR_WORKLOAD), "Typed code uses the editor workload");
        check(editor.statusText().startsWith("Loaded"), "Status says the code is loaded");

        editor.setText("addi x1, x0, 6\nadd x2, x1, x1");
        check(editor.statusText().startsWith("Loaded"), "Edited code loads automatically");
        check(programs.size() == 2, "Changed code loads once; an explicit refresh does not duplicate a load");

        editor.openExample(5);
        check(workloads.get(2).equals(ExamplePrograms.COMPARISON_WORKLOAD), "Opening an example loads it with its id");
        check(programs.size() == 3, "Example selection loads exactly once");
        check(editor.text().equals(ExamplePrograms.ALL.get(5).source()), "Opening an example shows its code");
    }

    private static void stageTagsFollowThePipeline() {
        DataMemory memory = new DataMemory();
        Processor processor = new Processor(memory);
        AssemblyEditorPanel editor = new AssemblyEditorPanel();
        editor.setLoadListener((program, workload) -> processor.loadProgram(program));
        editor.setText("# comment line\naddi x1, x0, 1\naddi x2, x0, 2\n\naddi x3, x0, 3");
        editor.loadProgram();

        ProcessorSnapshot s = processor.step();      // cycle 1: line 2 in IF
        editor.showSnapshot(s);
        check("IF".equals(editor.stageTag(2)) && editor.stageTag(3) == null, "Cycle 1 tags line 2 as IF");
        s = processor.step();                        // cycle 2: line 2 ID, line 3 IF
        s = processor.step();                        // cycle 3: line 2 EX, line 3 ID, line 5 IF
        editor.showSnapshot(s);
        check("EX".equals(editor.stageTag(2)) && "ID".equals(editor.stageTag(3)) && "IF".equals(editor.stageTag(5)),
                "Tags use editor line numbers, skipping comments and blank lines");
        check(editor.stageTag(1) == null && editor.stageTag(4) == null, "Comment and blank lines have no tag");

        editor.setText(editor.text() + "\n");
        editor.showSnapshot(processor.step());
        check("IF".equals(editor.stageTag(2)) && editor.stageTag(5) == null,
                "Edited code resets execution and shows the new program's first fetch");

        // A one-line loop can have the same line in two stages.
        editor.setLoadListener((program, workload) -> processor.loadProgram(program));
        editor.setText("addi x1, x0, 2\nl: addi x1, x1, -1\nbne x1, x0, l");
        editor.loadProgram();
        boolean sawTwo = false;
        while (s.status() != Status.FINISHED) {
            s = processor.step();
            editor.showSnapshot(s);
            for (int line = 1; line <= 3; line++) {
                String tag = editor.stageTag(line);
                if (tag != null && tag.contains("/")) sawTwo = true;
            }
        }
        check(sawTwo, "A line in two stages shows both tags");
    }

    private static void undoAndWorkloads() {
        AssemblyEditorPanel editor = new AssemblyEditorPanel();
        editor.setText("addi x1, x0, 1");
        editor.setText("addi x1, x0, 2");
        editor.undo();
        check(editor.text().equals("addi x1, x0, 1"), "Undo restores the previous code, not just colours");
        editor.redo();
        check(editor.text().equals("addi x1, x0, 2"), "Redo");

        String example = ExamplePrograms.ALL.get(1).source();
        check(AssemblyEditorPanel.workloadFor(example.replace("\n", "\r\n")).equals("dependent-arithmetic"),
                "Line endings do not change the workload");
        check(AssemblyEditorPanel.workloadFor(example + "\n\n").equals("dependent-arithmetic"),
                "Trailing blank lines do not change the workload");
        check(AssemblyEditorPanel.workloadFor(example.replace("5", "6")).equals(AssemblyEditorPanel.EDITOR_WORKLOAD),
                "Edited examples are not mistaken for the original");
    }

    /** Paint offscreen to make sure squiggles, tints and tags do not throw. */
    private static void painting() {
        AssemblyEditorPanel editor = new AssemblyEditorPanel();
        editor.setSize(360, 600);
        editor.setText("addi x1, x0, 5\nadd x2, x1, x99\nfoo\nadd x1, x2,");
        layout(editor);
        BufferedImage image = new BufferedImage(360, 600, BufferedImage.TYPE_INT_RGB);
        editor.paint(image.getGraphics());
        boolean red = false;
        for (int x = 0; x < image.getWidth() && !red; x++) {
            for (int y = 0; y < image.getHeight() && !red; y++) {
                Color c = new Color(image.getRGB(x, y));
                red = c.getRed() > 200 && c.getGreen() < 80 && c.getBlue() < 80;
            }
        }
        check(red, "Errors are painted in red");
    }

    // ---- helpers ----

    private static void layout(java.awt.Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof java.awt.Container c) layout(c);
        }
    }

    private static int[] run(String source) {
        Processor processor = new Processor(new DataMemory());
        processor.loadProgram(AssemblyParser.parse(source).instructions());
        ProcessorSnapshot s = processor.snapshot();
        for (int i = 0; i < 1000 && s.status() != Status.FINISHED; i++) s = processor.step();
        check(s.status() == Status.FINISHED, "Example finishes");
        return s.registers();
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError("FAILED: " + name);
    }
}
