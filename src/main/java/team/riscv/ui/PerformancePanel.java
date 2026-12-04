package team.riscv.ui;

import java.awt.*;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import javax.swing.*;
import javax.swing.plaf.basic.BasicSliderUI;
import javax.swing.plaf.basic.BasicSpinnerUI;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.performance.PerformanceEngine;
import team.riscv.performance.PerformanceEngine.RunResult;
import team.riscv.performance.PerformanceMetrics;

/** Live counters, an independent Amdahl calculator, and saved run comparisons. */
public final class PerformancePanel extends JPanel {
    private final JLabel cycles = new JLabel("0");
    private final JLabel completed = new JLabel("0");
    private final JLabel cpi = new JLabel("—");
    private final JLabel ipc = new JLabel("—");
    private final JLabel time = new JLabel("0.000 µs");
    private final JLabel runStatus = new JLabel("READY");
    private final JLabel theoretical = new JLabel();
    private final JLabel theoreticalDetail = new JLabel();
    private final JLabel measuredValue = new JLabel("—");
    private final JTextArea measuredMeaning = help("Save both runs to see the result.", 1);
    private final JTextArea comparisonNote = help("Save two completed runs to compare.", 1);
    private final AmdahlBars amdahlBars = new AmdahlBars();
    private final JLabel measured = new JLabel("Measured speedup: —");
    private final JLabel comparisonStatus = new JLabel("Save two completed runs to compare.");
    private final JSlider affected = new JSlider(0, 100, 50);
    private final JSpinner localSpeedup = new JSpinner(new SpinnerNumberModel(2.0, 1.0, 100.0, 0.5));
    private final JTextArea fractionLabel = help("", 1);
    private final JTextArea captureHint = help("Finish a program in the processor panel to enable saving.", 1);
    private final JTextArea baselineSummary = help("Baseline: not saved yet", 1);
    private final JTextArea improvedSummary = help("Improved: not saved yet", 1);
    private final JButton baselineButton = UiTheme.button("Save baseline", true);
    private final JButton improvedButton = UiTheme.button("Save improved", false);
    private final ComparisonBars bars = new ComparisonBars();
    private final double clockHz;
    private ProcessorSnapshot currentState;
    private RunResult currentRun;
    private RunResult baseline;
    private RunResult improved;

