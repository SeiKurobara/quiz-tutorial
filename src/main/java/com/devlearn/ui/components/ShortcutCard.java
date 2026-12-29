package com.devlearn.ui.components;

import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/** A single focusable action with a descriptive caption and a shortcut hint. */
public final class ShortcutCard extends JButton {
    public ShortcutCard(String title, String detail, Icon icon, String shortcut, int fontSize) {
        setLayout(new BorderLayout(0, 4));
        setContentAreaFilled(false);
        setOpaque(false);
        setBorder(new EmptyBorder(16, 18, 16, 18));
        setBorderPainted(false);
        setFocusPainted(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName(title);
        getAccessibleContext().setAccessibleDescription(detail + ", " + shortcut);

        boolean dark = FlatLaf.isLafDark();
        Color muted = new Color(dark ? 0xCBD5E1 : 0x475569);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(new EmptyBorder(0, 0, 9, 0));
        JLabel badge = new JLabel(icon, SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(dark ? 0x203B63 : 0xDBEAFE));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        badge.setBorder(new EmptyBorder(8, 8, 8, 8));
        top.add(badge, BorderLayout.WEST);
        JLabel hint = new JLabel(shortcut);
        hint.setForeground(muted);
        hint.setFont(hint.getFont().deriveFont(Font.PLAIN, fontSize - 2f));
        top.add(hint, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        JLabel heading = new JLabel(title);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, fontSize + 2f));
        add(heading);
        JLabel caption = new JLabel(detail);
        caption.setFont(caption.getFont().deriveFont(Font.PLAIN, fontSize - 1f));
        caption.setForeground(muted);
        add(caption, BorderLayout.SOUTH);
    }

    @Override
    public Dimension getPreferredSize() {
        return getLayout().preferredLayoutSize(this);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        CardPanel.paintSurface(graphics, getWidth(), getHeight(),
                getModel().isRollover() || getModel().isPressed(), isFocusOwner());
    }
}
