// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.ui;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import team.riscv.cpu.Processor;
import team.riscv.memory.DataMemory;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.model.ProcessorSnapshot.Status;
import team.riscv.parser.AssemblyParser;
import team.riscv.parser.ExamplePrograms;
import team.riscv.performance.PerformanceMetrics;

/**
 * Member 2: the baseline vs. XWSUM comparison, driven through Member 3's real Performance panel
 * the same way the app does it. Runs headless:
 * java -Djava.awt.headless=true -cp build/classes;build/test-classes team.riscv.ui.ComparisonChecks
 */
public final class ComparisonChecks {
    private static int checks;
    private static final String BASELINE = ExamplePrograms.ALL.get(4).source();
    private static final String IMPROVED = ExamplePrograms.ALL.get(5).source();

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            intendedOutputs();
            measuredSpeedupInThePanel();
            eitherOrderWorks();
            mismatchesAreRejected();
            dotProductInThePanel();
            memoryOutputsAreChecked();
        });
        System.out.println("PASS: " + checks + " comparison checks.");
    }

    private static void intendedOutputs() {
        int[] registers = new int[32];
        registers[1] = 20; registers[2] = 10; registers[3] = 50; registers[5] = 30;
        Map<String, Integer> outputs = ExamplePrograms.intendedOutputs(ExamplePrograms.COMPARISON_WORKLOAD, registers);
        check(outputs.equals(Map.of("x1", 20, "x2", 10, "x3", 50)), "Comparison compares x1, x2, x3 only");
        check(!outputs.containsKey("x5"), "The baseline's temporary x5 is not compared");
        check(ExamplePrograms.intendedOutputs("branch-loop", registers).size() == 32, "Other workloads compare all registers");
        check(ExamplePrograms.inputId(ExamplePrograms.COMPARISON_WORKLOAD).equals("x1=20, x2=10"), "Input description");
        check(ExamplePrograms.inputId("editor-program").equals(ExamplePrograms.DEFAULT_INPUT), "Default input description");
    }

    /** Run baseline, save; run XWSUM, save; the panel shows the measured speedup and bars. */
    private static void measuredSpeedupInThePanel() {
        PerformancePanel panel = new PerformancePanel(PerformanceMetrics.DEFAULT_CLOCK_HZ);
        ProcessorSnapshot base = runInto(panel, BASELINE, ExamplePrograms.COMPARISON_WORKLOAD);
        click(panel, "Save baseline");
        check(label(panel, "Baseline saved").isPresent(), "Panel confirms the baseline");
        ProcessorSnapshot fast = runInto(panel, IMPROVED, ExamplePrograms.COMPARISON_WORKLOAD);
        click(panel, "Save improved");

        String measured = label(panel, "Measured speedup").orElse("");
        double expected = (double) base.cycleCount() / fast.cycleCount();
        check(base.cycleCount() == 15 && fast.cycleCount() == 9, "15 vs 9 cycles");
        check(measured.equals(String.format(java.util.Locale.ROOT, "Measured speedup: %.3f×", expected)),
                "Panel shows the measured speedup 1.667x, got: " + measured);
        check(label(panel, "Selected outputs match").isPresent(), "Panel confirms the outputs match");
    }

    private static void eitherOrderWorks() {
        PerformancePanel panel = new PerformancePanel(PerformanceMetrics.DEFAULT_CLOCK_HZ);
        runInto(panel, IMPROVED, ExamplePrograms.COMPARISON_WORKLOAD);
        click(panel, "Save improved");
        runInto(panel, BASELINE, ExamplePrograms.COMPARISON_WORKLOAD);
        click(panel, "Save baseline");
        check(label(panel, "Measured speedup: 1.667").isPresent(), "Saving the improved run first also works");
    }

    private static void mismatchesAreRejected() {
        // The old behaviour (comparing all 32 registers) fails because of x5. This is why outputs are selected.
        PerformancePanel all = new PerformancePanel(PerformanceMetrics.DEFAULT_CLOCK_HZ);
        runInto(all, BASELINE, "same-but-all-registers");
        click(all, "Save baseline");
        runInto(all, IMPROVED, "same-but-all-registers");
        click(all, "Save improved");
        check(label(all, "do not match").isPresent(), "Comparing every register would wrongly reject the pair");

        // An edited program is a different workload and cannot be compared with the example.
        PerformancePanel edited = new PerformancePanel(PerformanceMetrics.DEFAULT_CLOCK_HZ);
        runInto(edited, BASELINE, ExamplePrograms.COMPARISON_WORKLOAD);
        click(edited, "Save baseline");
        String changed = IMPROVED.replace("addi  x2, x0, 10", "addi  x2, x0, 11");
        runInto(edited, changed, AssemblyEditorPanel.workloadFor(changed));
        click(edited, "Save improved");
        check(label(edited, "same workload").isPresent(), "Different inputs are rejected");
    }

    /** The MAC pair: dot product with ADD loops vs. with MAC. */
    private static void dotProductInThePanel() {
        String w = ExamplePrograms.DOT_PRODUCT_WORKLOAD;
        int[] registers = new int[32];
        registers[10] = 70; registers[11] = 16; registers[6] = 99; registers[7] = 5;
        check(ExamplePrograms.intendedOutputs(w, registers).equals(Map.of("x10", 70, "x11", 16, "x12", 0)),
                "Dot product compares x10, x11, x12 only");

        PerformancePanel panel = new PerformancePanel(PerformanceMetrics.DEFAULT_CLOCK_HZ);
        ProcessorSnapshot base = runInto(panel, ExamplePrograms.ALL.get(6).source(), w);
        click(panel, "Save baseline");
        ProcessorSnapshot fast = runInto(panel, ExamplePrograms.ALL.get(7).source(), w);
        click(panel, "Save improved");
        check(base.registers()[10] == 70 && fast.registers()[10] == 70, "Both give 70");
        String expected = String.format(java.util.Locale.ROOT, "Measured speedup: %.3f×",
                (double) base.cycleCount() / fast.cycleCount());
        check(label(panel, expected).isPresent(), "Panel shows the dot-product speedup " + expected);
        check(label(panel, "Selected outputs match").isPresent(), "Dot-product outputs match");

        // XWSUM and MAC runs are different workloads and must not be compared with each other.
        PerformancePanel mixed = new PerformancePanel(PerformanceMetrics.DEFAULT_CLOCK_HZ);
        runInto(mixed, BASELINE, ExamplePrograms.COMPARISON_WORKLOAD);
        click(mixed, "Save baseline");
        runInto(mixed, ExamplePrograms.ALL.get(7).source(), w);
        click(mixed, "Save improved");
        check(label(mixed, "same workload").isPresent(), "XWSUM and MAC workloads are not mixed");
    }

    // ---- helpers ----

    /** Reproduce the skipped-store report through the actual editor/controller/performance wiring. */
    private static void memoryOutputsAreChecked() {
        SimulationWorkspace workspace = CombinedApp.createContent();
        try {
            AssemblyEditorPanel editor = find(workspace, AssemblyEditorPanel.class).getFirst();
            PerformancePanel performance = find(workspace, PerformancePanel.class).getFirst();
            javax.swing.JTable memory = find(find(workspace, MemoryPanel.class).getFirst(), javax.swing.JTable.class).getFirst();
            JButton step = find(workspace, JButton.class).stream().filter(b -> b.getText().equals("Step")).findFirst().orElseThrow();
            editor.setText("addi x1, x0, 42\nsw x1, 0(x0)\naddi x1, x0, 0");
            for (int cycle = 0; cycle < 30 && step.isEnabled(); cycle++) step.doClick(0);
            check(memory.getValueAt(0, 6).equals("42"), "Baseline leaves 42 in memory");
            check(label(workspace, "Cycle 9").isPresent(), "Skipped-store baseline takes 9 cycles");
            click(performance, "Save baseline");
            check(savedText(performance, "saved-baseline").contains("9 cycles, 3 instructions"),
                    "Baseline summary shows the saved run");

            editor.setText("addi x1, x0, 0");
            check(savedText(performance, "saved-baseline").contains("9 cycles, 3 instructions"),
                    "Loading a new program retains the saved baseline");
            for (int cycle = 0; cycle < 30 && step.isEnabled(); cycle++) step.doClick(0);
            check(memory.getValueAt(0, 6).equals("0"), "Improved program leaves zero in memory");
            check(label(workspace, "Cycle 5").isPresent(), "Skipped-store improved program takes 5 cycles");
            click(performance, "Save improved");
            check(savedText(performance, "saved-baseline").contains("9 cycles, 3 instructions")
                    && savedText(performance, "saved-improved").contains("5 cycles, 1 instruction"),
                    "Both saved summaries remain visible after a rejected comparison");
            check(label(performance, "do not match").isPresent(), "Different final memory is rejected despite equal registers");
            check(label(performance, "Selected outputs match").isEmpty(), "No false matching-output claim");
            check(label(performance, "Measured speedup: 1.800").isEmpty(), "No misleading skipped-store speedup");

            click(performance, "Clear comparison");
            check(savedText(performance, "saved-baseline").contains("not saved")
                    && savedText(performance, "saved-improved").contains("not saved"), "Clear removes both saved summaries");
            editor.openExample(0);
            for (int cycle = 0; cycle < 30 && step.isEnabled(); cycle++) step.doClick(0);
            click(performance, "Save baseline");
            editor.setText("addi x1, x0, 2\naddi x1, x1, 3");
            step.doClick(0);
            check(savedText(performance, "saved-baseline").contains("5 cycles"), "Baseline remains saved during the next execution");
            for (int cycle = 0; cycle < 30 && step.isEnabled(); cycle++) step.doClick(0);
            click(performance, "Save improved");
            check(label(performance, "Selected outputs match").isPresent(),
                    "A basic built-in and equivalent edited program compare using their full final state");
            check(label(performance, "same workload").isEmpty(), "Example/editor classification does not block a valid general comparison");
        } finally {
            workspace.pause();
        }

        byte[] bytes = new byte[4096];
        bytes[4095] = (byte) 0x80;
        Map<String, Integer> outputs = CombinedApp.comparisonOutputs("editor-program", new int[32], bytes);
        check(outputs.size() == 32 + 1024, "Compare every memory word, including untouched zero words");
        check(outputs.get("memory[4092]") == Integer.MIN_VALUE, "Include the last byte with little-endian word ordering");
        bytes[4095] = 0;
        check(outputs.get("memory[4092]") == Integer.MIN_VALUE, "Saved outputs are independent of the source snapshot");
    }

    /** Runs a program to the end, feeding every snapshot to the panel, then records the run as the app does. */
    private static ProcessorSnapshot runInto(PerformancePanel panel, String source, String workload) {
        DataMemory memory = new DataMemory();
        Processor cpu = new Processor(memory);
        cpu.loadProgram(AssemblyParser.parse(source).instructions());
        ProcessorSnapshot s = cpu.snapshot();
        panel.acceptSnapshot(s);
        while (s.status() != Status.FINISHED) {
            s = cpu.step();
            if (s.status() == Status.ERROR) throw new AssertionError(s.message());
            panel.acceptSnapshot(s);
        }
        Map<String, Integer> outputs = workload.startsWith("same-but-all")
                ? ExamplePrograms.intendedOutputs("all", s.registers())
                : CombinedApp.comparisonOutputs(workload, s.registers(), memory.snapshot());
        panel.setCompletedRun(workload, ExamplePrograms.inputId(workload), outputs);
        return s;
    }

    private static void click(Container root, String text) {
        for (JButton button : find(root, JButton.class)) {
            if (button.getText().equals(text)) {
                check(button.isEnabled(), text + " is enabled after a finished run");
                button.doClick();
                return;
            }
        }
        throw new AssertionError("No button " + text);
    }

    private static String savedText(Container root, String name) {
        return find(root, javax.swing.JTextArea.class).stream().filter(area -> name.equals(area.getName()))
                .findFirst().orElseThrow().getText();
    }

    private static java.util.Optional<String> label(Container root, String fragment) {
        return find(root, JLabel.class).stream().map(JLabel::getText)
                .filter(t -> t != null && t.contains(fragment)).findFirst();
    }

    private static <T> List<T> find(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) found.add(type.cast(c));
            if (c instanceof Container k) found.addAll(find(k, type));
        }
        return found;
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError("FAILED: " + name);
    }
}
