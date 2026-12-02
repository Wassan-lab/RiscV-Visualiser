// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import javax.swing.undo.CompoundEdit;
import javax.swing.undo.UndoManager;

import team.riscv.model.Instruction;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.model.ProcessorSnapshot.StageView;
import team.riscv.parser.AssemblyParser;
import team.riscv.parser.ExamplePrograms;
import team.riscv.parser.ExamplePrograms.Example;
import team.riscv.parser.ParseError;
import team.riscv.parser.ParseResult;

/**
 * Member 2: assembly editor.
 *
 * - Syntax highlighting for instructions, the custom XWSUM and MAC, registers, numbers, labels and comments.
 * - The text is parsed shortly after every edit. Mistakes get a red underline, a red line number,
 *   a hover tooltip and an entry in the error list (click it to jump to the line).
 * - Selecting an example loads it immediately. Valid edits load after a short typing pause.
 *   Errors prevent loading; the edit listener lets the controller pause and disable stale code.
 * - While the loaded code runs, the line numbers show which pipeline stage each line is in.
 */
public final class AssemblyEditorPanel extends JPanel {

    /** Receives the parsed program and its workload name (used for run comparisons). */
    public interface LoadListener {
        void programLoaded(List<Instruction> program, String workloadId);
    }

    /** Workload name for code typed or edited by the user. */
    public static final String EDITOR_WORKLOAD = "editor-program";

    static final Color MNEMONIC = UiTheme.BLUE;
    static final Color CUSTOM = new Color(124, 58, 237);
    static final Color REGISTER = new Color(14, 116, 144);
    static final Color NUMBER = new Color(180, 83, 9);
    static final Color COMMENT = new Color(120, 138, 160);
    static final Color ERROR_RED = new Color(220, 38, 38);
    private static final Color ERROR_LINE = new Color(254, 242, 242);
    private static final Color GOOD = new Color(21, 128, 61);
    private static final String[] STAGES = {"IF", "ID", "EX", "MEM", "WB"};
    private static final Pattern NUMBER_TOKEN = Pattern.compile("[+-]?(0[xX][0-9a-fA-F]+|0[bB][01]+|[0-9]+)");

    private final Editor editor = new Editor();
    private final StyledDocument document = editor.getStyledDocument();
    private final Gutter gutter = new Gutter();
    private final JComboBox<String> examples;
    private final JLabel status = UiTheme.label(" ", 12, false, UiTheme.MUTED);
    private final DefaultListModel<ParseError> errorModel = new DefaultListModel<>();
    private final JList<ParseError> errorList = new JList<>(errorModel);
    private final JScrollPane errorScroll = new JScrollPane(errorList);
    private final Timer refreshTimer = new Timer(150, event -> refreshNow());
    private final UndoManager undo = new UndoManager();
    private CompoundEdit grouping; // non-null while setText groups its edits

    private LoadListener listener = (program, workload) -> { };
    private Runnable editListener = () -> { };
    private boolean selectingExample;
    private ParseResult result = AssemblyParser.parse("");
    private String loadedText;               // the text currently running, or null
    private final Map<Integer, String> stageTags = new TreeMap<>(); // editor line -> "EX", ...

    public AssemblyEditorPanel() {
        this(false);
    }

    /** Compact editor used below the pipeline in the integrated workspace. */
    AssemblyEditorPanel(boolean compact) {
        super(new BorderLayout(0, compact ? 6 : 12));
        setOpaque(false);

        String[] names = ExamplePrograms.ALL.stream().map(Example::name).toArray(String[]::new);
        examples = new JComboBox<>(names);
        examples.setName("program-examples");
        UiTheme.styleCombo(examples);

        buildEditor();
        add(compact ? compactHeader() : header(), BorderLayout.NORTH);
        add(editorScroll(), BorderLayout.CENTER);
        JComponent footer = footer();
        if (compact) {
            errorScroll.setPreferredSize(new Dimension(100, 48));
        }
        add(footer, BorderLayout.SOUTH);

        refreshTimer.setRepeats(false);
        examples.addActionListener(event -> {
            if (!selectingExample && examples.getSelectedIndex() >= 0) openExample(examples.getSelectedIndex());
        });
        refreshNow();
    }

    // ---- public API ----

    private JComponent compactHeader() {
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.setOpaque(false);
        header.add(UiTheme.label("Program", 16, true, UiTheme.INK), BorderLayout.WEST);
        header.add(examples, BorderLayout.CENTER);
        return header;
    }

