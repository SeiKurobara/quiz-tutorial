package com.devlearn.ui;

import com.devlearn.ui.learning.ReadingPage;
import com.devlearn.visual.TraceScenario;
import com.devlearn.visual.TraceScenario.*;
import javax.swing.*;
import java.awt.*;

/** Reusable offline trace with reversible steps and ungraded predictions. */
final class TraceLab extends JScrollPane {
    private final TraceScenario scenario;
    private final ReadingPage page = new ReadingPage();
    private final JSlider input, step;
    private final JTextArea description = text(), feedback = text(), calculation = text();
    private final JTextField answer = new JTextField(6);
    private final JLabel question = new JLabel();
    private final JButton back = new JButton("Back"), next = new JButton("Step"), play = new JButton("Play");
    private final Timer clock = new Timer(1800, e -> advance());
    private final Chart chart = new Chart();
    private final boolean reduced;
    private TraceScenario.Frame current;

    TraceLab(TraceScenario scenario, boolean reduced) {
        this.scenario = scenario;
        this.reduced = reduced;
        setViewportView(page);
        page.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        var title = new JLabel(scenario.title() + "   /   Interactive example");
        title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 3));
        page.add(title);
        input = slider(scenario.input(), "trace.input");
        step = slider(scenario.step(), "trace.position");
        page.add(chart);
        page.add(description);
        var controls = new JPanel(new GridLayout(1, 5, 6, 0));
        var reset = new JButton("Reset");
        var math = new JCheckBox("Math");
        for (var control : new AbstractButton[]{back, play, next, reset, math}) {
            control.setName("trace." + control.getText().toLowerCase(java.util.Locale.ROOT));
            controls.add(control);
        }
        page.add(controls);
        calculation.setVisible(false);
        page.add(calculation);
        var row = new JPanel(new BorderLayout(8, 0));
        question.setLabelFor(answer);
        answer.setName("trace.answer");
        var check = new JButton("Check");
        row.add(question, BorderLayout.WEST);
        row.add(answer);
        row.add(check, BorderLayout.EAST);
        page.add(row);
        feedback.setName("trace.feedback");
        page.add(feedback);
        math.addActionListener(e -> {
            calculation.setVisible(math.isSelected());
            page.revalidate();
            page.repaint();
        });
        reset.addActionListener(e -> {
            pause();
            input.setValue(scenario.input().initial());
            step.setValue(scenario.step().initial());
            refresh();
        });
        back.addActionListener(e -> { pause(); step.setValue(step.getValue()-1); });
        next.addActionListener(e -> { pause(); advance(); });
        play.addActionListener(e -> {
            if (clock.isRunning()) pause();
            else { play.setText("Pause"); clock.start(); }
        });
        addHierarchyListener(e -> { if (!isShowing()) pause(); });
        answer.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusGained(java.awt.event.FocusEvent e) { pause(); }
        });
        check.addActionListener(e -> feedback.setText(answer.getText().strip().equals(String.valueOf(current.answer()))
                ? "✓ Correct. Change a slider to try another prediction." : "Try again. " + current.hint()));
        answer.addActionListener(e -> check.doClick(0));
        input.addChangeListener(e -> refresh());
        step.addChangeListener(e -> refresh());
        refresh();
    }

    private void advance() { step.setValue(step.getValue()+1); }
    private void pause() { clock.stop(); play.setText("Play"); }

    private void refresh() {
        current = scenario.frame(input.getValue(), step.getValue());
        description.setText(current.explanation());
        calculation.setText(current.math());
        question.setText(current.question());
        answer.setText("");
        feedback.setText("Enter a whole number. This practice does not affect your score.");
        boolean more = step.getValue() < step.getMaximum();
        if (!more) pause();
        Availability.set(back, step.getValue() > step.getMinimum(), "At the first step. Move forward to try another value.");
        Availability.set(next, more, "At the last step. Go back or reset.");
        Availability.set(play, more && !reduced, reduced ? "Reduce motion is on. Use Step or Back." : "At the last step. Go back or reset.");
        chart.getAccessibleContext().setAccessibleName(label(current.left()) + ", " + label(current.right()));
        chart.repaint();
        page.revalidate();
    }

    private static JTextArea text() {
        var area = new JTextArea();
        area.setEditable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private JSlider slider(Control c, String id) {
        var slider = new JSlider(c.min(), c.max(), c.initial());
        slider.setName(id);
        var label = new JLabel(c.label() + ": " + c.initial());
        label.setLabelFor(slider);
        slider.addChangeListener(e -> label.setText(c.label() + ": " + slider.getValue()));
        var row = new JPanel(new GridLayout(1, 2, 8, 0));
        row.add(label);
        row.add(slider);
        page.add(row);
        return slider;
    }

    private static String label(Metric metric) { return metric.name() + ": " + metric.value(); }

    private final class Chart extends JPanel {
        @Override public Dimension getPreferredSize() { return new Dimension(100, getFontMetrics(getFont()).getHeight()*4); }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            var g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int a = current.left().value(), b = current.right().value();
                int low = Math.min(0, Math.min(a,b)), high = Math.max(0, Math.max(a,b));
                var fm = g.getFontMetrics();
                int start = Math.max(fm.stringWidth(label(current.left())),fm.stringWidth(label(current.right()))) + 20;
                double unit = Math.max(1, getWidth()-start-6) / (double)Math.max(1, high-low);
                int zero = start + (int)Math.round(-low*unit);
                int y = getHeight()/4;
                for (var value : new Metric[]{current.left(), current.right()}) {
                    g.setColor(UIManager.getColor("Label.foreground"));
                    g.drawString(label(value), 4, y + (fm.getAscent()-fm.getDescent())/2);
                    g.drawLine(zero, y-13, zero, y+13);
                    int end = zero + (int)Math.round(value.value()*unit);
                    g.setColor(UIManager.getBoolean("DevLearn.contrast") ? UIManager.getColor("Label.foreground")
                            : UIManager.getColor("Component.focusColor"));
                    g.fillRoundRect(Math.min(zero,end),y-8,Math.abs(end-zero),16,8,8);
                    y += getHeight()/2;
                }
            } finally { g.dispose(); }
        }
    }
}
