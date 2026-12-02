package team.riscv.ui;

import java.awt.Color;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Component;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import team.riscv.model.ProcessorSnapshot;

/** Read-only register display. Call updateSnapshot on Swing's EDT. */
public final class RegisterPanel extends JPanel {
    private int[] registers = new int[32];
    private Map<Integer, Integer> writes = Map.of();
    private final RegisterModel model = new RegisterModel();

    public RegisterPanel() {
        super(new BorderLayout(0, 12));
        setOpaque(false);
        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        heading.add(UiTheme.label("Registers", 16, true, UiTheme.INK), BorderLayout.WEST);
        heading.add(UiTheme.label("Blue row = written at WB", 12, false, UiTheme.BLUE), BorderLayout.EAST);
        add(heading, BorderLayout.NORTH);
        JPanel card = UiTheme.card();
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        card.add(table(), BorderLayout.CENTER);
        add(card, BorderLayout.CENTER);
    }

    public void updateSnapshot(ProcessorSnapshot snapshot) {
        registers = snapshot.registers();
        writes = snapshot.registerWrites();
        model.fireTableDataChanged();
    }

    private JScrollPane table() {
        JTable table = new JTable(model);
        table.setName("registers");
        table.setFont(UiTheme.mono(12));
        table.setRowHeight(20);
        table.setBackground(UiTheme.WHITE);
        table.setPreferredScrollableViewportSize(new Dimension(440, 32 * 20));
        table.setFillsViewportHeight(true);
        table.setShowVerticalLines(false);
        table.setGridColor(new Color(239, 244, 250));
        table.setRowSelectionAllowed(false);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(100, 28));
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(t, value, false, false, row, column);
                setFont(UiTheme.font(11, true));
                setBackground(UiTheme.WHITE);
                setForeground(UiTheme.MUTED);
                setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.LINE),
                        BorderFactory.createEmptyBorder(0, 10, 0, 10)));
                setHorizontalAlignment(column == 2 ? RIGHT : LEFT);
                return this;
            }
        });
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(t, value, false, false, row, column);
                int register = row;
                setBackground(writes.containsKey(register) ? UiTheme.WRITE
                        : row % 2 == 0 ? Color.WHITE : new Color(250, 252, 255));
                setForeground(register == 0 ? UiTheme.MUTED : UiTheme.INK);
                setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                setHorizontalAlignment(column == 2 ? RIGHT : LEFT);
                return this;
            }
        });
        table.getColumnModel().getColumn(0).setPreferredWidth(100);
        table.getColumnModel().getColumn(1).setPreferredWidth(150);
        table.getColumnModel().getColumn(2).setPreferredWidth(150);
        JScrollPane scroll = new JScrollPane(table);
        UiTheme.styleScroll(scroll);
        return scroll;
    }

    private final class RegisterModel extends AbstractTableModel {
        public int getRowCount() { return 32; }
        public int getColumnCount() { return 3; }
        public String getColumnName(int column) {
            return switch (column) {
                case 0 -> "Register";
                case 1 -> "Hexadecimal";
                default -> "Signed decimal";
            };
        }
        public Object getValueAt(int row, int column) {
            int register = row;
            return switch (column) {
                case 0 -> "x" + register + (register == 0 ? " (zero)" : "");
                case 1 -> String.format("0x%08X", registers[register]);
                default -> Integer.toString(registers[register]);
            };
        }
    }
}
