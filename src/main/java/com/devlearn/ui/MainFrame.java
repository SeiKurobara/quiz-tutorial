package com.devlearn.ui;

import com.devlearn.config.ThemeConfig;
import com.devlearn.controller.NavigationController;
import com.devlearn.controller.Page;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.Locale;

import static com.devlearn.controller.Page.*;

public final class MainFrame extends JFrame {
    private final NavigationController controller;
    private final EnumMap<Page, JButton> navigation = new EnumMap<>(Page.class);
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = panel(cards);
    private final JLabel title = label("", 23, true);
    private final JTextField search = new JTextField(17);
    private final JButton theme = new JButton();
    private final JButton preference = new JButton();
    private final JLabel mode = label("", 15, false);

    public MainFrame(NavigationController controller) {
        super("DevLearn");
        this.controller = controller;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(960, 640));
        setSize(1160, 760);
        setLocationRelativeTo(null);

        JPanel workspace = panel(new BorderLayout(0, 30));
        workspace.setBorder(new EmptyBorder(28, 32, 32, 32));
        workspace.add(header(), BorderLayout.NORTH);
        workspace.add(pages);
        add(sidebar(), BorderLayout.WEST);
        add(workspace);

        for (Page page : Page.values()) {
            JPanel view = switch (page) {
                case DASHBOARD -> dashboard();
                case COURSES -> empty(page, "No courses installed",
                        "Linux CLI, Docker and Git lessons will appear here when available.", DASHBOARD);
                case PRACTICE -> empty(page, "No exercises available",
                        "Practice exercises will appear here with supported courses.", COURSES);
                case QUIZZES -> empty(page, "No quizzes available",
                        "Check your course library for lessons that include quizzes.", COURSES);
                case PROGRESS -> empty(page, "No learning history yet",
                        "Completed lessons and quiz results will appear here.", COURSES);
                case SETTINGS -> settings();
            };
            view.setName("page." + page.name());
            pages.add(view, page.name());
        }
        controller.setOnChange(page -> {
            if (SwingUtilities.isEventDispatchThread()) showPage(page);
            else SwingUtilities.invokeLater(() -> showPage(page));
        });
        updateTheme();
        showPage(controller.current());
    }

    private void showPage(Page page) {
        title.setText(page.title());
        setTitle(page.title() + " · DevLearn");
        navigation.forEach((key, button) -> {
            boolean active = key == page;
            button.putClientProperty("JButton.buttonType", active ? null : "borderless");
            button.putClientProperty("FlatLaf.style", "arc: 16; margin: 6,12,6,12"
                    + (active ? "; background: #2563EB; foreground: #FFFFFF; focusedBackground: #1D4ED8; hoverBackground: #1D4ED8; pressedBackground: #1E40AF" : ""));
            button.setFont(button.getFont().deriveFont(key == page ? Font.BOLD : Font.PLAIN, 15f));
        });
        cards.show(pages, page.name());
    }

    private JPanel sidebar() {
        JPanel rail = new Surface(false);
        rail.setLayout(new BorderLayout(0, 38));
        rail.setPreferredSize(new Dimension(210, 0));
        rail.setBorder(new EmptyBorder(30, 16, 24, 16));
        JLabel brand = label("DevLearn", 22, true);
        brand.setIcon(new Glyph("code", 30));
        brand.setIconTextGap(10);
        brand.setBorder(new EmptyBorder(0, 12, 0, 0));
        rail.add(brand, BorderLayout.NORTH);

        JPanel links = panel(new GridLayout(0, 1, 0, 6));
        for (Page page : Page.values()) {
            JButton button = action(page.title(), page);
            button.setName("nav." + page.name());
            button.setIcon(new Glyph(page.name(), 20));
            button.setIconTextGap(13);
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setPreferredSize(new Dimension(176, 46));
            navigation.put(page, button);
            if (page == SETTINGS) rail.add(button, BorderLayout.SOUTH);
            else links.add(button);
        }
        JPanel stack = panel(new BorderLayout());
        stack.add(links, BorderLayout.NORTH);
        rail.add(stack);
        return rail;
    }

    private JPanel header() {
        JPanel bar = panel(new BorderLayout(12, 0));
        bar.add(title);
        JPanel tools = panel(new BorderLayout(12, 0));
        search.setName("searchField");
        search.putClientProperty("JTextField.placeholderText", "Search pages");
        search.putClientProperty("JTextField.leadingIcon", new Glyph("search", 17));
        search.putClientProperty("JComponent.roundRect", true);
        search.setMargin(new Insets(9, 10, 9, 10));
        search.getAccessibleContext().setAccessibleName("Search pages");
        installSearch();
        tools.add(search);
        theme.setName("themeToggle");
        theme.setPreferredSize(new Dimension(42, 40));
        theme.putClientProperty("JComponent.roundRect", true);
        theme.addActionListener(e -> toggleTheme());
        tools.add(theme, BorderLayout.EAST);
        bar.add(tools, BorderLayout.EAST);
        return bar;
    }

    private void installSearch() {
        JPopupMenu results = new JPopupMenu();
        results.setFocusable(false);
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refresh(); }
            public void removeUpdate(DocumentEvent e) { refresh(); }
            public void changedUpdate(DocumentEvent e) { refresh(); }

            private void refresh() {
                results.setVisible(false);
                results.removeAll();
                String query = search.getText().strip().toLowerCase(Locale.ROOT);
                if (query.isEmpty()) return;
                for (Page page : Page.values()) {
                    if (!page.title().toLowerCase(Locale.ROOT).contains(query)) continue;
                    JMenuItem item = new JMenuItem(page.title(), new Glyph(page.name(), 17));
                    item.addActionListener(e -> {
                        search.setText("");
                        controller.navigate(page);
                    });
                    results.add(item);
                }
                if (results.getComponentCount() == 0) {
                    results.add("No matching pages").setEnabled(false);
                }
                results.setPreferredSize(null);
                results.setPopupSize(search.getWidth(), results.getPreferredSize().height);
                if (search.isShowing() && search.hasFocus()) results.show(search, 0, search.getHeight());
            }
        });
        search.addActionListener(e -> {
            if (results.getComponentCount() > 0) ((JMenuItem) results.getComponent(0)).doClick(0);
        });
        search.registerKeyboardAction(e -> search.setText(""), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_FOCUSED);
        getRootPane().registerKeyboardAction(e -> {
            search.requestFocusInWindow();
            search.selectAll();
        }, KeyStroke.getKeyStroke(KeyEvent.VK_K, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private JPanel dashboard() {
        JPanel intro = new Surface(true);
        intro.setLayout(new BorderLayout(0, 14));
        intro.setBorder(new EmptyBorder(26, 28, 26, 28));
        intro.add(label("Welcome to DevLearn", 27, true), BorderLayout.NORTH);
        intro.add(label("Learn Linux CLI, Docker and Git offline. No courses are installed yet.", 15, false));
        JButton courses = action("View courses", COURSES);
        courses.putClientProperty("FlatLaf.style", "arc: 14; margin: 9,16,9,16; background: #2563EB; "
                + "foreground: #FFFFFF; focusedBackground: #1D4ED8; hoverBackground: #1D4ED8; pressedBackground: #1E40AF");
        intro.add(left(courses), BorderLayout.SOUTH);

        JPanel shortcuts = panel(new GridLayout(1, 3, 14, 0));
        shortcuts.add(shortcut(PRACTICE, "Hands-on exercises"));
        shortcuts.add(shortcut(QUIZZES, "Knowledge checks"));
        shortcuts.add(shortcut(PROGRESS, "Learning history"));
        JPanel section = panel(new BorderLayout(0, 16));
        section.add(label("Quick access", 18, true), BorderLayout.NORTH);
        section.add(shortcuts);
        JPanel content = panel(new BorderLayout(0, 28));
        content.add(intro, BorderLayout.NORTH);
        content.add(section);
        return top(content);
    }

    private JPanel shortcut(Page page, String detail) {
        JPanel card = new Surface(true);
        card.setLayout(new BorderLayout(0, 15));
        card.setBorder(new EmptyBorder(20, 18, 20, 18));
        card.add(new JLabel(new Glyph(page.name(), 25), SwingConstants.LEFT), BorderLayout.NORTH);
        card.add(label(detail, 14, false));
        card.add(action(page.title(), page), BorderLayout.SOUTH);
        return card;
    }

    private JPanel empty(Page page, String heading, String detail, Page target) {
        JPanel message = panel(new GridLayout(0, 1, 0, 10));
        message.add(new JLabel(new Glyph(page.name(), 36)));
        message.add(center(label(heading, 22, true)));
        message.add(center(label(detail, 14, false)));
        message.add(center(action("View " + target.title(), target)));
        JPanel view = new Surface(true);
        view.setLayout(new GridBagLayout());
        view.add(message);
        return view;
    }

    private JPanel settings() {
        JPanel card = new Surface(true);
        card.setLayout(new BorderLayout(20, 12));
        card.setBorder(new EmptyBorder(24, 24, 24, 24));
        card.add(label("Appearance", 18, true), BorderLayout.NORTH);
        card.add(mode);
        preference.addActionListener(e -> toggleTheme());
        card.add(preference, BorderLayout.EAST);
        return top(card);
    }

    private void toggleTheme() {
        ThemeConfig.apply(!FlatLaf.isLafDark());
        updateTheme();
    }

    private void updateTheme() {
        boolean dark = FlatLaf.isLafDark();
        String hint = dark ? "Switch to light mode" : "Switch to dark mode";
        theme.setIcon(new Glyph(dark ? "sun" : "moon", 20));
        theme.setToolTipText(hint);
        theme.getAccessibleContext().setAccessibleName(hint);
        mode.setText(dark ? "Dark mode" : "Light mode");
        preference.setText(hint);
        repaint();
    }

    private JButton action(String text, Page page) {
        JButton button = new JButton(text);
        button.putClientProperty("FlatLaf.style", "arc: 16; margin: 8,14,8,14");
        button.addActionListener(e -> controller.navigate(page));
        return button;
    }

    private static JLabel label(String text, int size, boolean bold) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) size));
        return label;
    }

    private static JPanel panel(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    private static JPanel top(Component component) {
        JPanel panel = panel(new BorderLayout());
        panel.add(component, BorderLayout.NORTH);
        return panel;
    }

    private static JPanel left(Component component) {
        JPanel panel = panel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.add(component);
        return panel;
    }

    private static JPanel center(Component component) {
        JPanel panel = panel(new GridBagLayout());
        panel.add(component);
        return panel;
    }

    private static final class Surface extends JPanel {
        private final boolean rounded;

        Surface(boolean rounded) {
            this.rounded = rounded;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(FlatLaf.isLafDark() ? new Color(0x1F2937) : Color.WHITE);
            int arc = rounded ? 24 : 0;
            g.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
            g.dispose();
        }
    }
}
