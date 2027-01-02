package com.devlearn.ui.learning;

import com.devlearn.ui.components.CardPanel;
import javax.swing.*;
import java.awt.*;

public final class LearningLayout {
    public static final int XS = 4, SM = 8, MD = 12, LG = 16, XL = 24, XXL = 32;

    private LearningLayout() {}

    /** Measure outside the responsive panels so changing their padding cannot flip the mode. */
    public static boolean shortWindow(JComponent view) {
        var root = view.getRootPane();
        return root != null && root.getContentPane().getHeight() < 720;
    }

    public static JPanel section(LayoutManager layout, int inset) {
        var card = new CardPanel(layout);
        card.setBorder(BorderFactory.createEmptyBorder(inset, inset, inset, inset));
        return card;
    }

    public static Font heading(int size) {
        return UIManager.getFont("Label.font").deriveFont(Font.BOLD, size + 6f);
    }

    public static JPanel actions(Component left, Component right) {
        var row = new JPanel(new BorderLayout(SM, 0));
        row.setOpaque(false);
        row.add(left);
        row.add(right, BorderLayout.EAST);
        return row;
    }
}
