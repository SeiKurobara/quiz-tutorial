package com.devlearn.ui;

import com.devlearn.controller.NavigationController;
import com.devlearn.controller.Page;
import com.devlearn.service.LearningSummary;
import com.devlearn.service.ProgressService;
import java.util.function.Consumer;
import com.devlearn.ui.components.CardPanel;
import com.devlearn.ui.components.ShortcutCard;
import com.devlearn.ui.components.TerminalIllustration;
import com.devlearn.ui.learning.ReadingPage;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

public final class DashboardPanel extends JPanel {
    private final int fontSize;
    private final JButton study=new JButton();
    private final Color muted = new Color(FlatLaf.isLafDark() ? 0xCBD5E1 : 0x475569);

    public DashboardPanel(NavigationController controller, int fontSize, LearningSummary summary,
                          Consumer<String> openLesson, Consumer<String> openCourse,
                          com.devlearn.model.AppSettings.Appearance appearance, Consumer<String> openRoadmap) {
        super(new BorderLayout());
        this.fontSize = fontSize;

        JPanel links = row(new GridLayout(1, 3, 14, 0));
        links.add(link(controller, Page.PRACTICE, "Practice labs"));
        links.add(link(controller, Page.QUIZZES, "Skill checks"));
        links.add(link(controller, Page.PROGRESS, "Learning history"));

        JPanel quickAccess = row(new BorderLayout(0, 12));
        quickAccess.add(label("Quick access", fontSize + 4, true), BorderLayout.NORTH);
        quickAccess.add(links);

        JPanel content = row(new BorderLayout(0, 20));
        content.add(welcome(summary, openLesson), BorderLayout.NORTH);
        content.add(quickAccess);
        var paths = row(new GridLayout(0, 1, 0, 6));
        if (!summary.courses().isEmpty()) paths.add(study);
        paths.add(shortcuts());
        if (summary.path() != null && !summary.courses().isEmpty()) {
            var all = summary.lessons();
            var path = summary.path();
            long done = all.stream().filter(l -> path.cleared(l.id())).count();
            long available = all.stream().filter(l -> path.unlocked(l.id()) && !path.cleared(l.id())).count();
            var active = summary.next().flatMap(lesson -> summary.courses().stream()
                    .filter(c -> c.lessons().contains(lesson)).findFirst());
            var map = new JButton("Roadmap   ·   " + active.map(c -> c.title() + "   ·   ").orElse("")
                    + done + "/" + all.size() + "   ·   " + available + " available");
            map.setToolTipText("Full checkpoints across all subjects. Next: " +
                    summary.next().map(l -> l.title()).orElse("Review completed material"));
            map.setName("dashboard.roadmap");
            map.addActionListener(e -> openRoadmap.accept(active.orElse(summary.courses().getFirst()).id()));
            paths.add(map);
        }
        content.add(paths, BorderLayout.SOUTH);

        // Keep the cards at their natural height on tall displays.
        JPanel library = row(new GridLayout(0, 1, 0, 10));
        for (var course : summary.courses()) {
            var card = new CardPanel(new BorderLayout(12, 6));
            card.setBorder(new EmptyBorder(14, 18, 14, 18));
            int done = summary.completed(course);
            int percent = ProgressService.percent(done, course.lessons().size());
            card.add(new CourseBanner(course.id(), course.title(), course.modules().size() + " modules   ·   "
                    + course.lessons().size() + " lessons   ·   " + course.minutes() + " min", appearance), BorderLayout.NORTH);
            var detail = new JTextArea();
            ((javax.swing.text.DefaultCaret) detail.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
            detail.setText(course.description());
            detail.setEditable(false);
            detail.setFocusable(false);
            detail.setLineWrap(true);
            detail.setWrapStyleWord(true);
            detail.setOpaque(false);
            detail.setForeground(muted);
            detail.setRows(2);
            card.add(detail);
            var meter = new JProgressBar(0, 100);
            meter.setValue(percent);
            meter.setStringPainted(true);
            meter.setString(percent + "% complete");
            meter.getAccessibleContext().setAccessibleName(course.title() + " progress");
            meter.setForeground(CourseBanner.accent(appearance.themes() ? course.id() : ""));
            card.add(meter, BorderLayout.SOUTH);
            var start = new JButton(done == 0 ? "Start" : percent == 100 ? "Review" : "Continue");
            start.setName("dashboard.course." + course.id());
            CourseBanner.primary(start, appearance.themes() ? course.id() : "");
            start.addActionListener(e -> openCourse.accept(course.id()));
            card.add(start, BorderLayout.EAST);
            library.add(card);
        }
        var lower = row(new BorderLayout(0, 12));
        lower.add(label("Available courses", fontSize + 4, true), BorderLayout.NORTH);
        lower.add(library);
        if (!summary.recent().isEmpty()) {
            var recent = row(new GridLayout(0, 1, 0, 6));
            recent.add(label("Recently opened", fontSize + 3, true));
            for (var lesson : summary.recent()) {
                var link = new JButton(lesson.title());
                link.setHorizontalAlignment(SwingConstants.LEFT);
                link.addActionListener(e -> openLesson.accept(lesson.id()));
                recent.add(link);
            }
            lower.add(recent, BorderLayout.SOUTH);
        }
        var stack = row(new BorderLayout(0, 20));
        stack.add(content, BorderLayout.NORTH);
        stack.add(lower);
        var canvas = new ReadingPage();
        canvas.add(stack);
        JScrollPane scroll = new JScrollPane(canvas);
        scroll.setName("dashboard.scroll");
        scroll.getViewport().setBackground(UIManager.getColor("Panel.background"));
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(fontSize * 2);
        scroll.getHorizontalScrollBar().setUnitIncrement(fontSize * 2);
        add(scroll);
    }

    void studyPlan(String summary,Runnable open) {
        study.setName("dashboard.study");
        study.setText("Study plan · "+summary);
        study.setToolTipText(study.getText());
        for (var listener : study.getActionListeners()) study.removeActionListener(listener);
        study.addActionListener(e -> open.run());
    }

    private JPanel welcome(LearningSummary summary, Consumer<String> openLesson) {
        CardPanel hero = new CardPanel(new BorderLayout(16, 0));
        hero.setBorder(new EmptyBorder(22, 26, 22, 22));

        JPanel copy = row(new BorderLayout(0, 10));
        boolean started = !summary.recent().isEmpty();
        copy.add(label(started ? "Welcome back" : "Welcome to DevLearn", fontSize + 12, true), BorderLayout.NORTH);
        JPanel description = row(new GridLayout(2, 1, 0, 3));
        int total = summary.lessons().size();
        var next = summary.next();
        description.add(label(total == 0 ? "Course data unavailable. Check your installation."
                : next.map(l -> "Up next: " + l.title()).orElse("All lessons complete!"), fontSize, false));
        description.add(label(summary.completed() + "/" + total + " lessons  ·  "
                + ProgressService.percent(summary.completed(), total) + "%  ·  Quiz average: "
                + summary.quizAverage(), fontSize, false));
        copy.add(description);

        JButton courses = new JButton(next.isEmpty() ? "Review courses" : started ? "Continue learning" : "Start learning",
                new Glyph("COURSES", fontSize + 2));
        courses.setName("dashboard.COURSES");
        courses.setIconTextGap(9);
        courses.setFont(courses.getFont().deriveFont(Font.BOLD, (float) fontSize));
        courses.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        courses.putClientProperty("FlatLaf.style", "arc: 16; margin: 7,14,7,14; background: #2563EB; "
                + "foreground: #FFFFFF; focusedBackground: #1D4ED8; hoverBackground: #1D4ED8; pressedBackground: #1E40AF");
        courses.addActionListener(e -> openLesson.accept(next.map(l -> l.id()).orElse("")));
        Availability.set(courses, total > 0, "No lessons are installed. Restore the application JAR.");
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
        hints.add(key("Alt+9"));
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
