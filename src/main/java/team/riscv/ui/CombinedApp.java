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
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import team.riscv.cpu.Processor;
import team.riscv.memory.DataMemory;

/** Combined desktop application: editor, processor, memory, performance and custom-instruction tabs. */
public final class CombinedApp {
    private CombinedApp() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) { /* Retain installed look and feel. */ }

            DataMemory memory = new DataMemory();
            Processor processor = new Processor(memory);
            ProcessorPanel processorPanel = new ProcessorPanel(processor);
            Member3Panel member3 = new Member3Panel(memory);
            AssemblyEditorPanel editor = new AssemblyEditorPanel();
            CustomDatapathPanel datapath = new CustomDatapathPanel();
            final String[] workload = {"single-addi"};
            final boolean[] recorded = {false};
            processorPanel.setSnapshotListener(state -> {
                member3.update(state);
                editor.showSnapshot(state);
                datapath.showSnapshot(state);
                if (state.status() == ProcessorSnapshot.Status.FINISHED && !recorded[0]) {
                    // Match runs only when they execute the same workload from the same inputs.
                    // Compare only the workload's intended outputs, not scratch registers (e.g. x5).
                    member3.setCompletedRun(workload[0], ExamplePrograms.inputId(workload[0]),
                            ExamplePrograms.intendedOutputs(workload[0], state.registers()));
                    recorded[0] = true;
                } else if (state.status() != ProcessorSnapshot.Status.FINISHED) {
                    recorded[0] = false;
                }
            });

            JTabbedPane tabs = new JTabbedPane();
            tabs.setFont(UiTheme.font(14, true));
            tabs.setBackground(UiTheme.PAGE);
            tabs.setForeground(UiTheme.INK);
            tabs.addTab("Processor", processorPage(processorPanel, editor, datapath, workload, recorded));
            tabs.addTab("Memory", page(member3.memoryView()));
            tabs.addTab("Performance", page(new JScrollPane(member3.performanceView())));
            tabs.addTab("Custom instructions", page(datapath));
            tabs.setSelectedIndex(0);

            JFrame window = new JFrame("RISC-V Visualiser");
            window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            window.setContentPane(tabs);
            Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            window.setSize(Math.min(1300, screen.width), Math.min(920, screen.height));
            window.setMinimumSize(new Dimension(Math.min(960, screen.width), Math.min(680, screen.height)));
            window.setLocationRelativeTo(null);
            window.addWindowListener(new WindowAdapter() {
                @Override public void windowClosing(WindowEvent event) { processorPanel.pause(); }
            });
            window.setVisible(true);
        });
    }

    private static JPanel page(java.awt.Component content) {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(UiTheme.PAGE);
        wrapper.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        wrapper.add(content, BorderLayout.CENTER);
        return wrapper;
    }

    /** Member 2's assembly editor on the left, Member 1's processor on the right. */
    private static JPanel processorPage(ProcessorPanel processorPanel, AssemblyEditorPanel editor,
                                        CustomDatapathPanel datapath,
                                        String[] workload, boolean[] recorded) {
        editor.setLoadListener((program, workloadId) -> {
            workload[0] = workloadId;
            recorded[0] = false;
            datapath.setProgram(program);
            processorPanel.loadProgram(program);
        });

        JPanel programCard = UiTheme.card();
        programCard.setLayout(new BorderLayout());
        programCard.add(editor, BorderLayout.CENTER);

        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(UiTheme.PAGE);
        sidebar.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 0));
        sidebar.setPreferredSize(new Dimension(360, 100));
        sidebar.add(programCard, BorderLayout.CENTER);

        JPanel result = new JPanel(new BorderLayout());
        result.setBackground(UiTheme.PAGE);
        result.add(sidebar, BorderLayout.WEST);
        result.add(processorPanel, BorderLayout.CENTER);
        editor.openExample(0);
        return result;
    }
}