    void setEditListener(Runnable listener) { editListener = java.util.Objects.requireNonNull(listener); }

    public void setLoadListener(LoadListener listener) {
        this.listener = listener == null ? (program, workload) -> { } : listener;
    }

    public String text() {
        try {
            return document.getText(0, document.getLength());
        } catch (BadLocationException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Replaces the code (undoable) and re-checks it immediately. */
    public void setText(String text) {
        // Replacing text is a remove plus an insert; group them so one Undo restores the old code.
        grouping = new CompoundEdit();
        try {
            editor.setText(text == null ? "" : text);
        } finally {
            grouping.end();
            undo.addEdit(grouping);
            grouping = null;
        }
        editor.setCaretPosition(0);
        refreshNow();
    }

    /** Selects and loads an example once without recursively firing the dropdown action. */
    public void openExample(int index) {
        selectingExample = true;
        try {
            examples.setSelectedIndex(index);
            setText(ExamplePrograms.ALL.get(index).source());
        } finally {
            selectingExample = false;
        }
    }

    /** Parses the code and, if it is valid, sends it to the processor. Returns true if loaded. */
    public boolean loadProgram() {
        refreshNow();
        if (!result.ok() || result.instructions().isEmpty()) {
            Toolkit.getDefaultToolkit().beep();
            return false;
        }
        return true;
    }

    /** Called with every processor snapshot: shows which line is in which stage. */
    public void showSnapshot(ProcessorSnapshot snapshot) {
        stageTags.clear();
        if (loadedText != null && loadedText.equals(text())) {
            List<StageView> stages = snapshot.stages();
            for (int i = 0; i < stages.size(); i++) {
                Instruction instruction = stages.get(i).instruction();
                if (instruction != null) stageTags.merge(instruction.sourceLine(), STAGES[i], (a, b) -> a + "/" + b);
            }
        }
        repaintAll();
    }

    /** The workload name: an example's id if the code is exactly that example, otherwise "editor-program". */
    static String workloadFor(String text) {
        for (Example example : ExamplePrograms.ALL) {
            if (normalise(example.source()).equals(normalise(text))) return example.id();
        }
        return EDITOR_WORKLOAD;
    }

    // ---- package-private hooks for EditorChecks ----

    ParseResult result() { return result; }
    boolean loadEnabled() { return result.ok() && !result.instructions().isEmpty(); }
    String statusText() { return status.getText(); }
    String stageTag(int line) { return stageTags.get(line); }
    JTextPane editorComponent() { return editor; }
    int errorRows() { return errorModel.size(); }
    void undo() { if (undo.canUndo()) undo.undo(); refreshNow(); }
    void redo() { if (undo.canRedo()) undo.redo(); refreshNow(); }

    Color colourAt(int offset) {
        return StyleConstants.getForeground(document.getCharacterElement(offset).getAttributes());
    }

    // ---- checking and colouring ----

    /** Re-parse, re-colour and refresh the error display now (normally runs 150 ms after typing stops). */
    void refreshNow() {
        refreshTimer.stop();
        String text = text();
        result = AssemblyParser.parse(text);
        colour(text);
        errorModel.clear();
        for (ParseError error : result.errors()) errorModel.addElement(error);
        errorScroll.setVisible(!result.errors().isEmpty());
        if (loadedText != null && !loadedText.equals(text)) stageTags.clear();
        if (result.ok() && !result.instructions().isEmpty() && !text.equals(loadedText)) {
            loadedText = text;
            stageTags.clear();
            listener.programLoaded(result.instructions(), workloadFor(text));
        }
        updateStatus();
        gutter.revalidate();
        revalidate();
        repaintAll();
    }

    private void updateStatus() {
        int errors = result.errors().size();
        int count = result.instructions().size();
        boolean loaded = loadedText != null && loadedText.equals(text());
        if (errors > 0) {
            status.setForeground(ERROR_RED);
            status.setText(errors == 1 ? "1 error: fix it to load the program." : errors + " errors: fix them to load the program.");
        } else if (count == 0) {
            status.setForeground(UiTheme.MUTED);
            status.setText("Write supported assembly, or select an example.");
        } else if (loaded) {
            status.setForeground(GOOD);
            status.setText("Loaded: " + count + (count == 1 ? " instruction." : " instructions.") + " Use Step or Run.");
        } else {
            status.setForeground(UiTheme.INK);
            status.setText((loadedText == null ? "Ready: " : "Edited. ") + count
                    + (count == 1 ? " instruction." : " instructions.") + " Loading automatically.");
        }
    }

    /** A small lexer for colouring only; the parser decides what is valid. */
    private void colour(String text) {
        SimpleAttributeSet plain = style(UiTheme.INK, false, false);
        document.setCharacterAttributes(0, document.getLength(), plain, true);
        int lineStart = 0;
        for (String line : text.split("\n", -1)) {
            int comment = line.indexOf('#');
            int end = comment < 0 ? line.length() : comment;
            if (comment >= 0) {
                document.setCharacterAttributes(lineStart + comment, line.length() - comment,
                        style(COMMENT, false, true), true);
            }
            int i = 0;
            while (i < end) {
                if (!isWordChar(line.charAt(i))) { i++; continue; }
                int start = i;
                while (i < end && isWordChar(line.charAt(i))) i++;
                String word = line.substring(start, i);
                SimpleAttributeSet style = styleFor(word, line, i, end);
                if (style != null) document.setCharacterAttributes(lineStart + start, i - start, style, true);
            }
            lineStart += line.length() + 1;
        }
    }

    private static SimpleAttributeSet styleFor(String word, String line, int after, int end) {
        String lower = word.toLowerCase(Locale.ROOT);
        int next = after;
        while (next < end && Character.isWhitespace(line.charAt(next))) next++;
        if (next < end && line.charAt(next) == ':') return style(UiTheme.INK, true, false); // label definition
        if (lower.startsWith(".")) return style(COMMENT, true, false);                   // directive
        if (lower.equals("xwsum") || lower.equals("mac")) return style(CUSTOM, true, false);
        if (AssemblyParser.MNEMONICS.contains(lower)) return style(MNEMONIC, true, false);
        if (AssemblyParser.REGISTER_NAMES.contains(lower)) return style(REGISTER, false, false);
        if (NUMBER_TOKEN.matcher(word).matches()) return style(NUMBER, false, false);
        return null; // label use or unknown word: plain ink
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == '+' || c == '-';
    }

    private static SimpleAttributeSet style(Color colour, boolean bold, boolean italic) {
        SimpleAttributeSet set = new SimpleAttributeSet();
        StyleConstants.setForeground(set, colour);
        StyleConstants.setBold(set, bold);
        StyleConstants.setItalic(set, italic);
        return set;
    }

    private static String normalise(String text) {
        return text.replace("\r\n", "\n").strip().replaceAll("[ \t]+\n", "\n");
    }

    // ---- layout ----

    private void buildEditor() {
        editor.setFont(UiTheme.mono(13));
        editor.setForeground(UiTheme.INK);
        editor.setCaretColor(UiTheme.INK);
        editor.setSelectionColor(new Color(191, 219, 254));
        editor.setOpaque(false); // Editor paints its own background and line tints.
        editor.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        editor.setToolTipText(""); // enables per-position tooltips

        document.addDocumentListener(new DocumentListener() {
            private void edited() {
                loadedText = null;
                stageTags.clear();
                editListener.run();
                refreshTimer.restart();
            }
            @Override public void insertUpdate(DocumentEvent e) { edited(); }
            @Override public void removeUpdate(DocumentEvent e) { edited(); }
            @Override public void changedUpdate(DocumentEvent e) { } // colouring only
        });
        // Undo typing, not the colouring changes.
        document.addUndoableEditListener(event -> {
            if (event.getEdit() instanceof AbstractDocument.DefaultDocumentEvent change
                    && change.getType() == DocumentEvent.EventType.CHANGE) {
                return;
            }
            if (grouping != null) grouping.addEdit(event.getEdit());
            else undo.addEdit(event.getEdit());
        });

        // Ctrl on Windows/Linux, Cmd on macOS. Headless test runs cannot ask the toolkit.
        int shortcut = java.awt.GraphicsEnvironment.isHeadless()
                ? InputEvent.CTRL_DOWN_MASK : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, shortcut), "load", this::loadProgram);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Z, shortcut), "undo", () -> {
            try { if (undo.canUndo()) undo.undo(); } catch (CannotUndoException ignored) { }
        });
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Y, shortcut), "redo", () -> {
            try { if (undo.canRedo()) undo.redo(); } catch (CannotRedoException ignored) { }
        });
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Z, shortcut | InputEvent.SHIFT_DOWN_MASK), "redo", null);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, 0), "indent", () -> editor.replaceSelection("    "));
    }

    private void bind(KeyStroke key, String name, Runnable action) {
        editor.getInputMap().put(key, name);
        if (action != null) {
            editor.getActionMap().put(name, new AbstractAction() {
                @Override public void actionPerformed(ActionEvent event) { action.run(); }
            });
        }
    }

    private JComponent header() {
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel title = UiTheme.label("Program", 20, true, UiTheme.INK);
        JLabel hint = UiTheme.label("Select an example or type supported assembly. Changes load automatically.", 11, false, UiTheme.MUTED);

        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.add(examples, BorderLayout.CENTER);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        for (JComponent c : new JComponent[]{title, hint, row}) c.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.add(title);
        header.add(Box.createVerticalStrut(4));
        header.add(hint);
        header.add(Box.createVerticalStrut(12));
        header.add(row);
        return header;
    }

    private JComponent editorScroll() {
        JScrollPane scroll = new JScrollPane(editor);
        UiTheme.styleScroll(scroll);
        scroll.setRowHeaderView(gutter);
        scroll.getRowHeader().setBackground(UiTheme.PAGE);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.LINE));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    private JComponent footer() {
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);

        errorList.setFont(UiTheme.font(12, false));
        errorList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        errorList.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                    boolean selected, boolean focus) {
                ParseError error = (ParseError) value;
                // Wrap to the visible width minus padding and scrollbar. Swing HTML scales CSS px by 1.3.
                int visible = errorScroll.getViewport().getWidth();
                int width = (int) ((visible > 0 ? Math.max(150, visible - 30) : 300) / 1.3);
                String html = "<html><div style='width:" + width + "px'><b>Line " + error.line() + ":</b> "
                        + escape(error.message()) + "</div></html>";
                super.getListCellRendererComponent(list, html, index, selected, focus);
                setForeground(selected ? UiTheme.INK : ERROR_RED);
                setBackground(selected ? UiTheme.TINT : UiTheme.WHITE);
                setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
                return this;
            }
        });
        errorList.addListSelectionListener(event -> {
            ParseError error = errorList.getSelectedValue();
            if (!event.getValueIsAdjusting() && error != null) jumpTo(error);
        });
        UiTheme.styleScroll(errorScroll);
        errorScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        errorScroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                // Row heights depend on the wrap width: make the list measure them again.
                errorList.setFixedCellHeight(1);
                errorList.setFixedCellHeight(-1);
            }
        });
        errorScroll.setBorder(BorderFactory.createLineBorder(new Color(254, 202, 202)));
        errorScroll.setPreferredSize(new Dimension(100, 110));
        errorScroll.setVisible(false);

        footer.add(errorScroll, BorderLayout.CENTER);
        footer.add(status, BorderLayout.SOUTH);
        return footer;
    }

    private void jumpTo(ParseError error) {
        int start = offset(error.line(), error.column());
        if (start < 0) return;
        editor.requestFocusInWindow();
        editor.select(start, Math.min(start + error.length(), lineEnd(error.line())));
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void repaintAll() {
        editor.repaint();
        gutter.repaint();
    }

    // ---- geometry helpers ----

    /** Document offset of (line, column), or -1 if the line does not exist. */
    private int offset(int line, int column) {
        Element root = document.getDefaultRootElement();
        if (line < 1 || line > root.getElementCount()) return -1;
        Element element = root.getElement(line - 1);
        return Math.min(element.getStartOffset() + column, lineEnd(line));
    }

    /** Offset just before the line's newline. */
    private int lineEnd(int line) {
        Element element = document.getDefaultRootElement().getElement(line - 1);
        return Math.min(element.getEndOffset() - 1, document.getLength());
    }

    private Rectangle lineBounds(int line) {
        int start = offset(line, 0);
        if (start < 0) return null;
        try {
            Rectangle2D r = editor.modelToView2D(start);
            return r == null ? null : r.getBounds();
        } catch (BadLocationException e) {
            return null;
        }
    }

    // ---- painted components ----

    /** The text area: no line wrapping, plus line tints, red squiggles and error tooltips. */
    private final class Editor extends JTextPane {
        @Override public boolean getScrollableTracksViewportWidth() {
            // Keep long lines on one line, like a code editor, unless they already fit.
            return getParent() == null || getUI().getPreferredSize(this).width <= getParent().getSize().width;
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setColor(UiTheme.WHITE);
            g.fillRect(0, 0, getWidth(), getHeight());
            for (Integer line : stageTags.keySet()) tintLine(g, line, UiTheme.WRITE);
            for (ParseError error : result.errors()) tintLine(g, error.line(), ERROR_LINE);
            g.dispose();
            super.paintComponent(graphics);
            Graphics2D squiggles = (Graphics2D) graphics.create();
            squiggles.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            squiggles.setColor(ERROR_RED);
            for (ParseError error : result.errors()) squiggle(squiggles, error);
            squiggles.dispose();
        }

        private void tintLine(Graphics2D g, int line, Color colour) {
            Rectangle r = lineBounds(line);
            if (r == null) return;
            g.setColor(colour);
            g.fillRect(0, r.y, getWidth(), r.height);
        }

        private void squiggle(Graphics2D g, ParseError error) {
            int start = offset(error.line(), error.column());
            if (start < 0) return;
            int end = Math.min(start + Math.max(error.length(), 1), lineEnd(error.line()));
            if (end <= start) { // nothing to underline at the end of a line: mark the last character
                start = Math.max(offset(error.line(), 0), start - 1);
                end = start + 1;
                if (end > lineEnd(error.line())) return;
            }
            try {
                Rectangle2D a = modelToView2D(start);
                Rectangle2D b = modelToView2D(end);
                if (a == null || b == null) return;
                int y = (int) (a.getY() + a.getHeight()) - 2;
                int x = (int) a.getX();
                int right = (int) b.getX();
                for (; x < right; x += 4) {
                    g.drawLine(x, y, x + 2, y - 2);
                    g.drawLine(x + 2, y - 2, x + 4, y);
                }
            } catch (BadLocationException ignored) {
                // The text changed while painting; the next refresh repaints.
            }
        }

        @Override public String getToolTipText(MouseEvent event) {
            int position = viewToModel2D(new Point(event.getX(), event.getY()));
            Element root = document.getDefaultRootElement();
            int line = root.getElementIndex(position) + 1;
            List<String> messages = new ArrayList<>();
            for (ParseError error : result.errors()) {
                if (error.line() == line) messages.add(escape(error.message()));
            }
            return messages.isEmpty() ? null : "<html>" + String.join("<br>", messages) + "</html>";
        }
    }

    /** Line numbers, error markers and the pipeline stage of each running line. */
    private final class Gutter extends JComponent {
        private static final int TAG_WIDTH = 38;

        Gutter() {
            setFont(UiTheme.mono(12));
        }

        @Override public Dimension getPreferredSize() {
            FontMetrics metrics = getFontMetrics(getFont());
            int lines = document.getDefaultRootElement().getElementCount();
            int digits = Math.max(2, String.valueOf(lines).length());
            return new Dimension(10 + digits * metrics.charWidth('0') + 6 + TAG_WIDTH,
                    editor.getPreferredSize().height);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(UiTheme.PAGE);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(UiTheme.LINE);
            g.drawLine(getWidth() - 1, 0, getWidth() - 1, getHeight());

            java.util.Set<Integer> errorLines = new java.util.HashSet<>();
            for (ParseError error : result.errors()) errorLines.add(error.line());

            FontMetrics metrics = g.getFontMetrics(getFont());
            Rectangle clip = g.getClipBounds();
            int count = document.getDefaultRootElement().getElementCount();
            int numberRight = getWidth() - TAG_WIDTH - 6;
            for (int line = 1; line <= count; line++) {
                Rectangle r = lineBounds(line);
                if (r == null) continue;
                if (clip != null && (r.y > clip.y + clip.height || r.y + r.height < clip.y)) continue;
                int baseline = r.y + (r.height + metrics.getAscent() - metrics.getDescent()) / 2;

                boolean bad = errorLines.contains(line);
                g.setFont(bad ? getFont().deriveFont(java.awt.Font.BOLD) : getFont());
                g.setColor(bad ? ERROR_RED : UiTheme.MUTED);
                String number = String.valueOf(line);
                g.drawString(number, numberRight - g.getFontMetrics().stringWidth(number), baseline);

                String tag = stageTags.get(line);
                if (tag != null) {
                    g.setFont(UiTheme.font(9, true));
                    FontMetrics small = g.getFontMetrics();
                    int width = Math.min(TAG_WIDTH - 4, small.stringWidth(tag) + 8);
                    int x = getWidth() - TAG_WIDTH + (TAG_WIDTH - width) / 2 - 2;
                    int height = Math.min(r.height - 2, 15);
                    int y = r.y + (r.height - height) / 2;
                    g.setColor(UiTheme.BLUE);
                    g.fillRoundRect(x, y, width, height, 8, 8);
                    g.setColor(UiTheme.WHITE);
                    g.drawString(tag, x + (width - small.stringWidth(tag)) / 2,
                            y + (height + small.getAscent() - small.getDescent()) / 2);
                }
            }
            g.dispose();
        }
    }
}
