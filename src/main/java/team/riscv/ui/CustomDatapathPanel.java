// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

import team.riscv.isa.InstructionEncoding;
import team.riscv.model.Instruction;
import team.riscv.model.Instruction.Operation;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.model.ProcessorSnapshot.StageView;

/**
 * Member 2, Module F: shows how the custom instructions XWSUM and MAC are decoded and how their
 * values move through the datapath.
 *
 * Top: the 32-bit instruction word split into its fields, with the custom-0 opcode highlighted.
 * Middle: a five-stage datapath. The parts the instruction uses light up for the stage it is in:
 *   IF  fetch the word
 *   ID  the decoder recognises custom-0 (funct3 picks XWSUM or MAC) and sets CustomSel = 1;
 *       XWSUM reads rs1 and rs2; MAC also reads rd, its accumulator (a third read port)
 *   EX  XWSUM: rs2 << 1, + rs2 (= 3 * rs2), + rs1.   MAC: rs1 * rs2, + old rd.
 *       The MUX picks this result instead of the ALU's. The steps play one after another.
 *   MEM nothing to do; the result passes through
 *   WB  rd is written
 * Bottom: a sentence explaining the current step with the real values.
 *
 * Every number shown comes from the processor's snapshots (rs1Value, rs2Value, accValue,
 * doubledRs2, tripledRs2, product, result, opcode, funct3, funct7, customSelected), never from a
 * separate calculation. If several custom instructions are in flight, the one in the most
 * interesting stage is shown, in the order EX, ID, MEM, WB, IF.
 */
public final class CustomDatapathPanel extends JPanel {

    /** Where the shown custom instruction is. NONE means none is in the pipeline this cycle. */
    enum Focus { NONE, IF, ID, EX, MEM, WB }

    static final Color ACTIVE = new Color(124, 58, 237);
    private static final Color ACTIVE_FILL = new Color(237, 233, 254);
    private static final Color DONE = new Color(167, 139, 250);
    private static final Color DONE_FILL = new Color(250, 248, 255);
    private static final Color IDLE = new Color(203, 213, 225);
    private static final Color WAIT = new Color(217, 119, 6);
    private static final Color WAIT_FILL = new Color(255, 247, 237);
    private static final int EX_PHASES = 3;
    private static final int[] PRIORITY = {2, 1, 3, 4, 0}; // EX, ID, MEM, WB, IF

    private final EncodingView encodingView = new EncodingView();
    private final DatapathView datapathView = new DatapathView();
    private final JLabel explanation = new JLabel();
    private final JLabel stageLabel = UiTheme.label(" ", 12, true, ACTIVE);
    private final Timer exTimer;

    private final javax.swing.JTextArea formula = ResponsiveLayout.text(" ", 13, false, UiTheme.MUTED);
    private final javax.swing.JTextArea title = ResponsiveLayout.text("Custom instructions: XWSUM and MAC", 22, true, UiTheme.INK);
    private final javax.swing.JButton showXwsum = UiTheme.button("XWSUM", false);
    private final javax.swing.JButton showMac = UiTheme.button("MAC", false);
    private final javax.swing.JCheckBox showEncoding = new javax.swing.JCheckBox("Encoding", true);
    private final JPanel encodingSection = new JPanel(new BorderLayout(0, 6));
    private Boolean encodingChoice;

    private List<Instruction> program = List.of();
    private Operation preferred = Operation.XWSUM; // which custom instruction to show while none is running
    private Focus focus = Focus.NONE;
    private StageView view;                    // the shown instruction's stage data, or null
    private long exInstance;                   // instance whose EX animation is playing
    private int exPhase = EX_PHASES;           // 1..3 while animating EX; 3 when complete
    private long cycle;
    private String explanationBody = "";

