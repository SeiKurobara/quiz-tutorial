package com.devlearn.ui.components;

import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import java.awt.*;

/** Decorative terminal drawn on a 300 × 166 canvas. */
public final class TerminalIllustration extends JComponent {
    @Override
    public Dimension getPreferredSize() {
        return new Dimension(140, 144);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double scale = Math.min(getWidth() / 300.0, getHeight() / 166.0);
        g.translate((getWidth() - 300 * scale) / 2, (getHeight() - 166 * scale) / 2);
        g.scale(scale, scale);

        boolean dark = FlatLaf.isLafDark();
        g.setColor(new Color(dark ? 0x385680 : 0xBFDBFE));
        for (int x = 8; x < 300; x += 12) {
            for (int y = 11; y < 166; y += 12) {
                if ((x < 90 && y > 70) || (x > 212 && y < 95)) g.fillOval(x, y, 3, 3);
            }
        }

        g.rotate(Math.toRadians(6), 156, 83);
        g.setPaint(new GradientPaint(60, 18, new Color(0x60A5FA), 256, 140, new Color(0x2563EB)));
        g.fillRoundRect(57, 19, 207, 126, 22, 22);
        g.rotate(Math.toRadians(-6), 156, 83);

        g.setColor(new Color(0x111827));
        g.fillRoundRect(38, 17, 207, 128, 22, 22);
        g.setColor(new Color(0x475569));
        g.drawRoundRect(38, 17, 207, 128, 22, 22);
        g.drawLine(39, 45, 244, 45);
        g.setColor(new Color(0xFB7185));
        g.fillOval(52, 28, 7, 7);
        g.setColor(new Color(0xFBBF24));
        g.fillOval(65, 28, 7, 7);
        g.setColor(new Color(0x34D399));
        g.fillOval(78, 28, 7, 7);

        g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x60A5FA));
        g.drawPolyline(new int[]{58, 67, 58}, new int[]{63, 71, 79}, 3);
        g.setColor(new Color(0xE0F2FE));
        g.drawLine(79, 71, 109, 71);
        g.setColor(new Color(0x34D399));
        g.drawLine(121, 71, 177, 71);
        g.setColor(new Color(0x64748B));
        g.drawLine(58, 94, 137, 94);
        g.drawLine(149, 94, 195, 94);
        g.setColor(new Color(0x60A5FA));
        g.drawPolyline(new int[]{58, 67, 58}, new int[]{110, 118, 126}, 3);
        g.setColor(Color.WHITE);
        g.fillRoundRect(77, 110, 9, 17, 2, 2);
        g.dispose();
    }
}
