package com.devlearn.ui;

import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Two views of the same unit interval. Changes are local to this lesson view. */
final class FractionStrip extends JPanel {
    private final JSlider parts = new JSlider(1, 12, 4);
    private final JSlider selected = new JSlider(0, 4, 2);
    private final JLabel value = new JLabel();
    private final JLabel total = new JLabel();
    private final JLabel shaded = new JLabel();

    FractionStrip(int size) {
        super(new BorderLayout(4, 4));
        setOpaque(false);
        var controls = new JPanel(new GridLayout(2, 2, 6, 4));
        controls.setOpaque(false);
        controls.add(total);
        controls.add(parts);
        controls.add(shaded);
        controls.add(selected);
        parts.setName("math.parts");
        selected.setName("math.selected");
        value.setName("math.value");
        parts.getAccessibleContext().setAccessibleName("Equal parts");
        selected.getAccessibleContext().setAccessibleName("Shaded parts");
        for (var label : new JLabel[]{total, shaded, value}) label.setFont(label.getFont().deriveFont((float) size));
        add(controls, BorderLayout.NORTH);
        var diagram = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                int width = Math.max(0, getWidth() - 32);
                int count = parts.getValue();
                int point = 16 + width * selected.getValue() / count;
                g.translate(0, size + 6);
                g.setColor(getForeground());
                g.drawString("0", 12, -2);
                g.drawString(Integer.toString(count), width + 10, -2);
                if (point > 16 + size && point < width + 16 - 2 * size)
                    g.drawString(Integer.toString(selected.getValue()), point - 4, -2);
                g.fillRect(16, 4, point - 16, 22);
                g.drawRect(16, 4, width, 22);
                g.drawLine(16, 46, width + 16, 46);
                for (int i = 0; i <= count; i++) {
                    int x = 16 + width * i / count;
                    g.setColor(i < selected.getValue() ? getBackground() : getForeground());
                    g.drawLine(x, 5, x, 25);
                    g.setColor(getForeground());
                    g.drawLine(x, 40, x, 52);
                }
                g.fillOval(point - 6, 40, 12, 12);
                g.drawString("0", 12, 56 + size);
                g.drawString("1", width + 12, 56 + size);
            }
        };
        diagram.setFont(value.getFont());
        diagram.setPreferredSize(new Dimension(240, 72 + 2 * size));
        add(diagram, BorderLayout.CENTER);
        add(value, BorderLayout.SOUTH);
        parts.addChangeListener(e -> {
            selected.setMaximum(parts.getValue());
            updateValue();
        });
        selected.addChangeListener(e -> updateValue());
        updateValue();
    }

    private void updateValue() {
        int n = selected.getValue(), d = parts.getValue();
        total.setText("Equal parts: " + d);
        shaded.setText("Shaded: " + n);
        var decimal = BigDecimal.valueOf(n).divide(BigDecimal.valueOf(d), 4, RoundingMode.HALF_UP);
        String relation = decimal.multiply(BigDecimal.valueOf(d)).compareTo(BigDecimal.valueOf(n)) == 0
                ? " = " : " ≈ ";
        value.setText(n + "/" + d + relation + decimal.stripTrailingZeros().toPlainString()
                + " = " + decimal.movePointRight(2).stripTrailingZeros().toPlainString() + "%");
        value.getAccessibleContext().setAccessibleDescription(n + " of " + d + " equal steps from zero to one");
        repaint();
    }
}