    public CustomDatapathPanel() {
        super(new BorderLayout(0, 16));
        setOpaque(false);

        exTimer = new Timer(380, event -> {
            if (exPhase < EX_PHASES) exPhase++;
            if (exPhase >= EX_PHASES) ((Timer) event.getSource()).stop();
            updateExplanation();
            datapathView.repaint();
        });

        add(header(), BorderLayout.NORTH);
        JPanel diagramCard = UiTheme.card();
        diagramCard.setLayout(new BorderLayout(0, 10));
        JPanel diagramTitle = new JPanel(new BorderLayout());
        diagramTitle.setOpaque(false);
        diagramTitle.add(UiTheme.label("DATAPATH", 10, true, UiTheme.MUTED), BorderLayout.WEST);
        diagramTitle.add(stageLabel, BorderLayout.EAST);
        diagramCard.add(diagramTitle, BorderLayout.NORTH);
        diagramCard.add(datapathView, BorderLayout.CENTER);
        explanation.setFont(UiTheme.font(13, false));
        explanation.setForeground(UiTheme.INK);
        explanation.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 2));
        diagramCard.add(explanation, BorderLayout.SOUTH);
        add(diagramCard, BorderLayout.CENTER);
        datapathView.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) { renderExplanation(); }
        });

        updateExplanation();
    }

    @Override public void doLayout() {
        // Prioritise the live diagram in a shallow split. The user can always expand encoding.
        boolean encodingVisible = encodingChoice != null ? encodingChoice : getHeight() >= 500;
        boolean compact = getHeight() < 500;
        title.setFont(UiTheme.font(compact ? 18 : 22, true));
        formula.setVisible(getHeight() >= 360);
        if (encodingSection.isVisible() != encodingVisible) {
            encodingSection.setVisible(encodingVisible);
            showEncoding.setSelected(encodingVisible);
            revalidate();
        }
        super.doLayout();
    }

    // ---- public API ----

    /** Called when a new program is loaded, so the encoding can be shown before running. */
    public void setProgram(List<Instruction> program) {
        this.program = List.copyOf(program);
        for (Instruction instruction : program) {
            if (instruction.isCustom()) { preferred = instruction.operation(); break; }
        }
        focus = Focus.NONE;
        view = null;
        exInstance = 0;
        exPhase = EX_PHASES;
        exTimer.stop();
        cycle = 0;
        updateExplanation();
        repaint();
    }

    /** Called with every processor snapshot. */
    public void showSnapshot(ProcessorSnapshot snapshot) {
        cycle = snapshot.cycleCount();
        List<StageView> stages = snapshot.stages();
        focus = Focus.NONE;
        view = null;
        for (int index : PRIORITY) {
            StageView stage = stages.get(index);
            if (stage.instruction() != null && stage.instruction().isCustom()) {
                focus = Focus.values()[index + 1];
                view = stage;
                break;
            }
        }
        if (focus == Focus.EX && view.instanceId() != exInstance) {
            // A new custom instruction reached EX: play its three EX steps.
            exInstance = view.instanceId();
            exPhase = 1;
            if (isShowing()) exTimer.restart(); else exPhase = EX_PHASES;
        } else if (focus != Focus.EX) {
            exTimer.stop();
            exPhase = EX_PHASES;
        }
        updateExplanation();
        repaint();
    }

    // ---- package-private hooks for DatapathChecks ----

    Focus focus() { return focus; }
    int exPhase() { return exPhase; }
    String explanationText() { return explanation.getText(); }
    void finishAnimation() { exTimer.stop(); exPhase = EX_PHASES; updateExplanation(); repaint(); }
    Instruction shownInstruction() { return shown(); }
    void prefer(Operation operation) { preferred = operation; updateExplanation(); repaint(); }

    // ---- state helpers ----

    /** The running custom instruction, else the program's first one of the chosen kind, else an example. */
    private Instruction shown() {
        if (view != null) return view.instruction();
        for (Instruction instruction : program) {
            if (instruction.operation() == preferred) return instruction;
        }
        return preferred == Operation.MAC
                ? new Instruction(Operation.MAC, 10, 5, 6, 0, 0, 1)     // template: mac x10, x5, x6
                : new Instruction(Operation.XWSUM, 3, 1, 2, 0, 0, 1);  // template: xwsum x3, x1, x2
    }

    private boolean mac() {
        return shown().operation() == Operation.MAC;
    }

    /** The diagram uses the same x0 write suppression as the processor. */
    boolean registerWriteEnabled() { return shown().writesRegister(); }

    private boolean programHasCustom() {
        return program.stream().anyMatch(Instruction::isCustom);
    }

    private Integer value(String key) {
        if (view == null) return null;
        Map<String, Integer> values = view.values();
        return values.get(key);
    }

    private boolean stalled() {
        return focus == Focus.ID && view != null && view.stalled();
    }

    /** Has the shown instruction reached (or passed) this point? Used to colour parts as done. */
    private boolean reached(Focus stage, int phase) {
        if (focus == Focus.NONE) return false;
        if (focus.ordinal() != stage.ordinal()) return focus.ordinal() > stage.ordinal();
        return stage != Focus.EX || exPhase >= phase;
    }

    private boolean activeNow(Focus stage, int phase) {
        if (focus != stage) return false;
        return stage != Focus.EX || exPhase == phase || (phase == 3 && exPhase >= 3);
    }

    // ---- text ----

    private JComponent header() {
        JPanel card = UiTheme.card();
        card.setLayout(new BorderLayout(0, 12));

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        formula.setFont(UiTheme.mono(13));
        title.setAlignmentX(LEFT_ALIGNMENT);
        formula.setAlignmentX(LEFT_ALIGNMENT);
        titles.add(title);
        titles.add(Box.createVerticalStrut(4));
        titles.add(formula);

        // Choose which instruction to show while neither is running.
        JPanel chooser = new JPanel(ResponsiveLayout.flow(java.awt.FlowLayout.RIGHT, 4));
        chooser.setOpaque(false);
        chooser.add(UiTheme.label("Show:", 12, false, UiTheme.MUTED));
        showXwsum.setToolTipText("Show XWSUM while no custom instruction is running.");
        showMac.setToolTipText("Show MAC while no custom instruction is running.");
        showXwsum.addActionListener(event -> prefer(Operation.XWSUM));
        showMac.addActionListener(event -> prefer(Operation.MAC));
        chooser.add(showXwsum);
        chooser.add(showMac);
        showEncoding.setOpaque(false);
        showEncoding.setFont(UiTheme.font(11, false));
        showEncoding.setForeground(UiTheme.MUTED);
        showEncoding.setToolTipText("Show or hide instruction encoding to give the live diagram more space.");
        showEncoding.addActionListener(event -> {
            encodingChoice = showEncoding.isSelected();
            revalidate();
            repaint();
        });
        chooser.add(showEncoding);

        JPanel top = new JPanel(ResponsiveLayout.pair(720, 0.60, 8));
        top.setOpaque(false);
        top.add(titles);
        top.add(chooser);
        card.add(top, BorderLayout.NORTH);

        JPanel encoding = encodingSection;
        encoding.setOpaque(false);
        encoding.add(UiTheme.label("INSTRUCTION ENCODING (R-TYPE, CUSTOM-0 OPCODE)", 10, true, UiTheme.MUTED), BorderLayout.NORTH);
        encoding.add(encodingView, BorderLayout.CENTER);
        card.add(encoding, BorderLayout.CENTER);
        return card;
    }

    private void updateExplanation() {
        Instruction ins = shown();
        String rd = "x" + ins.rd(), rs1 = "x" + ins.rs1(), rs2 = "x" + ins.rs2();
        String name = ins.operation().name();
        boolean mac = mac();
        formula.setText(mac
                ? "MAC rd, rs1, rs2   →   rd = rd + rs1 × rs2  (multiply-accumulate, low 32 bits)"
                : "XWSUM rd, rs1, rs2   →   rd = rs1 + 3 × rs2  (low 32 bits)");
        String text;
        String stage;
        switch (focus) {
            case NONE -> {
                stage = " ";
                text = !programHasCustom()
                        ? "The loaded program has no custom instruction. Select <b>x1 + 3*x2 with XWSUM</b> or"
                          + " <b>Dot product with MAC</b> in the Program menu, then press Step to follow it here."
                        : "Press <b>Step</b> or <b>Run</b> in the left workspace. When <b>" + PipelinePanel.format(ins)
                          + "</b> enters the pipeline, the parts it uses light up here.";
            }
            case IF -> {
                stage = "Cycle " + cycle + "  ·  IF";
                text = "<b>IF:</b> the word " + hex(ins) + " is fetched from address " + ins.address()
                        + ". The processor does not know yet that it is a custom instruction.";
            }
            case ID -> {
                stage = "Cycle " + cycle + "  ·  ID" + (stalled() ? " (stalled)" : "");
                String decode = "<b>ID:</b> opcode <b>0001011</b> is custom-0 and funct3 = " + (mac ? "001" : "000")
                        + " selects " + name + ", so the decoder sets CustomSel = 1 and turns register write "
                        + (registerWriteEnabled() ? "on. " : "off because the destination is x0. ");
                String reads = mac
                        ? "MAC reads three registers: " + rs1 + " = " + value("rs1Value") + ", " + rs2 + " = "
                          + value("rs2Value") + " and the accumulator " + rd + " = " + value("accValue")
                          + " (a third read port, because MAC adds to the old " + rd + ")."
                        : rs1 + " = " + value("rs1Value") + " and " + rs2 + " = " + value("rs2Value")
                          + " are read from the register file.";
                // Only mention the accumulator when that is what MAC is actually waiting for.
                boolean waitsForAcc = mac && stalled() && view.stallReason().contains("x" + ins.rd() + " ");
                String why = waitsForAcc ? " " + rd + " is MAC's accumulator: it must be up to date, because MAC adds"
                        + " to its old value." : "";
                text = stalled()
                        ? decode + "<br><span style='color:#b45309'>It waits: " + escape(view.stallReason())
                          + " There is no forwarding, so " + name + " stalls in ID like any dependent instruction."
                          + why + "</span>"
                        : decode + reads;
            }
            case EX -> {
                stage = "Cycle " + cycle + "  ·  EX  (step " + exPhase + " of 3)";
                Integer a = value("rs1Value"), b = value("rs2Value"), r = value("result");
                String step1, step2, step3;
                if (mac) {
                    Integer p = value("product"), acc = value("accValue");
                    step1 = "1) multiply " + rs1 + " × " + rs2 + ": " + a + " × " + b + " = " + p;
                    step2 = "2) add the accumulator " + rd + ": " + acc + " + " + p + " = " + r;
                    step3 = "3) the MUX passes this result, not the ALU's, because CustomSel = 1.";
                } else {
                    Integer d = value("doubledRs2"), t = value("tripledRs2");
                    step1 = "1) " + rs2 + " shifted left by 1: " + b + " → " + d;
                    step2 = "2) add " + rs2 + " again: " + d + " + " + b + " = " + t + " (3 × " + rs2 + ")";
                    step3 = "3) add " + rs1 + ": " + a + " + " + t + " = " + r
                            + ". The MUX passes this result, not the ALU's, because CustomSel = 1.";
                }
                text = "<b>EX:</b> " + step1 + (exPhase >= 2 ? ";  " + step2 : "") + (exPhase >= 3 ? ";  " + step3 : "");
            }
            case MEM -> {
                stage = "Cycle " + cycle + "  ·  MEM";
                text = "<b>MEM:</b> " + name + " does not read or write data memory. The result " + value("result")
                        + " just passes through to write-back.";
            }
            case WB -> {
                stage = "Cycle " + cycle + "  ·  WB";
                text = "<b>WB:</b> " + (registerWriteEnabled() ? rd + " ← " + value("result")
                        : "Result " + value("result") + " discarded; x0 remains 0") + ". " + name + " retires: " + (mac
                        ? "one instruction replaced a whole multiply-by-repeated-addition loop, which is why the"
                          + " dot product needs far fewer cycles."
                        : "one instruction did the work of three dependent ADDs, so the program needs fewer"
                          + " instructions and fewer stalls.");
            }
            default -> throw new IllegalStateException();
        }
        stageLabel.setText(stage);
        explanationBody = text;
        renderExplanation();
    }

    /** Swing HTML cannot wrap to a percentage width, so wrap to the card's current width in pixels. */
    private void renderExplanation() {
        int width = Math.max(80, (int) ((datapathView.getWidth() > 0 ? datapathView.getWidth() - 20 : 860) / 1.3));
        explanation.setText("<html><div style='width:" + width + "px'>" + explanationBody + "</div></html>");
    }

    private static String hex(Instruction ins) {
        return String.format("0x%08X", InstructionEncoding.encode(ins));
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ---- painting helpers ----

    private static void prepare(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static void centred(Graphics2D g, String text, double cx, double baseline) {
        FontMetrics m = g.getFontMetrics();
        g.drawString(text, (float) (cx - m.stringWidth(text) / 2.0), (float) baseline);
    }

    /** The 32-bit word split into its six R-type fields. */
    private final class EncodingView extends JComponent {
        private final String[] names = {"funct7", "rs2", "rs1", "funct3", "rd", "opcode"};
        private final int[] widths = {7, 5, 5, 3, 5, 7};
        private final int[] high = {31, 24, 19, 14, 11, 6};

        @Override public Dimension getPreferredSize() {
            return new Dimension(900, Math.max(36, (int) (92 * Math.min(1, getWidth() > 0 ? getWidth() / 900.0 : 1))));
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            prepare(g);
            double scale = Math.min(1.0, Math.min(getWidth() / 900.0, getHeight() / 92.0));
            if (scale <= 0) { g.dispose(); return; }
            g.scale(scale, scale);
            double drawingWidth = getWidth() / scale;
            Instruction ins = shown();
            int word = InstructionEncoding.encode(ins);
            int[] fields = {word >>> 25, (word >>> 20) & 31, (word >>> 15) & 31, (word >>> 12) & 7, (word >>> 7) & 31, word & 127};
            String op = ins.operation().name();
            String rdMeaning = ins.readsRd() ? "x" + ins.rd()
                    + (registerWriteEnabled() ? " (read + write)" : " (read only)") : "x" + ins.rd();
            String[] meaning = {op, "x" + ins.rs2(), "x" + ins.rs1(), op, rdMeaning, "custom-0"};

            int hexWidth = 150;
            double x = 0, unit = (drawingWidth - hexWidth - 12) / 32.0;
            int top = 4, h = 84;
            boolean decoding = focus == Focus.ID;
            for (int i = 0; i < 6; i++) {
                double w = widths[i] * unit;
                boolean control = i == 0 || i == 3 || i == 5;   // fields the decoder checks
                boolean hot = control && (decoding || reached(Focus.ID, 0));
                Color border = hot ? (decoding ? ACTIVE : DONE) : UiTheme.LINE;
                Color fill = hot ? (decoding ? ACTIVE_FILL : DONE_FILL) : UiTheme.WHITE;
                g.setColor(fill);
                g.fillRoundRect((int) x + 2, top, (int) w - 4, h, 10, 10);
                g.setColor(border);
                g.setStroke(new BasicStroke(i == 5 && hot ? 2f : 1f));
                g.drawRoundRect((int) x + 2, top, (int) w - 4, h, 10, 10);

                double cx = x + w / 2;
                g.setFont(UiTheme.font(10, true));
                g.setColor(UiTheme.MUTED);
                centred(g, names[i] + "  [" + high[i] + (widths[i] > 1 ? ":" + (high[i] - widths[i] + 1) : "") + "]", cx, top + 16);
                g.setFont(UiTheme.mono(15).deriveFont(Font.BOLD));
                g.setColor(hot ? ACTIVE : UiTheme.INK);
                centred(g, InstructionEncoding.bits(fields[i], widths[i]), cx, top + 44);
                g.setFont(UiTheme.font(11, i == 5));
                g.setColor(hot ? ACTIVE : UiTheme.MUTED);
                centred(g, meaning[i], cx, top + 66);
                x += w;
            }
            g.setStroke(new BasicStroke(1f));
            double hx = drawingWidth - hexWidth;
            g.setColor(UiTheme.TINT);
            g.fillRoundRect((int) hx, top, hexWidth, h, 10, 10);
            g.setColor(UiTheme.LINE);
            g.drawRoundRect((int) hx, top, hexWidth, h, 10, 10);
            g.setFont(UiTheme.font(10, true));
            g.setColor(UiTheme.MUTED);
            centred(g, "MACHINE WORD", hx + hexWidth / 2.0, top + 16);
            g.setFont(UiTheme.mono(17).deriveFont(Font.BOLD));
            g.setColor(UiTheme.INK);
            centred(g, hex(ins), hx + hexWidth / 2.0, top + 44);
            g.setFont(UiTheme.mono(11));
            g.setColor(UiTheme.MUTED);
            centred(g, PipelinePanel.format(ins).toLowerCase(java.util.Locale.ROOT), hx + hexWidth / 2.0, top + 66);
            g.dispose();
        }
    }

    /** The five-stage datapath, drawn on a 1100 x 400 canvas and scaled to fit. */
    private final class DatapathView extends JComponent {
        private static final double W = 1100, H = 400;
        private final java.util.List<Runnable> deferred = new java.util.ArrayList<>();

        @Override public Dimension getPreferredSize() { return new Dimension(900, 330); }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            prepare(g);
            double scale = Math.min(getWidth() / W, getHeight() / H);
            g.translate((getWidth() - W * scale) / 2, (getHeight() - H * scale) / 2);
            g.scale(scale, scale);
            paintStages(g);
            deferred.clear();
            paintParts(g);
            for (Runnable label : deferred) label.run();
            g.dispose();
        }

        private void paintStages(Graphics2D g) {
            String[] names = {"IF", "ID", "EX", "MEM", "WB"};
            double[] starts = {0, 170, 420, 820, 960};
            double[] ends = {150, 400, 800, 940, 1100};
            for (int i = 0; i < 5; i++) {
                boolean here = focus.ordinal() == i + 1;
                g.setColor(here ? new Color(245, 243, 255) : new Color(250, 252, 255));
                g.fillRoundRect((int) starts[i], 0, (int) (ends[i] - starts[i]), (int) H, 14, 14);
                g.setColor(here ? DONE : UiTheme.LINE);
                g.drawRoundRect((int) starts[i], 0, (int) (ends[i] - starts[i]), (int) H, 14, 14);
                g.setFont(UiTheme.font(13, true));
                g.setColor(here ? ACTIVE : UiTheme.MUTED);
                centred(g, names[i], (starts[i] + ends[i]) / 2, 24);
            }
            // Pipeline registers between stages.
            String[] regs = {"IF/ID", "ID/EX", "EX/MEM", "MEM/WB"};
            double[] at = {160, 410, 810, 950};
            for (int i = 0; i < 4; i++) {
                boolean passed = focus.ordinal() > i + 1;
                g.setColor(passed ? DONE : IDLE);
                g.fillRoundRect((int) at[i] - 4, 50, 8, 330, 4, 4);
                g.setFont(UiTheme.font(9, true));
                g.setColor(UiTheme.MUTED);
                centred(g, regs[i], at[i], 394);
            }
        }

        private void paintParts(Graphics2D g) {
            Instruction ins = shown();
            String rs1 = "x" + ins.rs1(), rs2 = "x" + ins.rs2(), rd = "x" + ins.rd();

            // IF: instruction memory
            part(g, 20, 150, 110, 80, "Instruction", "memory", state(Focus.IF, 0), null);
            wire(g, state(Focus.IF, 0), 130, 190, 156, 190);
            label(g, focus == Focus.IF || reached(Focus.ID, 0) ? hex(ins) : "", 75, 250, state(Focus.IF, 0));

            // ID: decoder and register file
            int id = state(Focus.ID, 0);
            wire(g, id, 164, 190, 190, 190, 190, 110, 236, 110);   // word -> decoder (opcode)
            wire(g, id, 190, 190, 190, 270, 236, 270);             // word -> register numbers
            label(g, "opcode", 212, 100, id);
            label(g, rs1 + "," + rs2, 212, 290, id);
            part(g, 236, 70, 128, 80, "Decoder /", "control", id, null);
            int regState = stalled() ? WAITING : id;
            part(g, 236, 230, 128, 100, "Register", "file", regState, stalled() ? "waiting" : null);
            label(g, focus == Focus.NONE ? "" : "CustomSel = 1", 300, 168, id);

            int ex1 = state(Focus.EX, 1), ex2 = state(Focus.EX, 2), ex3 = state(Focus.EX, 3);
            int readState = stalled() ? IDLE_STATE : id;
            if (mac()) paintMacEx(g, ins, readState, ex1, ex2, ex3);
            else paintXwsumEx(g, ins, readState, ex1, ex2, ex3);

            // EX: result MUX, selected by CustomSel from the decoder
            wire(g, DISABLED, 570, 91, 760, 91, 760, 150, 770, 150);           // ALU result (input 0)
            mux(g, 770, 130, ex3);
            Stroke old = g.getStroke();
            g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{5, 5}, 0));
            g.setColor(colour(reached(Focus.ID, 0) ? (focus == Focus.EX && exPhase >= 3 ? ACTIVE_STATE : DONE_STATE) : IDLE_STATE));
            g.draw(new java.awt.geom.Line2D.Double(364, 110, 785, 110));
            g.draw(new java.awt.geom.Line2D.Double(785, 110, 785, 135));
            g.setStroke(old);
            label(g, "CustomSel", 700, 104, reached(Focus.ID, 0) ? DONE_STATE : IDLE_STATE);

            // MEM: data memory is skipped
            int mem = state(Focus.MEM, 0);
            wire(g, ex3 == IDLE_STATE ? IDLE_STATE : ex3, 800, 167, 806, 167);
            part(g, 845, 220, 80, 70, "Data", "memory", DISABLED, null);
            wire(g, mem, 814, 167, 946, 167);
            label(g, focus.ordinal() >= Focus.MEM.ordinal() ? "pass through" : "", 880, 158, mem);

            // WB: write rd
            int wb = registerWriteEnabled() ? state(Focus.WB, 0) : DISABLED;
            wire(g, wb, 954, 167, 985, 167);
            part(g, 985, 132, 100, 70, registerWriteEnabled() ? "Write " + rd : "Discard result",
                    registerWriteEnabled() ? null : "x0 stays 0", wb, null);
            String written = focus == Focus.WB ? (registerWriteEnabled() ? rd + " ← " + value("result")
                    : "Discard " + value("result") + "; x0 = 0") : "";
            label(g, written, 1035, 226, wb);
        }

        /** XWSUM's EX: rs2 << 1, + rs2 (= 3 x rs2), + rs1. Ends at MUX input 1. */
        private void paintXwsumEx(Graphics2D g, Instruction ins, int readState, int ex1, int ex2, int ex3) {
            String rs1 = "x" + ins.rs1(), rs2 = "x" + ins.rs2();
            // rs1 and rs2 values leave the register file.
            wire(g, readState, 364, 255, 406, 255);
            wire(g, readState, 364, 305, 406, 305);
            label(g, show(value("rs1Value"), rs1), 385, 247, readState);
            label(g, show(value("rs2Value"), rs2), 385, 297, readState);

            // The normal ALU (not used by custom instructions)
            part(g, 470, 60, 100, 62, "ALU", "(not used)", DISABLED, null);
            wire(g, DISABLED, 414, 255, 440, 255, 440, 80, 470, 80);
            wire(g, DISABLED, 414, 305, 450, 305, 450, 102, 470, 102);

            wire(g, ex1, 414, 305, 470, 305);
            part(g, 470, 285, 70, 40, "<< 1", null, ex1, null);
            label(g, show(ex1 == IDLE_STATE ? null : value("doubledRs2"), "2×" + rs2), 562, 297, ex1);
            wire(g, ex1, 540, 305, 590, 305, 590, 285, 610, 285);
            wire(g, ex2, 450, 305, 450, 350, 595, 350, 595, 315, 610, 315);   // rs2 again
            adder(g, 610, 270, ex2);
            label(g, show(ex2 == IDLE_STATE ? null : value("tripledRs2"), "3×" + rs2), 690, 290, ex2);
            wire(g, ex2, 650, 300, 680, 300, 680, 245, 700, 245);
            wire(g, ex3, 430, 255, 430, 215, 700, 215);                        // rs1
            adder(g, 700, 200, ex3);
            label(g, show(ex3 == IDLE_STATE ? null : value("result"), rs1 + " + 3×" + rs2), 722, 192, ex3);
            wire(g, ex3, 740, 230, 760, 230, 760, 185, 770, 185);              // result -> MUX input 1
        }

        /** MAC's EX: rs1 x rs2 in the multiplier, + the accumulator (old rd). Ends at MUX input 1. */
        private void paintMacEx(Graphics2D g, Instruction ins, int readState, int ex1, int ex2, int ex3) {
            String rs1 = "x" + ins.rs1(), rs2 = "x" + ins.rs2(), rd = "x" + ins.rd();
            // Three values leave the register file: rs1, rs2 and the accumulator rd (third read port).
            wire(g, readState, 364, 250, 406, 250);
            wire(g, readState, 364, 282, 406, 282);
            wire(g, readState, 364, 314, 406, 314);
            label(g, show(value("rs1Value"), rs1), 385, 244, readState);
            label(g, show(value("rs2Value"), rs2), 385, 276, readState);
            label(g, show(value("accValue"), rd + " (acc)"), 385, 308, readState);
            label(g, focus == Focus.NONE ? "" : "3 read ports", 300, 348, readState);

            // The normal ALU (not used by custom instructions)
            part(g, 470, 60, 100, 62, "ALU", "(not used)", DISABLED, null);
            wire(g, DISABLED, 414, 250, 440, 250, 440, 80, 470, 80);
            wire(g, DISABLED, 414, 282, 450, 282, 450, 102, 470, 102);

            // Multiplier: rs1 x rs2
            wire(g, ex1, 414, 250, 480, 250);
            wire(g, ex1, 414, 282, 480, 282);
            part(g, 480, 235, 70, 62, "×", "multiply", ex1, null);
            label(g, show(ex1 == IDLE_STATE ? null : value("product"), rs1 + "×" + rs2), 600, 244, ex1);
            wire(g, ex1, 550, 266, 590, 266, 590, 255, 640, 255);

            // Accumulator adder: product + old rd
            wire(g, ex2, 414, 314, 625, 314, 625, 285, 640, 285);
            adder(g, 640, 240, ex2);
            label(g, show(ex2 == IDLE_STATE ? null : value("result"), rd + " + " + rs1 + "×" + rs2), 690, 330, ex2);
            wire(g, ex3, 680, 270, 760, 270, 760, 185, 770, 185);              // result -> MUX input 1
        }

        private static final int IDLE_STATE = 0, DONE_STATE = 1, ACTIVE_STATE = 2, DISABLED = 3, WAITING = 4;

        private int state(Focus stage, int phase) {
            if (activeNow(stage, phase) && !(stage == Focus.ID && stalled() && phase > 0)) return ACTIVE_STATE;
            if (reached(stage, phase)) return DONE_STATE;
            return IDLE_STATE;
        }

        private Color colour(int state) {
            return switch (state) {
                case ACTIVE_STATE -> ACTIVE;
                case DONE_STATE -> DONE;
                case WAITING -> WAIT;
                case DISABLED -> new Color(214, 222, 233);
                default -> IDLE;
            };
        }

        private void part(Graphics2D g, double x, double y, double w, double h, String line1, String line2,
                          int state, String badge) {
            Color fill = switch (state) {
                case ACTIVE_STATE -> ACTIVE_FILL;
                case DONE_STATE -> DONE_FILL;
                case WAITING -> WAIT_FILL;
                case DISABLED -> new Color(248, 250, 252);
                default -> UiTheme.WHITE;
            };
            g.setColor(fill);
            g.fillRoundRect((int) x, (int) y, (int) w, (int) h, 12, 12);
            g.setColor(colour(state));
            g.setStroke(state == DISABLED
                    ? new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{4, 4}, 0)
                    : new BasicStroke(state == ACTIVE_STATE ? 2.4f : 1.4f));
            g.drawRoundRect((int) x, (int) y, (int) w, (int) h, 12, 12);
            g.setStroke(new BasicStroke(1f));
            g.setFont(UiTheme.font(13, true));
            g.setColor(state == DISABLED ? new Color(160, 174, 192) : state == ACTIVE_STATE ? ACTIVE
                    : state == WAITING ? WAIT : UiTheme.INK);
            double cy = y + h / 2 + (line2 == null ? 5 : -3);
            centred(g, line1, x + w / 2, cy);
            if (line2 != null) {
                g.setFont(UiTheme.font(12, false));
                centred(g, line2, x + w / 2, cy + 17);
            }
            if (badge != null) {
                g.setFont(UiTheme.font(10, true));
                FontMetrics m = g.getFontMetrics();
                int bw = m.stringWidth(badge) + 12;
                g.setColor(WAIT);
                g.fillRoundRect((int) (x + w - bw - 6), (int) y + 6, bw, 16, 8, 8);
                g.setColor(UiTheme.WHITE);
                g.drawString(badge, (float) (x + w - bw), (float) y + 18);
            }
        }

        private void adder(Graphics2D g, double x, double y, int state) {
            Path2D shape = new Path2D.Double();
            shape.moveTo(x, y);
            shape.lineTo(x + 40, y + 15);
            shape.lineTo(x + 40, y + 45);
            shape.lineTo(x, y + 60);
            shape.lineTo(x, y + 38);
            shape.lineTo(x + 10, y + 30);
            shape.lineTo(x, y + 22);
            shape.closePath();
            g.setColor(state == ACTIVE_STATE ? ACTIVE_FILL : state == DONE_STATE ? DONE_FILL : UiTheme.WHITE);
            g.fill(shape);
            g.setColor(colour(state));
            g.setStroke(new BasicStroke(state == ACTIVE_STATE ? 2.4f : 1.4f));
            g.draw(shape);
            g.setStroke(new BasicStroke(1f));
            g.setFont(UiTheme.font(16, true));
            g.setColor(state == ACTIVE_STATE ? ACTIVE : UiTheme.INK);
            centred(g, "+", x + 25, y + 36);
        }

        private void mux(Graphics2D g, double x, double y, int state) {
            Path2D shape = new Path2D.Double();
            shape.moveTo(x, y);
            shape.lineTo(x + 30, y + 12);
            shape.lineTo(x + 30, y + 62);
            shape.lineTo(x, y + 74);
            shape.closePath();
            g.setColor(state == ACTIVE_STATE ? ACTIVE_FILL : state == DONE_STATE ? DONE_FILL : UiTheme.WHITE);
            g.fill(shape);
            g.setColor(colour(state));
            g.setStroke(new BasicStroke(state == ACTIVE_STATE ? 2.4f : 1.4f));
            g.draw(shape);
            g.setStroke(new BasicStroke(1f));
            g.setFont(UiTheme.font(10, true));
            g.setColor(UiTheme.MUTED);
            g.drawString("0", (float) x + 4, (float) y + 24);
            g.drawString("1", (float) x + 4, (float) y + 59);
            g.setFont(UiTheme.font(10, true));
            centred(g, "MUX", x + 15, y + 88);
        }

        /** A wire through the given points, ending in an arrow. */
        private void wire(Graphics2D g, int state, double... points) {
            Path2D path = new Path2D.Double();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            g.setColor(colour(state));
            g.setStroke(state == DISABLED
                    ? new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{4, 4}, 0)
                    : new BasicStroke(state == ACTIVE_STATE ? 3f : 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(path);
            double x2 = points[points.length - 2], y2 = points[points.length - 1];
            double x1 = points[points.length - 4], y1 = points[points.length - 3];
            double angle = Math.atan2(y2 - y1, x2 - x1);
            Path2D arrow = new Path2D.Double();
            arrow.moveTo(x2, y2);
            arrow.lineTo(x2 - 8 * Math.cos(angle - 0.45), y2 - 8 * Math.sin(angle - 0.45));
            arrow.lineTo(x2 - 8 * Math.cos(angle + 0.45), y2 - 8 * Math.sin(angle + 0.45));
            arrow.closePath();
            g.setStroke(new BasicStroke(1f));
            g.fill(arrow);
        }

        private void label(Graphics2D g, String text, double cx, double baseline, int state) {
            if (text == null || text.isEmpty()) return;
            deferred.add(() -> drawLabel(g, text, cx, baseline, state));
        }

        private void drawLabel(Graphics2D g, String text, double cx, double baseline, int state) {
            g.setFont(UiTheme.mono(12).deriveFont(state == ACTIVE_STATE ? Font.BOLD : Font.PLAIN));
            FontMetrics m = g.getFontMetrics();
            int w = m.stringWidth(text) + 10;
            g.setColor(new Color(255, 255, 255, 230));
            g.fillRoundRect((int) (cx - w / 2.0), (int) baseline - m.getAscent() - 2, w, m.getHeight() + 2, 8, 8);
            g.setColor(state == ACTIVE_STATE ? ACTIVE : state == DONE_STATE ? new Color(109, 40, 217)
                    : state == WAITING ? WAIT : UiTheme.MUTED);
            centred(g, text, cx, baseline);
        }

        /** The value if the processor has produced it, otherwise the name of what will flow there. */
        private String show(Integer value, String name) {
            return value == null ? name : name + " = " + value;
        }
    }
}
