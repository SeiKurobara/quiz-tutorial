package com.devlearn.ui;

import com.devlearn.controller.NavigationController;
import com.devlearn.controller.Page;
import com.devlearn.ui.components.CardPanel;
import com.devlearn.ui.components.ShortcutCard;
import com.devlearn.ui.components.TerminalIllustration;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

public final class DashboardPanel extends JPanel {
    private final int fontSize;
    private final Color muted = new Color(FlatLaf.isLafDark() ? 0xCBD5E1 : 0x475569);

    public DashboardPanel(NavigationController controller, int fontSize) {
        super(new BorderLayout());
        this.fontSize = fontSize;

        JPanel links = row(new GridLayout(1, 3, 14, 0));
        links.add(link(controller, Page.PRACTICE, "CLI exercises"));
        links.add(link(controller, Page.QUIZZES, "Skill checks"));
        links.add(link(controller, Page.PROGRESS, "Learning history"));

        JPanel quickAccess = row(new BorderLayout(0, 12));
        quickAccess.add(label("Quick access", fontSize + 4, true), BorderLayout.NORTH);
        quickAccess.add(links);

        JPanel content = row(new BorderLayout(0, 20));
        content.add(welcome(controller), BorderLayout.NORTH);
        content.add(quickAccess);
        content.add(shortcuts(), BorderLayout.SOUTH);

        // Keep the cards at their natural height on tall displays.
        JPanel canvas = new JPanel(new BorderLayout());
        canvas.add(content, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(canvas);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(fontSize * 2);
        scroll.getHorizontalScrollBar().setUnitIncrement(fontSize * 2);
        add(scroll);
    }

    private JPanel welcome(NavigationController controller) {
        CardPanel hero = new CardPanel(new BorderLayout(16, 0));
        hero.setBorder(new EmptyBorder(22, 26, 22, 22));

        JPanel copy = row(new BorderLayout(0, 10));
        copy.add(label("Welcome to DevLearn", fontSize + 12, true), BorderLayout.NORTH);
        JPanel description = row(new GridLayout(2, 1, 0, 3));
        description.add(label("Learn Linux CLI, Docker and Git offline.", fontSize, false));
        description.add(label("No courses installed yet.", fontSize, false));
        copy.add(description);

        JButton courses = new JButton("View courses", new Glyph("COURSES", fontSize + 2));
        courses.setName("dashboard.COURSES");
        courses.setIconTextGap(9);
        courses.setFont(courses.getFont().deriveFont(Font.BOLD, (float) fontSize));
        courses.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        courses.putClientProperty("FlatLaf.style", "arc: 16; margin: 7,14,7,14; background: #2563EB; "
                + "foreground: #FFFFFF; focusedBackground: #1D4ED8; hoverBackground: #1D4ED8; pressedBackground: #1E40AF");
        courses.addActionListener(e -> controller.navigate(Page.COURSES));
        JPanel action = row(new FlowLayout(FlowLayout.LEFT, 0, 0));
        action.setBorder(new EmptyBorder(6, 0, 0, 0));
        action.add(courses);
        copy.add(action, BorderLayout.SOUTH);
        hero.add(copy, BorderLayout.WEST);
        hero.add(new TerminalIllustration());
        return hero;
    }

    private ShortcutCard link(NavigationController controller, Page page, String detail) {
        ShortcutCard card = new ShortcutCard(page.title(), detail, new Glyph(page.name(), 23),
                "Alt+" + (page.ordinal() + 1), fontSize);
        card.setName("dashboard." + page.name());
        card.addActionListener(e -> controller.navigate(page));
        return card;
    }

    private JPanel shortcuts() {
        JPanel hints = row(new FlowLayout(FlowLayout.CENTER, 9, 0));
        JLabel search = label("Search", fontSize - 1, false);
        search.setIcon(new Glyph("search", fontSize));
        search.setIconTextGap(7);
        hints.add(search);
        hints.add(key("Ctrl+K"));
        hints.add(Box.createHorizontalStrut(12));
        hints.add(label("Switch pages", fontSize - 1, false));
        hints.add(key("Alt+1"));
        hints.add(label("to", fontSize - 1, false));
        hints.add(key("Alt+6"));
        return hints;
    }

    private JPanel key(String text) {
        CardPanel key = new CardPanel(new BorderLayout());
        key.setBorder(new EmptyBorder(3, 9, 3, 9));
        key.add(label(text, fontSize - 2, true));
        return key;
    }

    private JLabel label(String text, int size, boolean bold) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) size));
        if (!bold) label.setForeground(muted);
        return label;
    }

    private static JPanel row(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }
}
