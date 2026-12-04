package team.riscv.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.parser.ExamplePrograms;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import team.riscv.cpu.Processor;
import team.riscv.memory.DataMemory;
import team.riscv.model.MemoryAccess;
import java.util.LinkedHashMap;
import java.util.Map;

/** Combined desktop application with execution and its live results in one workspace. */
public final class CombinedApp {
    private CombinedApp() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) { /* Retain installed look and feel. */ }

            SimulationWorkspace workspace = createContent();
            JFrame window = new JFrame("RISC-V Visualiser");
            window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            window.setContentPane(workspace);
            Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            window.setSize(Math.min(1300, screen.width), Math.min(920, screen.height));
            window.setMinimumSize(new Dimension(Math.min(960, screen.width), Math.min(680, screen.height)));
            window.setLocationRelativeTo(null);
            window.addWindowListener(new WindowAdapter() {
                @Override public void windowClosing(WindowEvent event) { workspace.pause(); }
            });
            window.setVisible(true);
        });
    }

    /** Same content for the desktop launcher and headless integration checks. */
    static SimulationWorkspace createContent() {
        DataMemory memory = new DataMemory();
        Processor processor = new Processor(memory);
        ProcessorPanel processorPanel = new ProcessorPanel(processor, true);
        Member3Panel member3 = new Member3Panel(memory);
        AssemblyEditorPanel editor = new AssemblyEditorPanel(true);
        CustomDatapathPanel datapath = new CustomDatapathPanel();
        final String[] workload = {"single-addi"};
        final boolean[] recorded = {false};
        processorPanel.setSnapshotListener(state -> {
            member3.update(state);
            editor.showSnapshot(state);
            datapath.showSnapshot(state);
            if (state.status() == ProcessorSnapshot.Status.FINISHED && !recorded[0]) {
                // Match runs only when they execute the same workload from the same inputs.
                // Compare intended registers and ALL data memory, including untouched zero words.
                String comparison = comparisonWorkload(workload[0]);
                member3.setCompletedRun(comparison, ExamplePrograms.inputId(comparison),
                        comparisonOutputs(workload[0], state.registers(), memory.snapshot()));
                recorded[0] = true;
            } else if (state.status() != ProcessorSnapshot.Status.FINISHED) {
                recorded[0] = false;
            }
        });

        return new SimulationWorkspace(
                processorPage(processorPanel, editor, datapath, workload, recorded),
                processorPanel, member3.memoryView(), member3.performanceView(), datapath);
    }

    /** Basic examples and typed programs share reset inputs and compare their complete final state. */
    private static String comparisonWorkload(String workload) {
        return ExamplePrograms.COMPARISON_WORKLOAD.equals(workload) || ExamplePrograms.DOT_PRODUCT_WORKLOAD.equals(workload)
                ? workload : AssemblyEditorPanel.EDITOR_WORKLOAD;
    }

    /** Capture complete final memory as outputs; per-cycle write events miss earlier stores. */
    static Map<String, Integer> comparisonOutputs(String workload, int[] registers, byte[] memory) {
        if (memory == null || memory.length != MemoryAccess.SIZE_BYTES) {
            throw new IllegalArgumentException("Supply all 4096 data-memory bytes for comparison.");
        }
        Map<String, Integer> outputs = new LinkedHashMap<>(ExamplePrograms.intendedOutputs(workload, registers));
        for (int address = 0; address < memory.length; address += 4) {
            int word = Byte.toUnsignedInt(memory[address])
                    | Byte.toUnsignedInt(memory[address + 1]) << 8
                    | Byte.toUnsignedInt(memory[address + 2]) << 16
                    | Byte.toUnsignedInt(memory[address + 3]) << 24;
            outputs.put("memory[" + address + "]", word);
        }
        return Map.copyOf(outputs);
    }

    /** Fit execution above the editor in the left pane without a scrolling page. */
    private static JPanel processorPage(ProcessorPanel processorPanel, AssemblyEditorPanel editor,
                                        CustomDatapathPanel datapath,
                                        String[] workload, boolean[] recorded) {
        editor.setEditListener(() -> processorPanel.setEditorReady(false));
        editor.setLoadListener((program, workloadId) -> {
            workload[0] = workloadId;
            recorded[0] = false;
            datapath.setProgram(program);
            processorPanel.loadProgram(program);
            processorPanel.setEditorReady(true);
        });

        JPanel programCard = UiTheme.card();
        programCard.setLayout(new BorderLayout());
        programCard.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        programCard.add(editor, BorderLayout.CENTER);

        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(UiTheme.PAGE);
        sidebar.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        sidebar.add(programCard, BorderLayout.CENTER);

        JPanel result = new JPanel(new BorderLayout(0, 8));
        result.setBackground(UiTheme.PAGE);
        result.add(processorPanel, BorderLayout.NORTH);
        result.add(sidebar, BorderLayout.CENTER);
        editor.openExample(0);
        return result;
    }
}