    public PerformancePanel(double clockHz) {
        new PerformanceMetrics(0, 0, clockHz); // Validate even before the first cycle.
        this.clockHz = clockHz;
        setLayout(new BorderLayout());
        setBackground(UiTheme.PAGE);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setOpaque(false);
        add(content, BorderLayout.NORTH);

        JLabel heading = UiTheme.label("Performance", 24, true, UiTheme.INK);
        content.add(heading);
        content.add(Box.createVerticalStrut(5));
        content.add(ResponsiveLayout.text(String.format(Locale.ROOT,
                "Current run  |  %.1f MHz assumed clock", clockHz / 1e6),
                12, false, UiTheme.MUTED));
        content.add(help("These measurements update when you Step or Run a program in the processor panel.", 1));
        content.add(Box.createVerticalStrut(10));
        JPanel stats = new JPanel(ResponsiveLayout.grid(165, 3, 8));
        stats.setOpaque(false);
        stats.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        addStat(stats, "Cycles", cycles);
        addStat(stats, "Completed instructions", completed);
        addStat(stats, "CPI", cpi);
        addStat(stats, "IPC", ipc);
        addStat(stats, "Simulated execution time", time);
        addStat(stats, "Status", runStatus);
        content.add(stats);
        content.add(help("CPI = cycles per instruction. IPC = instructions per cycle. Time is simulated execution time.", 2));
        content.add(Box.createVerticalStrut(10));

        JPanel amdahlCard = UiTheme.card();
        amdahlCard.setLayout(new BoxLayout(amdahlCard, BoxLayout.Y_AXIS));
        amdahlCard.add(UiTheme.label("Amdahl’s Law · prediction", 17, true, UiTheme.INK));
        amdahlCard.add(Box.createVerticalStrut(5));
        amdahlCard.add(help("Theoretical estimate · independent of the current run.", 2));
        amdahlCard.add(Box.createVerticalStrut(8));
        styleInputLabel(fractionLabel);
        amdahlCard.add(fractionLabel);
        amdahlCard.add(Box.createVerticalStrut(8));
        affected.setOpaque(true);
        affected.setBackground(UiTheme.WHITE);
        affected.setForeground(UiTheme.BLUE);
        affected.setFont(UiTheme.font(11, false));
        affected.setPaintTicks(false);
        affected.setPaintLabels(false);
        affected.setUI(new SmoothSliderUI(affected));
        affected.setToolTipText("Percentage of original execution time spent in the portion you want to improve.");
        affected.addChangeListener(e -> affected.repaint());
        affected.setPreferredSize(new Dimension(420, 34));
        affected.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        amdahlCard.add(affected);
        // Equal-width columns keep the midpoint label centered under the thumb.
        JPanel scale = new JPanel(new GridLayout(1, 3));
        scale.setOpaque(false);
        scale.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        JLabel zeroLabel = UiTheme.label("0%", 11, false, UiTheme.MUTED);
        JLabel halfLabel = UiTheme.label("50%", 11, false, UiTheme.MUTED);
        JLabel fullLabel = UiTheme.label("100%", 11, false, UiTheme.MUTED);
        zeroLabel.setHorizontalAlignment(SwingConstants.LEFT);
        halfLabel.setHorizontalAlignment(SwingConstants.CENTER);
        fullLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        scale.add(zeroLabel);
        scale.add(halfLabel);
        scale.add(fullLabel);
        amdahlCard.add(scale);
        amdahlCard.add(Box.createVerticalStrut(12));
        JPanel factor = new JPanel(ResponsiveLayout.flow(FlowLayout.LEFT, 10));
        factor.setOpaque(false);
        JTextArea speedupLabel = help("2. Speedup of that portion", 1);
        styleInputLabel(speedupLabel);
        amdahlCard.add(speedupLabel);
        localSpeedup.setFont(UiTheme.font(13, true));
        localSpeedup.setPreferredSize(new Dimension(82, 34));
        localSpeedup.setUI(new CleanSpinnerUI());
        localSpeedup.setBorder(BorderFactory.createLineBorder(UiTheme.LINE));
        JFormattedTextField speedupField = ((JSpinner.DefaultEditor) localSpeedup.getEditor()).getTextField();
        speedupField.setFont(UiTheme.font(13, true));
        speedupField.setForeground(UiTheme.INK);
        speedupField.setBackground(UiTheme.WHITE);
        speedupField.setHorizontalAlignment(JTextField.CENTER);
        speedupField.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 2));
        localSpeedup.setToolTipText("2× means the selected portion takes half as long; the rest stays unchanged.");
        speedupField.setToolTipText(localSpeedup.getToolTipText());
        factor.add(localSpeedup);
        factor.add(UiTheme.label("× faster", 12, false, UiTheme.MUTED));
        amdahlCard.add(factor);
        amdahlCard.add(Box.createVerticalStrut(16));
        JPanel resultCard = new JPanel(new BorderLayout(0, 6));
        resultCard.setBackground(UiTheme.TINT);
        resultCard.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        resultCard.add(UiTheme.label("THEORETICAL OVERALL SPEEDUP", 11, true, UiTheme.MUTED), BorderLayout.NORTH);
        theoretical.setFont(UiTheme.font(30, true));
        theoretical.setForeground(UiTheme.BLUE);
        JPanel resultCenter = new JPanel(new BorderLayout(0, 3));
        resultCenter.setOpaque(false);
        resultCenter.add(theoretical, BorderLayout.NORTH);
        theoreticalDetail.setFont(UiTheme.font(11, false));
        theoreticalDetail.setForeground(UiTheme.MUTED);
        // Keep the exact descriptive text for accessible output and existing UI tests.
        theoreticalDetail.setVisible(false);
        resultCenter.add(theoreticalDetail, BorderLayout.SOUTH);
        resultCard.add(resultCenter, BorderLayout.CENTER);

        amdahlCard.add(resultCard);
        amdahlCard.add(Box.createVerticalStrut(8));
        amdahlCard.add(help("Illustration · starting time: 100 seconds", 1));
        amdahlCard.add(amdahlBars);
        JTextArea formula = help("S = 1 / ((1 − f) + f / s)", 1);
        formula.setToolTipText("f = fraction of original execution time affected; s = speedup of that portion.");
        amdahlCard.add(formula);

        JPanel compareCard = UiTheme.card();
        compareCard.setLayout(new BoxLayout(compareCard, BoxLayout.Y_AXIS));
        compareCard.add(UiTheme.label("Compare completed runs", 17, true, UiTheme.INK));
        compareCard.add(Box.createVerticalStrut(6));
        compareCard.add(help("Use two versions of the same task with the same inputs.", 1));
        compareCard.add(Box.createVerticalStrut(8));
        compareCard.add(help("1. Run the baseline until FINISHED → Save baseline.\n2. Run the second version until FINISHED → Save improved.\n3. Read the speedup below: above 1× means faster.", 3));
        compareCard.add(help("Example pairs: x1 + 3*x2 with ADD / XWSUM, or dot product with ADD loops / MAC.", 1));
        compareCard.add(Box.createVerticalStrut(4));
        JPanel buttons = new JPanel(ResponsiveLayout.flow(FlowLayout.LEFT, 8));
        buttons.setOpaque(false);
        JButton clear = UiTheme.button("Clear comparison", false);
        buttons.add(baselineButton);
        buttons.add(improvedButton);
        buttons.add(clear);
        compareCard.add(buttons);
        captureHint.setFont(UiTheme.font(12, false));
        captureHint.setForeground(UiTheme.MUTED);
        compareCard.add(Box.createVerticalStrut(6));
        compareCard.add(captureHint);
        baselineSummary.setFont(UiTheme.font(12, true));
        improvedSummary.setFont(UiTheme.font(12, true));
        baselineSummary.setName("saved-baseline");
        improvedSummary.setName("saved-improved");
        baselineSummary.setForeground(UiTheme.INK);
        improvedSummary.setForeground(UiTheme.INK);
        compareCard.add(Box.createVerticalStrut(10));
        compareCard.add(baselineSummary);
        compareCard.add(improvedSummary);
        compareCard.add(Box.createVerticalStrut(12));
        JPanel measuredCard = new JPanel(new BorderLayout(0, 6));
        measuredCard.setBackground(UiTheme.TINT);
        measuredCard.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        measuredCard.add(UiTheme.label("MEASURED SPEEDUP", 11, true, UiTheme.MUTED), BorderLayout.NORTH);
        measuredValue.setFont(UiTheme.font(30, true));
        measuredValue.setForeground(UiTheme.BLUE);
        measuredCard.add(measuredValue, BorderLayout.CENTER);
        measuredCard.add(measuredMeaning, BorderLayout.SOUTH);
        compareCard.add(measuredCard);
        // Keep these descriptions available to the existing integration checks.
        measured.setVisible(false);
        comparisonStatus.setVisible(false);
        compareCard.add(measured);
        compareCard.add(comparisonStatus);
        compareCard.add(Box.createVerticalStrut(6));
        compareCard.add(comparisonNote);
        compareCard.add(Box.createVerticalStrut(6));
        compareCard.add(bars);
        measured.setToolTipText("Baseline time divided by improved time. Above 1 means faster; below 1 means slower.");
        baselineButton.setToolTipText("Remember this completed run in the app as the original version.");
        improvedButton.setToolTipText("Remember this completed run in the app as the improved version.");
        JTabbedPane tools = new JTabbedPane() {
            @Override public Dimension getPreferredSize() {
                Dimension size = super.getPreferredSize();
                // Use the active page height; the workspace supplies the only scrollbar.
                Component selected = getSelectedComponent();
                if (selected != null) size.height = selected.getPreferredSize().height + 36;
                return size;
            }
        };
        tools.setFont(UiTheme.font(12, true));
        tools.setForeground(UiTheme.INK);
        tools.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tools.setBackground(UiTheme.PAGE);
        tools.addTab("Run comparison", toolPage(compareCard));
        tools.addTab("Amdahl’s Law", toolPage(amdahlCard));
        tools.addChangeListener(e -> { tools.revalidate(); revalidate(); repaint(); });
        content.add(tools);
        for (Component component : content.getComponents()) {
            if (component instanceof JComponent item) item.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        for (JPanel card : new JPanel[] {amdahlCard, compareCard}) {
            for (Component component : card.getComponents()) {
                if (component instanceof JComponent item) item.setAlignmentX(Component.LEFT_ALIGNMENT);
            }
        }
        baselineButton.setEnabled(false);
        improvedButton.setEnabled(false);
        baselineButton.addActionListener(e -> { baseline = currentRun; updateComparison(); });
        improvedButton.addActionListener(e -> { improved = currentRun; updateComparison(); });
        clear.addActionListener(e -> { baseline = null; improved = null; updateComparison(); });
        affected.addChangeListener(e -> updateAmdahl());
        localSpeedup.addChangeListener(e -> updateAmdahl());
        updateAmdahl();
    }

    private static void addStat(JPanel panel, String name, JLabel value) {
        JPanel card = UiTheme.card();
        card.setLayout(new BorderLayout(0, 4));
        card.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        JTextArea title = help(name.toUpperCase(Locale.ROOT), 1);
        title.setFont(UiTheme.font(11, true));
        card.add(title, BorderLayout.NORTH);
        value.setFont(UiTheme.font(19, true));
        value.setForeground(UiTheme.INK);
        card.add(value, BorderLayout.CENTER);
        panel.add(card);
    }

    // Input labels share one style; supporting text uses the smaller regular font.
    private static void styleInputLabel(JTextArea label) {
        label.setFont(UiTheme.font(13, true));
        label.setForeground(UiTheme.INK);
    }

    private static JTextArea help(String text, int rows) {
        JTextArea note = new WrappingNote(text);
        note.setEditable(false);
        note.setFocusable(false);
        note.setLineWrap(true);
        note.setWrapStyleWord(true);
        note.setOpaque(false);
        note.setFont(UiTheme.font(12, false));
        note.setForeground(UiTheme.MUTED);
        note.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
        return note;
    }

    // Keep long instructions readable when the workspace detail pane is narrow.
    private static final class WrappingNote extends JTextArea {
        WrappingNote(String text) {
            super(text);
            addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override public void componentResized(java.awt.event.ComponentEvent event) {
                    revalidate();
                    if (getParent() != null) getParent().revalidate();
                }
            });
        }
        @Override public Dimension getPreferredSize() {
            Insets insets = getInsets();
            int width = getWidth() > 0 ? getWidth() : 360;
            javax.swing.text.View view = getUI().getRootView(this);
            view.setSize(Math.max(20, width - insets.left - insets.right), Integer.MAX_VALUE);
            return new Dimension(260, (int) Math.ceil(view.getPreferredSpan(javax.swing.text.View.Y_AXIS))
                    + insets.top + insets.bottom);
        }
        @Override public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    private static JPanel toolPage(JPanel card) {
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        holder.add(card, BorderLayout.NORTH);
        return holder;
    }

    private static String savedSummary(String label, RunResult run) {
        if (run == null) return label + ": not saved yet";
        String workload = run.workloadId().equals(AssemblyEditorPanel.EDITOR_WORKLOAD)
                ? "general program" : run.workloadId();
        long instructions = run.metrics().completedInstructions();
        return String.format(Locale.ROOT, "%s saved: %d cycles, %d %s (%s) · %.3f µs",
                label, run.metrics().cycles(), instructions, instructions == 1 ? "instruction" : "instructions",
                workload, run.metrics().seconds() * 1e6);
    }

    private static JSeparator sectionDivider() {
        JSeparator divider = new JSeparator();
        divider.setForeground(UiTheme.LINE);
        return divider;
    }

    public void acceptSnapshot(ProcessorSnapshot state) {
        currentState = state;
        currentRun = null; // A new cycle invalidates any unsaved result/context.
        baselineButton.setEnabled(false);
        improvedButton.setEnabled(false);
        captureHint.setText(state.status() == ProcessorSnapshot.Status.FINISHED
                ? "Run finished. Waiting for comparison details."
                : "Finish a program in the processor panel to enable saving.");
        PerformanceMetrics metrics = PerformanceMetrics.from(state, clockHz);
        cycles.setText(Long.toString(metrics.cycles()));
        completed.setText(Long.toString(metrics.completedInstructions()));
        cpi.setText(format(metrics.cpi()));
        ipc.setText(format(metrics.ipc()));
        time.setText(String.format(Locale.ROOT, "%.3f µs", metrics.seconds() * 1e6));
        runStatus.setText(state.status().name());
        runStatus.setToolTipText(state.message().isBlank() ? null : state.message());
    }

    /** Call after a real run finishes; inputId must describe all relevant initial inputs. */
    public void setCompletedRun(String workloadId, String inputId, Map<String, Integer> outputs) {
        if (currentState == null) throw new IllegalStateException("Supply the final snapshot first.");
        currentRun = null;
        baselineButton.setEnabled(false);
        improvedButton.setEnabled(false);
        currentRun = RunResult.from(workloadId, inputId, currentState, clockHz, outputs);
        baselineButton.setEnabled(true);
        improvedButton.setEnabled(true);
        captureHint.setText("Run finished. Save this result as baseline or improved.");
    }

    private static String format(OptionalDouble number) {
        return number.isPresent() ? String.format(Locale.ROOT, "%.3f", number.getAsDouble()) : "—";
    }

    private void updateAmdahl() {
        fractionLabel.setText("1. Original execution time affected: " + affected.getValue() + "%");
        double prediction = PerformanceEngine.amdahl(affected.getValue() / 100.0,
                ((Number) localSpeedup.getValue()).doubleValue());
        theoretical.setText(String.format(Locale.ROOT, "%.3f×", prediction));
        theoreticalDetail.setText(String.format(Locale.ROOT, "Theoretical overall speedup: %.3f×", prediction));
        theoretical.setToolTipText(theoreticalDetail.getText());
        double factor = ((Number) localSpeedup.getValue()).doubleValue();
        double originalPart = affected.getValue();
        amdahlBars.setValues(originalPart, factor);
        revalidate();

    }

    private void updateComparison() {
        baselineSummary.setText(savedSummary("Baseline", baseline));
        improvedSummary.setText(savedSummary("Improved", improved));
        measured.setText("Measured speedup: —");
        measuredValue.setText("—");
        measuredMeaning.setText("Save both runs to see the result.");
        measuredMeaning.setVisible(true);
        comparisonStatus.setToolTipText(null);
        bars.setRuns(null, null);
        if (baseline == null || improved == null) {
            setComparisonStatus(baseline != null ? "Baseline saved. Finish and save the improved run."
                    : improved != null ? "Improved run saved. Finish and save the baseline."
                    : "Save two completed runs to compare.");
            return;
        }
        try {
            double speedup = PerformanceEngine.measuredSpeedup(baseline, improved);
            measured.setText(String.format(Locale.ROOT, "Measured speedup: %.3f×", speedup));
            measuredValue.setText(String.format(Locale.ROOT, "%.3f×", speedup));
            measuredMeaning.setText("");
            measuredMeaning.setVisible(false);
            setComparisonStatus("Selected outputs match · " + baseline.workloadId());
            String verification = "Inputs: " + baseline.inputId()
                    + "; verified output values: " + baseline.outputs().size()
                    + (baseline.outputs().containsKey("memory[0]") ? " (registers and all 4096 data-memory bytes)." : ".");
            comparisonStatus.setToolTipText(verification);
            comparisonNote.setToolTipText(verification);
            bars.setRuns(baseline, improved);
        } catch (IllegalArgumentException ex) {
            measuredMeaning.setText("These runs cannot be compared.");
            setComparisonStatus(ex.getMessage());
            comparisonStatus.setToolTipText(ex.getMessage());
        }
    }

    private void setComparisonStatus(String text) {
        comparisonStatus.setText(text);
        comparisonNote.setText(text);
        comparisonNote.setToolTipText(null);
        revalidate();
    }

    // Both bars use the same 100-second scale. Only the blue portion gets shorter.
    private static final class AmdahlBars extends JPanel {
        private double fraction = 50;
        private double speedup = 2;
        AmdahlBars() {
            setName("amdahl-before-after");
            setOpaque(false);
            setPreferredSize(new Dimension(280, 148));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 148));
        }
        void setValues(double fraction, double speedup) {
            this.fraction = fraction;
            this.speedup = speedup;
            String description = String.format(Locale.ROOT,
                    "Illustrative timeline: before 100 seconds, after %.2f seconds. "
                    + "Unchanged %.2f seconds; improved portion %.2f seconds.",
                    100 - fraction + fraction / speedup, 100 - fraction, fraction / speedup);
            setToolTipText(description);
            getAccessibleContext().setAccessibleDescription(description);
            repaint();
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int width = Math.max(1, getWidth() - 12);
                drawTimeline(g, "Before", 100, fraction, 5, width);
                drawTimeline(g, "After", 100 - fraction + fraction / speedup, fraction / speedup, 59, width);
                g.setFont(UiTheme.font(11, false));
                g.setColor(new Color(128, 153, 190));
                g.fillRoundRect(6, 124, 10, 10, 3, 3);
                g.setColor(UiTheme.MUTED);
                g.drawString("Unchanged", 22, 134);
                g.setColor(UiTheme.BLUE);
                g.fillRoundRect(126, 124, 10, 10, 3, 3);
                g.setColor(UiTheme.MUTED);
                g.drawString("Improved part", 142, 134);
            } finally { g.dispose(); }
        }
        private void drawTimeline(Graphics2D g, String label, double total, double blue, int y, int width) {
            g.setFont(UiTheme.font(12, true));
            g.setColor(UiTheme.INK);
            g.drawString(label, 6, y + 14);
            g.setFont(UiTheme.font(12, false));
            String value = String.format(Locale.ROOT, "%.2f s", total);
            g.setColor(UiTheme.MUTED);
            g.drawString(value, 6 + width - g.getFontMetrics().stringWidth(value), y + 14);
            int top = y + 24;
            g.setColor(UiTheme.TINT);
            g.fillRoundRect(6, top, width, 16, 8, 8);
            Shape oldClip = g.getClip();
            g.clip(new java.awt.geom.RoundRectangle2D.Double(6, top, width, 16, 8, 8));
            double unchanged = width * (100 - fraction) / 100.0;
            g.setColor(new Color(128, 153, 190));
            g.fill(new java.awt.geom.Rectangle2D.Double(6, top, unchanged, 16));
            g.setColor(UiTheme.BLUE);
            g.fill(new java.awt.geom.Rectangle2D.Double(6 + unchanged, top, width * blue / 100.0, 16));
            g.setClip(oldClip);
        }
    }

    /** Repaint the entire slider on every movement to prevent stale thumb trails. */
    private static final class SmoothSliderUI extends BasicSliderUI {
        SmoothSliderUI(JSlider slider) { super(slider); }

        @Override protected Dimension getThumbSize() { return new Dimension(20, 20); }

        @Override public void paint(Graphics graphics, JComponent component) {
            calculateGeometry();
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setColor(UiTheme.WHITE);
                g.fillRect(0, 0, component.getWidth(), component.getHeight());
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int left = trackRect.x;
                int right = trackRect.x + trackRect.width;
                int y = trackRect.y + trackRect.height / 2;
                int selected = xPositionForValue(slider.getValue());
                g.setColor(UiTheme.LINE);
                g.fillRoundRect(left, y - 4, right - left, 8, 8, 8);
                g.setColor(UiTheme.BLUE);
                g.fillRoundRect(left, y - 4, Math.max(0, selected - left), 8, 8, 8);
                int cx = selected;
                g.setColor(UiTheme.WHITE);
                g.fillOval(cx - 10, y - 10, 20, 20);
                g.setColor(UiTheme.BLUE);
                g.setStroke(new BasicStroke(2.5f));
                g.drawOval(cx - 9, y - 9, 18, 18);
            } finally {
                g.dispose();
            }
        }

        @Override public void setThumbLocation(int x, int y) {
            super.setThumbLocation(x, y);
            slider.repaint();
        }
    }

    /** Small themed spinner arrows without the platform's default beveled buttons. */
    private static final class CleanSpinnerUI extends BasicSpinnerUI {
        @Override protected Component createNextButton() { return arrowButton(true); }
        @Override protected Component createPreviousButton() { return arrowButton(false); }

        private JButton arrowButton(boolean up) {
            JButton button = new JButton(up ? "▴" : "▾");
            button.setFont(UiTheme.font(11, true));
            button.setForeground(UiTheme.BLUE);
            button.setBackground(UiTheme.TINT);
            button.setFocusPainted(false);
            button.setBorder(BorderFactory.createEmptyBorder(0, 5, 0, 5));
            button.setPreferredSize(new Dimension(24, 17));
            if (up) installNextButtonListeners(button);
            else installPreviousButtonListeners(button);
            return button;
        }
    }

    private static final class ComparisonBars extends JPanel {
        private RunResult baseline;
        private RunResult improved;

        ComparisonBars() {
            setOpaque(false);
            setPreferredSize(new Dimension(450, 48));
            setMinimumSize(new Dimension(250, 48));
        }

        void setRuns(RunResult before, RunResult after) {
            baseline = before;
            improved = after;
            int height = before == null || after == null ? 48 : 150;
            setPreferredSize(new Dimension(450, height));
            setMinimumSize(new Dimension(250, height));
            revalidate();
            repaint();
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(UiTheme.font(12, false));
                if (baseline == null || improved == null) {
                    g.setColor(UiTheme.MUTED);
                    g.drawString("Execution-time comparison appears after two valid runs.", 4, 26);
                    return;
                }
                double maximum = Math.max(baseline.metrics().seconds(), improved.metrics().seconds());
                drawBar(g, baseline, "Baseline", new Color(128, 153, 190), 8, maximum);
                drawBar(g, improved, "Improved", UiTheme.BLUE, 82, maximum);
            } finally { g.dispose(); }
        }

        private void drawBar(Graphics2D g, RunResult run, String name, Color color, int y, double maximum) {
            int left = 5;
            int width = Math.max(20, getWidth() - 12);
            String value = String.format(Locale.ROOT, "%d cycles  ·  %.3f µs",
                    run.metrics().cycles(), run.metrics().seconds() * 1e6);
            g.setFont(UiTheme.font(12, true));
            g.setColor(UiTheme.INK);
            g.drawString(name, left, y + 15);
            g.setFont(UiTheme.font(12, false));
            g.setColor(UiTheme.MUTED);
            g.drawString(value, Math.max(left, left + width - g.getFontMetrics().stringWidth(value)), y + 15);
            int barY = y + 26;
            g.setColor(UiTheme.TINT);
            g.fillRoundRect(left, barY, width, 13, 13, 13);
            double ratio = maximum > 0 ? run.metrics().seconds() / maximum : 0;
            int filled = (int) Math.round(width * ratio);
            if (filled > 0) {
                g.setColor(color);
                g.fillRoundRect(left, barY, Math.max(8, filled), 13, 13, 13);
            }
        }
    }
}
