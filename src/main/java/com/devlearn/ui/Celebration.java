package com.devlearn.ui;

import javax.swing.*;
import java.awt.*;

/** Non-interactive glass pane. A single EDT timer owns the whole effect. */
final class Celebration extends JComponent {
    private static final Color[] COLORS = {Color.ORANGE, Color.CYAN, Color.PINK, Color.YELLOW};
    private final Timer timer = new Timer(30, e -> tick());
    private String message = "";
    private boolean animated;
    private long start;

    Celebration() {
        setName("reward.banner");
        setFocusable(false);
        setOpaque(false);
        setVisible(false);
    }

    void showReward(String text, boolean animate, boolean sound) {
        message = "✓  " + text;
        animated = animate;
        start = System.nanoTime();
        timer.setDelay(animate ? 30 : 1600);
        timer.setInitialDelay(timer.getDelay());
        timer.restart();
        setVisible(true);
        repaint();
        if (sound) Toolkit.getDefaultToolkit().beep();
    }

    private int elapsed() { return (int) ((System.nanoTime() - start) / 1_000_000); }

    private void tick() {
        if (!animated || elapsed() >= 1600) {
            timer.stop();
            setVisible(false);
        } else repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        var g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(UIManager.getFont("Label.font").deriveFont(Font.BOLD, 17f));
            int width = g.getFontMetrics().stringWidth(message) + 44;
            int x = (getWidth() - width) / 2;
            int ms = elapsed();
            int y = animated ? 22 - Math.max(0, 18 - ms / 10) : 22;
            if (animated) {
                for (int i = 0; i < 54; i++) {
                    g.setColor(COLORS[i % COLORS.length]);
                    g.fillRoundRect(x - 48 + (i * 97) % (width + 96),
                            (ms * (3 + i % 4) / 30 + i * 13 % 80) - 58, 6, 10, 3, 3);
                }
            }
            g.setColor(new Color(0x08664B));
            g.fillRoundRect(x, y, width, 48, 24, 24);
            g.setColor(Color.WHITE);
            g.drawString(message, x + 22, y + 30);
        } finally {
            g.dispose();
        }
    }

    @Override public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    @Override public boolean contains(int x, int y) { return false; }
}
