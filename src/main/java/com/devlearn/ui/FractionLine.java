package com.devlearn.ui;

import com.devlearn.model.FractionOrder;
import com.devlearn.model.StripFraction;
import com.devlearn.ui.learning.ReadingPage;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.ArrayList;

/** Aligned marker lanes keep coincident points distinguishable without relying on color. */
final class FractionLine extends JPanel {
    private final List<StripFraction> points = new ArrayList<>();
    private final JLabel order = new JLabel();
    private final int size;

    FractionLine(int size, boolean three) {
        super(new ReadingPage.Stack(6));
        this.size = size;
        setOpaque(false);
        addPoint("A", 2, 3);
        addPoint("B", 3, 5);
        if (three) addPoint("C", 1, 2);
        var diagram = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                drawLine(g, getWidth());
            }
        };
        diagram.setOpaque(false);
        diagram.setPreferredSize(new Dimension(240, (points.size() + 2) * (size + 7)));
        add(diagram);
        order.setName("math.order");
        order.setFont(order.getFont().deriveFont((float) size));
        add(order);
        updateOrder();
    }

    private void addPoint(String name, int n, int d) {
        int index = points.size();
        points.add(new StripFraction(n, d));
        var row = new JPanel(new FlowLayout(FlowLayout.LEADING, 5, 0));
        row.setOpaque(false);
        var denominator = new JSpinner(new SpinnerNumberModel(d, 1, 12, 1));
        var counts = new SpinnerNumberModel(n, 0, d, 1);
        var numerator = new JSpinner(counts);
        for (var c : new JComponent[]{new JLabel(name), numerator, new JLabel("/"), denominator}) {
            c.setFont(c.getFont().deriveFont((float) size));
            row.add(c);
        }
        add(row);
        nameSpinner(numerator, name, "numerator");
        nameSpinner(denominator, name, "denominator");
        denominator.addChangeListener(e -> {
            int parts = (int) denominator.getValue();
            if (counts.getNumber().intValue() > parts) counts.setValue(parts);
            counts.setMaximum(parts);
            points.set(index, new StripFraction(counts.getNumber().intValue(), parts));
            updateOrder();
        });
        numerator.addChangeListener(e -> {
            points.set(index, new StripFraction((int) numerator.getValue(), (int) denominator.getValue()));
            updateOrder();
        });
    }

    private void nameSpinner(JSpinner spinner, String name, String role) {
        spinner.setName("math." + name + "." + role);
        String description = "Fraction " + name + " " + role;
        spinner.getAccessibleContext().setAccessibleName(description);
        var field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
        field.getAccessibleContext().setAccessibleName(description);
        field.setColumns(2);
    }

    private void updateOrder() {
        var sorted = FractionOrder.ascending(points);
        var text = new StringBuilder(sorted.getFirst().toString());
        for (int i = 1; i < sorted.size(); i++) {
            boolean equal = FractionOrder.compare(sorted.get(i-1), sorted.get(i)) == 0;
            text.append(equal ? " = " : " < ").append(sorted.get(i));
        }
        order.setText(text.toString());
        order.getAccessibleContext().setAccessibleName("From left to right: " +
                text.toString().replace(" < ", " is less than ").replace(" = ", " equals "));
        repaint();
    }

    private void drawLine(Graphics g, int width) {
        g.setFont(order.getFont());
        g.setColor(getForeground());
        int step = size + 7, left = size, span = Math.max(0, width - 2*left);
        int axis = step * points.size() + 6;
        g.drawLine(left, axis, left+span, axis);
        for (int i = 0; i <= 2; i++) {
            int x = left + span*i/2;
            String label = i == 1 ? "1/2" : Integer.toString(i/2);
            g.drawLine(x, axis-5, x, axis+5);
            g.drawString(label, x-g.getFontMetrics().stringWidth(label)/2, axis+step);
        }
        for (int i = 0; i < points.size(); i++) {
            var p = points.get(i);
            int x = left + (int) Math.round((double) span*p.numerator()/p.denominator());
            int y = step*i + size;
            g.drawLine(x, y, x, axis);
            g.fillOval(x-4, axis-4, 9, 9);
            g.drawString(String.valueOf((char) ('A'+i)), x+3, y);
        }
    }
}
