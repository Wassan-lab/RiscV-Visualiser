package team.riscv.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.FlowLayout;
import javax.swing.JComponent;
import javax.swing.JTextArea;

/** Width-driven layouts: stack related sections or wrap equal-sized cards as space changes. */
final class ResponsiveLayout implements LayoutManager {
    private final int minimumWidth;
    private final int maximumColumns;
    private final int gap;
    private final double firstShare;
    private final boolean reverseStack;

    static FlowLayout flow(int alignment, int gap) {
        return new FlowLayout(alignment, gap, gap) {
            @Override public Dimension preferredLayoutSize(Container target) {
                Insets insets = target.getInsets();
                int available = Math.max(1, (target.getWidth() > 0 ? target.getWidth() : 600)
                        - insets.left - insets.right - 2 * gap);
                int rowWidth = 0, rowHeight = 0, height = 0;
                for (Component child : target.getComponents()) {
                    if (!child.isVisible()) continue;
                    Dimension size = child.getPreferredSize();
                    if (rowWidth > 0 && rowWidth + gap + size.width > available) {
                        height += rowHeight + gap;
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    rowWidth += (rowWidth == 0 ? 0 : gap) + size.width;
                    rowHeight = Math.max(rowHeight, size.height);
                }
                return new Dimension(available + insets.left + insets.right + 2 * gap,
                        height + rowHeight + insets.top + insets.bottom + 2 * gap);
            }
        };
    }

    static JTextArea text(String text, int size, boolean bold, java.awt.Color color) {
        JTextArea area = new JTextArea(text);
        area.setFont(UiTheme.font(size, bold));
        area.setForeground(color);
        area.setOpaque(false);
        area.setEditable(false);
        area.setFocusable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        return area;
    }

    static ResponsiveLayout pair(int breakpoint, double firstShare, int gap) {
        return new ResponsiveLayout(breakpoint / 2, 2, gap, firstShare, false);
    }

    static ResponsiveLayout execution() {
        return new ResponsiveLayout(525, 2, 0, 0.29, true);
    }

    static ResponsiveLayout grid(int minimumWidth, int maximumColumns, int gap) {
        return new ResponsiveLayout(minimumWidth, maximumColumns, gap, 0, false);
    }

    private ResponsiveLayout(int minimumWidth, int maximumColumns, int gap, double firstShare, boolean reverseStack) {
        this.minimumWidth = minimumWidth;
        this.maximumColumns = maximumColumns;
        this.gap = gap;
        this.firstShare = firstShare;
        this.reverseStack = reverseStack;
    }

    @Override public void addLayoutComponent(String name, Component component) { }
    @Override public void removeLayoutComponent(Component component) { }

    private Component[] visible(Container target) {
        return java.util.Arrays.stream(target.getComponents()).filter(Component::isVisible).toArray(Component[]::new);
    }

    private int columns(int width, int count) {
        return Math.max(1, Math.min(count, Math.min(maximumColumns, (width + gap) / (minimumWidth + gap))));
    }

    @Override public Dimension preferredLayoutSize(Container target) {
        Insets insets = target.getInsets();
        int width = target.getWidth() > 0 ? target.getWidth() - insets.left - insets.right : 1000;
        Component[] children = visible(target);
        if (children.length == 0) return new Dimension(0, 0);
        int columns = columns(width, children.length);
        int height = 0;
        for (int row = 0; row * columns < children.length; row++) {
            int rowHeight = 0;
            for (int col = 0; col < columns && row * columns + col < children.length; col++) {
                rowHeight = Math.max(rowHeight, children[row * columns + col].getPreferredSize().height);
            }
            height += rowHeight + (row == 0 ? 0 : gap);
        }
        return new Dimension(400 + insets.left + insets.right, height + insets.top + insets.bottom);
    }

    @Override public Dimension minimumLayoutSize(Container target) { return new Dimension(100, 80); }

    @Override public void layoutContainer(Container target) {
        Insets insets = target.getInsets();
        int width = Math.max(1, target.getWidth() - insets.left - insets.right);
        int height = Math.max(1, target.getHeight() - insets.top - insets.bottom);
        Component[] children = visible(target);
        int columns = columns(width, children.length);
        int rows = (children.length + columns - 1) / columns;
        if (reverseStack && columns == 1 && children.length == 2) {
            Component first = children[0];
            children[0] = children[1];
            children[1] = first;
        }
        int y = insets.top;
        for (int row = 0; row < rows; row++) {
            int rowHeight = 0;
            for (int col = 0; col < columns && row * columns + col < children.length; col++) {
                rowHeight = Math.max(rowHeight, children[row * columns + col].getPreferredSize().height);
            }
            // Grids fill their pane; a stacked pair keeps each section's natural height.
            if (firstShare == 0 || rows == 1) rowHeight = Math.max(1, (height - gap * (rows - 1)) / rows);
            int x = insets.left;
            for (int col = 0; col < columns && row * columns + col < children.length; col++) {
                Component child = children[row * columns + col];
                int cellWidth = (width - gap * (columns - 1)) / columns;
                if (firstShare > 0 && columns == 2) {
                    cellWidth = col == 0 ? (int) ((width - gap) * firstShare)
                            : width - gap - (int) ((width - gap) * firstShare);
                }
                boolean resized = child.getWidth() != cellWidth;
                child.setBounds(x, y, Math.max(1, cellWidth), Math.max(1, rowHeight));
                if (resized && target instanceof JComponent panel) panel.revalidate();
                x += cellWidth + gap;
            }
            y += rowHeight + gap;
        }
    }
}
