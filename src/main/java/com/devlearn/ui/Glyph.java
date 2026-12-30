package com.devlearn.ui;

import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import java.awt.*;

/** Resolution-independent line icons on a 24-unit grid. */
record Glyph(String name, int size) implements Icon {
    @Override public int getIconWidth() { return size; }
    @Override public int getIconHeight() { return size; }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.translate(x, y);
        g.scale(size / 24.0, size / 24.0);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(component.getForeground());
        if (component instanceof JLabel) {
            g.setColor(new Color(FlatLaf.isLafDark() ? 0x60A5FA : 0x2563EB));
        }
        switch (name) {
            case "ROADMAP" -> {
                g.drawPolyline(new int[]{5, 12, 12, 18}, new int[]{12, 12, 5, 5}, 4);
                g.drawPolyline(new int[]{12, 12, 18}, new int[]{12, 19, 19}, 3);
                g.fillOval(2, 9, 6, 6);
                g.fillOval(16, 2, 6, 6);
                g.fillOval(16, 16, 6, 6);
            }
            case "REFERENCE" -> {
                g.drawOval(3, 3, 13, 13);
                g.drawLine(14, 14, 21, 21);
                g.drawLine(7, 9, 12, 9);
            }
            case "MASTERY" -> {
                g.drawOval(5, 2, 14, 14);
                g.drawPolyline(new int[]{8, 6, 12, 18, 16}, new int[]{15, 22, 19, 22, 15}, 5);
                g.drawPolyline(new int[]{9, 11, 15}, new int[]{9, 11, 7}, 3);
            }
            case "code" -> {
                g.drawPolyline(new int[]{7, 2, 7}, new int[]{7, 12, 17}, 3);
                g.drawPolyline(new int[]{17, 22, 17}, new int[]{7, 12, 17}, 3);
                g.drawLine(14, 4, 10, 20);
            }
            case "DASHBOARD" -> {
                for (int i = 0; i < 4; i++) {
                    g.drawRoundRect(3 + i % 2 * 11, 3 + i / 2 * 11, 7, 7, 2, 2);
                }
            }
            case "COURSES" -> {
                g.drawRoundRect(4, 3, 16, 18, 3, 3);
                g.drawLine(4, 16, 20, 16);
                g.drawLine(8, 8, 15, 8);
            }
            case "PRACTICE" -> {
                g.drawRoundRect(2, 4, 20, 16, 4, 4);
                g.drawPolyline(new int[]{6, 9, 6}, new int[]{9, 12, 15}, 3);
                g.drawLine(12, 15, 17, 15);
            }
            case "QUIZZES" -> {
                g.drawOval(2, 2, 20, 20);
                g.drawPolyline(new int[]{7, 11, 17}, new int[]{12, 16, 9}, 3);
            }
            case "PROGRESS" -> {
                g.drawLine(4, 20, 4, 14);
                g.drawLine(12, 20, 12, 9);
                g.drawLine(20, 20, 20, 4);
            }
            case "SETTINGS", "sun" -> {
                boolean gear = name.equals("SETTINGS");
                g.drawOval(7, 7, 10, 10);
                if (gear) g.drawOval(4, 4, 16, 16);
                for (int i = 0; i < 8; i++) {
                    g.drawLine(12, 2, 12, 4);
                    g.rotate(Math.PI / 4, 12, 12);
                }
            }
            case "moon" -> {
                var moon = new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Double(3, 3, 18, 18));
                moon.subtract(new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Double(9, -1, 16, 16)));
                g.draw(moon);
            }
            case "search" -> {
                g.drawOval(3, 3, 14, 14);
                g.drawLine(15, 15, 21, 21);
            }
        }
        g.dispose();
    }
}
