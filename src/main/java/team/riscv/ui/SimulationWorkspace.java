package team.riscv.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;

/** A single horizontal split keeps execution beside the existing live detail views. */
final class SimulationWorkspace extends JPanel {
    private final ProcessorPanel processor;
    private final JScrollPane execution;
    private final JTabbedPane details = new JTabbedPane();
    private final JSplitPane split;

    SimulationWorkspace(JPanel processorPage, ProcessorPanel processor,
                        Component memory, Component performance, Component datapath) {
        super(new BorderLayout(0, 8));
        this.processor = processor;
        setBackground(UiTheme.PAGE);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));

        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        header.add(UiTheme.label("RISC-V workspace", 18, true, UiTheme.INK), BorderLayout.WEST);
        add(header, BorderLayout.NORTH);

        execution = scroll(processorPage, true);
        execution.setName("execution-view");
        execution.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
        execution.setMinimumSize(new Dimension(600, 480));
        details.setName("detail-tabs");
        details.setFont(UiTheme.font(13, true));
        details.setBackground(UiTheme.PAGE);
        details.setForeground(UiTheme.INK);
        details.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        details.addTab("Registers", scroll(processor.registerView(), true));
        details.addTab("Memory", scroll(memory, true));
        details.addTab("Performance", scroll(performance, false));
        details.addTab("Custom instructions", scroll(datapath, true));
        details.setMinimumSize(new Dimension(320, 160));

        split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, execution, details);
        split.setName("workspace-split");
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setBackground(UiTheme.LINE);
        split.setDividerSize(9);
        split.setContinuousLayout(true);
        split.setResizeWeight(0.65);
        add(split, BorderLayout.CENTER);
        add(UiTheme.label("Drag the divider left or right to resize. All views follow the same execution.",
                11, false, UiTheme.MUTED), BorderLayout.SOUTH);

        // Set a proportional location after the first real layout, when dimensions are known.
        split.addComponentListener(new java.awt.event.ComponentAdapter() {
            private boolean positioned;
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                if (!positioned && split.getHeight() > 0) {
                    positioned = true;
                    split.setDividerLocation(0.65);
                }
            }
        });
    }

    void pause() { processor.pause(); }

    private static JScrollPane scroll(Component content, boolean fitHeight) {
        JScrollPane scroll = new JScrollPane(new ResponsiveView(content, fitHeight));
        UiTheme.styleScroll(scroll);
        scroll.setMinimumSize(new Dimension(320, 160));
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getHorizontalScrollBar().setUnitIncrement(24);
        return scroll;
    }

    /** Always follow the pane width; long forms can scroll vertically after reflowing. */
    private static final class ResponsiveView extends JPanel implements Scrollable {
        private final boolean fitHeight;

        ResponsiveView(Component content, boolean fitHeight) {
            super(new BorderLayout());
            this.fitHeight = fitHeight;
            setBackground(UiTheme.PAGE);
            setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            add(content, BorderLayout.CENTER);
            addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override public void componentResized(java.awt.event.ComponentEvent event) { revalidate(); }
            });
        }

        @Override public Dimension getPreferredSize() {
            Dimension preferred = super.getPreferredSize();
            return new Dimension(preferred.width, preferred.height);
        }
        @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension(600, 400); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 24; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(24, (orientation == SwingConstants.VERTICAL ? visible.height : visible.width) - 24);
        }
        @Override public boolean getScrollableTracksViewportWidth() {
            return true;
        }
        @Override public boolean getScrollableTracksViewportHeight() {
            return fitHeight || getParent() != null && getParent().getHeight() >= getPreferredSize().height;
        }
    }
}
