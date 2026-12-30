package com.devlearn.ui.components;

import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import java.awt.*;

public final class CardPanel extends JPanel {
    public CardPanel(LayoutManager layout) {
        super(layout);
        setOpaque(false);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        paintSurface(graphics, getWidth(), getHeight(), false, false);
    }

    static void paintSurface(Graphics graphics, int width, int height, boolean highlighted, boolean focused) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        boolean dark = FlatLaf.isLafDark();
        boolean contrast = UIManager.getBoolean("DevLearn.contrast");
        Color surface = dark ? (contrast ? Color.BLACK : new Color(0x1F2937)) : Color.WHITE;
        Color accent = new Color(dark ? 0x3B82F6 : 0x2563EB);
        int arc = Math.min(26, height / 2);
        g.setColor(highlighted ? new Color(dark ? 0x233552 : 0xEFF6FF) : surface);
        g.fillRoundRect(0, 0, width, height, arc, arc);
        g.setColor(highlighted || focused ? accent : contrast ? UIManager.getColor("Label.foreground")
                : new Color(dark ? 0x334155 : 0xE2E8F0));
        if (focused) g.setStroke(new BasicStroke(2));
        int inset = focused ? 1 : 0;
        g.drawRoundRect(inset, inset, width - 1 - 2 * inset, height - 1 - 2 * inset, arc, arc);
        g.dispose();
    }
}
