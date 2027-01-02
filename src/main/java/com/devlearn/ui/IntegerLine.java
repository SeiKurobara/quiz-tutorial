package com.devlearn.ui;

import com.devlearn.model.IntegerMove;
import com.devlearn.model.IntegerPoint;
import com.devlearn.ui.learning.ReadingPage;

import javax.swing.*;
import java.awt.*;

/** Lesson-local controls; the text gives the same information as the markers. */
final class IntegerLine extends JPanel {
    private final JSlider start = new JSlider(-6, 6, -3);
    private final JSlider change = new JSlider(-6, 6, 5);
    private final JTextArea summary = new JTextArea();
    private final boolean addition;

    IntegerLine(int size, boolean addition) {
        super(new ReadingPage.Stack(5));
        this.addition = addition;
        setOpaque(false);
        setFont(UIManager.getFont("Label.font").deriveFont((float) size));
        control(start, addition ? "Start" : "Position", "math.start");
        if (addition) control(change, "Change", "math.change");
        var line = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                draw(g, getWidth());
            }
        };
        line.setOpaque(false);
        line.setPreferredSize(new Dimension(240, 4*size+10));
        add(line);
        summary.setName("math.signed");
        summary.setEditable(false);
        summary.setOpaque(false);
        summary.setFont(getFont());
        summary.setForeground(UIManager.getColor("Label.foreground"));
        summary.setLineWrap(true);
        summary.setWrapStyleWord(true);
        summary.getAccessibleContext().setAccessibleName("Number line result");
        add(summary);
        refresh();
    }

    private void control(JSlider slider, String name, String id) {
        slider.setOpaque(false);
        slider.setName(id);
        slider.getAccessibleContext().setAccessibleName(name);
        var label = new JLabel();
        label.setLabelFor(slider);
        label.setFont(getFont());
        label.setText(name + ": " + slider.getValue());
        slider.addChangeListener(e -> {
            label.setText(name + ": " + slider.getValue());
            refresh();
        });
        add(label);
        add(slider);
    }

    private void refresh() {
        int x = start.getValue();
        if (addition) {
            var move = new IntegerMove(x, change.getValue());
            String direction = move.change() < 0 ? "left" : "right";
            String travel = move.steps() == 0 ? "Stay in place." :
                    "Move " + move.steps() + (move.steps() == 1 ? " step " : " steps ") + direction + ".";
            summary.setText(travel + " " + x + " + (" + move.change() + ") = " + move.end().value());
        } else {
            var point = new IntegerPoint(x);
            summary.setText("Opposite: " + point.opposite().value() + ". Distance from zero: " + point.magnitude() + ".");
        }
        summary.setCaretPosition(0);
        revalidate();
        repaint();
    }

    private void draw(Graphics g, int width) {
        g.setColor(summary.getForeground());
        g.setFont(getFont());
        int size = getFont().getSize(), axis = 2*size, limit = addition ? 12 : 6;
        int middle = width/2, step = Math.max(1, (middle-2*size)/limit);
        int first = start.getValue();
        int last = addition ? new IntegerMove(first, change.getValue()).end().value()
                            : new IntegerPoint(first).opposite().value();
        g.drawLine(middle-limit*step, axis, middle+limit*step, axis);
        for (int i = -limit; i <= limit; i++) {
            int pixel = middle + i*step;
            g.drawLine(pixel, axis-4, pixel, axis+4);
            if (i == 0 || i == last || i == first) {
                String text = String.valueOf(i);
                int row = i == last ? size : i == first ? axis+size+5 : axis+2*size+8;
                g.drawString(text, pixel-g.getFontMetrics().stringWidth(text)/2, row);
            }
        }
        int a = middle+first*step, b = middle+last*step;
        g.drawOval(a-5, axis-5, 10, 10);
        g.fillOval(b-3, axis-3, 7, 7);
        if (addition && a != b) {
            int y = axis-7, tail = b-Integer.signum(b-a)*Math.min(step, 6);
            g.drawLine(a, y, b, y);
            g.drawLine(tail, y-3, b, y);
            g.drawLine(tail, y+3, b, y);
        }
    }
}
