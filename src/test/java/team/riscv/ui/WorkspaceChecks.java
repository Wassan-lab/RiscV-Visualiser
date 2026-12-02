package team.riscv.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

/** Exercises the actual combined app, including shared memory, datapath and live layout changes. */
public final class WorkspaceChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            SimulationWorkspace workspace = CombinedApp.createContent();
            workspace.addNotify();
            try {
                AssemblyEditorPanel editor = find(workspace, AssemblyEditorPanel.class, null);
                ProcessorPanel processor = find(workspace, ProcessorPanel.class, null);
                JTabbedPane tabs = find(workspace, JTabbedPane.class, "detail-tabs");
                JSplitPane split = find(workspace, JSplitPane.class, "workspace-split");
                check(tabs.getTabCount() == 4, "Registers and all three detail views available");
                check(find(workspace, Component.class, "workspace-layout") == null, "No alternative layout menu");

                JComboBox<?> examples = find(editor, JComboBox.class, "program-examples");
                examples.setSelectedIndex(3);
                check(editor.text().contains("Store 42"), "Dropdown immediately updates the editor");
                check(!hasButton(editor, "Open") && !hasButton(editor, "Load program"), "Editor has no Open or Load buttons");
                tabs.setSelectedIndex(1);
                JButton step = find(workspace, JButton.class, "step");
                for (int i = 0; i < 50 && step.isEnabled(); i++) step.doClick(0);
                JTable memory = find(tabs.getComponentAt(1), JTable.class, null);
                check(memory.getValueAt(25, 6).toString().equals("42"), "Store appears in shared memory view");
                JTable registers = find(workspace, JTable.class, "registers");
                check(registers.getValueAt(3, 2).equals("42"), "Load reads the same memory");

                editor.openExample(5);
                tabs.setSelectedIndex(3);
                CustomDatapathPanel datapath = find(workspace, CustomDatapathPanel.class, null);
                boolean sawExecute = false;
                for (int i = 0; i < 30 && step.isEnabled(); i++) {
                    step.doClick(0);
                    sawExecute |= datapath.focus() == CustomDatapathPanel.Focus.EX;
                }
                check(sawExecute && datapath.focus() == CustomDatapathPanel.Focus.WB,
                        "Visible custom view follows execution through EX and WB");
                check(registers.getValueAt(3, 2).equals("50"), "Custom result reaches register display");

                editor.setText("loop: beq x0, x0, loop");
                check(editor.loadProgram(), "Infinite loop loaded for layout switching");
                String source = editor.text();
                find(workspace, JButton.class, "run").doClick(0);
                workspace.setSize(1300, 720);
                for (int pass = 0; pass < 8; pass++) layoutTree(workspace);
                for (double proportion : new double[] {0.55, 0.65, 0.72}) {
                    split.setDividerLocation(proportion);
                    for (int pass = 0; pass < 8; pass++) layoutTree(workspace);
                    check(processor.isRunning(), "Divider movement keeps Run active");
                    check(editor.text().equals(source), "Divider movement preserves editor text");
                    check(tabs.getSelectedIndex() == 3, "Divider movement preserves detail selection");
                    check(split.getLeftComponent().isVisible() && split.getRightComponent().isVisible(), "Both panes stay visible");
                    check(split.getOrientation() == JSplitPane.HORIZONTAL_SPLIT, "Only side-by-side splitting");
                }
                workspace.pause();
                check(!processor.isRunning(), "Workspace shutdown stops Run");

                find(workspace, JButton.class, "run").doClick(0);
                editor.setText("addi x1, x0,");
                check(!processor.isRunning(), "Editing pauses execution");
                check(!step.isEnabled() && !find(workspace, JButton.class, "run").isEnabled(),
                        "Invalid edits cannot execute the previous program");
                editor.setText("addi x1, x0, 7");
                check(step.isEnabled() && find(workspace, JLabel.class, "summary").getText().contains("Cycle 0"),
                        "Valid edits automatically reset and enable the new program");

                editor.openExample(5);
                for (int i = 0; i < 7; i++) step.doClick(0);
                for (int[] size : new int[][] {{1280, 640}, {960, 640}, {1800, 920}}) {
                    workspace.setSize(size[0], size[1]);
                    for (int pass = 0; pass < 8; pass++) layoutTree(workspace);
                    split.setDividerLocation(0.65);
                    for (int pass = 0; pass < 8; pass++) layoutTree(workspace);
                    check(step.getWidth() > 0 && step.getHeight() > 0, "Controls retain a readable layout");
                    JScrollPane execution = find(workspace, JScrollPane.class, "execution-view");
                    check(execution.getViewport().getView().getWidth() == execution.getViewport().getExtentSize().width,
                            "Execution fits its actual pane width");
                    check(!execution.getHorizontalScrollBar().isVisible(), "Execution has no horizontal scrolling");
                    check(!execution.getVerticalScrollBar().isVisible(), "Execution has no vertical page scrolling");
                    check(execution.getViewport().getView().getHeight() == execution.getViewport().getExtentSize().height,
                            "Execution fits the available height");
                    java.awt.Point stepPosition = SwingUtilities.convertPoint(step, 0, 0, execution.getViewport().getView());
                    check(execution.getViewport().getViewRect().contains(stepPosition), "Step stays visible after reflow");
                    checkVisible(execution, editor, "Editor fully visible below pipeline");
                    check(find(editor, JScrollPane.class, null).getViewport().getHeight() >= 80,
                            "Compact editor retains space for several source lines");
                    checkVisible(execution, find(workspace, Component.class, "status"), "Processor status fully visible");
                    int cardY = -1;
                    for (int stage = 0; stage < 5; stage++) {
                        Component card = find(workspace, Component.class, "pipeline-card-" + stage);
                        java.awt.Point position = SwingUtilities.convertPoint(card, 0, 0, execution.getViewport().getView());
                        check(stage == 0 || position.y == cardY, "All five stages share one row");
                        cardY = position.y;
                        checkVisible(execution, card, "Each complete pipeline card fits in the left pane");
                    }
                    for (int tab = 0; tab < tabs.getTabCount(); tab++) {
                        tabs.setSelectedIndex(tab);
                        for (int pass = 0; pass < 8; pass++) layoutTree(workspace);
                        JScrollPane detail = (JScrollPane) tabs.getSelectedComponent();
                        check(detail.getViewport().getView().getWidth() == detail.getViewport().getExtentSize().width,
                                "Detail fits its actual pane width");
                        check(!detail.getHorizontalScrollBar().isVisible(), "Detail has no horizontal scrolling");
                    }
                    if (args.length > 0) render(workspace, args[0] + "-" + size[0] + ".png");
                }
                check(find(workspace, JLabel.class, "summary").getText().contains("Cycle 7"),
                        "Resizing preserves execution state");
            } finally {
                workspace.pause();
                workspace.removeNotify();
            }
        });
        System.out.println("PASS: " + checks + " workspace integration checks.");
    }

    private static void render(SimulationWorkspace workspace, String path) {
        BufferedImage image = new BufferedImage(workspace.getWidth(), workspace.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        workspace.printAll(graphics);
        graphics.dispose();
        try { ImageIO.write(image, "png", new File(path)); }
        catch (java.io.IOException error) { throw new IllegalStateException(error); }
    }

    private static void layoutTree(Container root) {
        root.doLayout();
        for (Component child : root.getComponents()) if (child instanceof Container nested) layoutTree(nested);
    }

    private static void checkVisible(JScrollPane scroll, Component component, String message) {
        java.awt.Point position = SwingUtilities.convertPoint(component, 0, 0, scroll.getViewport().getView());
        java.awt.Rectangle bounds = new java.awt.Rectangle(position, component.getSize());
        check(component.getWidth() > 0 && component.getHeight() > 0
                && scroll.getViewport().getViewRect().contains(bounds), message);
    }

    private static <T> T find(Component root, Class<T> type, String name) {
        if (type.isInstance(root) && (name == null || name.equals(root.getName()))) return type.cast(root);
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) {
                T match = find(child, type, name);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static boolean hasButton(Component root, String text) {
        if (root instanceof JButton button && text.equals(button.getText())) return true;
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) if (hasButton(child, text)) return true;
        }
        return false;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
