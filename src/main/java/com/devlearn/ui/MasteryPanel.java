package com.devlearn.ui;

import com.devlearn.mastery.Flashcards;
import com.devlearn.curriculum.EnglishResearch;
import com.devlearn.mastery.Mastery;
import com.devlearn.model.Course;
import com.devlearn.model.UserProgress;
import com.devlearn.practice.GitGuide;
import com.devlearn.practice.LinuxSandbox;
import com.devlearn.practice.DockerSandbox;
import com.devlearn.practice.GitSandbox.Mode;
import com.devlearn.ui.components.CardPanel;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class MasteryPanel extends JPanel {
    private final int fontSize;
    private final JTabbedPane tabs = new JTabbedPane();
    private final Color accent = new Color(FlatLaf.isLafDark() ? 0x93C5FD : 0x1D4ED8);

    public MasteryPanel(List<Course> courses, UserProgress progress, Map<String, List<String>> exerciseIdsByLesson,
                        Consumer<String> openLesson, int fontSize) {
        this(Mastery.from(courses, progress, exerciseIdsByLesson), openLesson, fontSize);
    }

    MasteryPanel(Mastery mastery, Consumer<String> openLesson, int fontSize) {
        super(new BorderLayout(0, 6));
        this.fontSize = fontSize;
        var score = new JLabel(mastery.xp() + " XP   ·   Level " + mastery.level() + "   ·   " +
                mastery.tracks().stream().filter(Mastery.Track::mastered).count() + "/" + mastery.tracks().size()
                + " courses mastered");
        score.setName("mastery.xp");
        score.setFont(score.getFont().deriveFont(Font.BOLD, fontSize + 2f));
        score.setForeground(accent);
        var header = new JPanel(new BorderLayout(0, 4));
        header.add(score);
        var level = new JProgressBar(0, Mastery.LEVEL_XP);
        level.setValue(mastery.xp() % Mastery.LEVEL_XP);
        level.setStringPainted(true);
        level.setString((Mastery.LEVEL_XP - level.getValue()) + " XP to level " + (mastery.level() + 1));
        header.add(level, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        tabs.setName("mastery.tabs");
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.addTab("Roadmap", roadmap(mastery, openLesson));
        var available = mastery.tracks().stream().flatMap(t -> t.steps().stream())
                .filter(Mastery.Step::unlocked).map(Mastery.Step::lesson).toList();
        tabs.addTab("Flashcards", flashcards(new Flashcards(available)));
        tabs.addTab("Badges", badges(mastery));
        add(tabs);
    }

    void englishSkills(EnglishResearch registry, UserProgress progress) {
        var scores = registry.scores(progress);
        var text = new StringBuilder("English · Latest graded topic scores\n")
                .append("Each topic counts once. Practice affects Study plan only.\n\n");
        for (var skill : EnglishResearch.Skill.values()) {
            var score = scores.get(skill);
            text.append(skill).append(" · ").append(score == null ? "Not assessed"
                    : score.correct() + "/" + score.total() + " correct").append("\n");
        }
        text.append("\nWriting scores cover guided wording and editing tasks. Free drafts are self-reviewed only.\n")
                .append("\nCEFR curriculum path · Quiz scores do not certify a level.\n");
        for (var level : EnglishResearch.Level.values()) {
            long count = registry.lessons().values().stream().filter(a -> a.level() == level).count();
            text.append(level).append(" · ").append(count == 0 ? "Planned" : count + " lessons installed");
            if (count > 0) text.append(" · ").append(count * level.topicSize()).append(" topic questions");
            text.append("\n");
        }
        text.append("\nTopic checkpoints · Complete the lesson and required exercises, then score at least 80%.\n")
                .append("Pre-A1–A2: 4 of 4 correct. B1–C2: any 4 of 5 correct. The fifth question uses a new situation.\n")
                .append("After submitting, choose Review answers to compare your response with the lesson example.\n");
        text.append("\nResearch library · Reviewed ").append(registry.reviewed()).append("\n");
        for (var source : registry.sources()) {
            text.append("\n").append(source.citation()).append("\n").append(source.finding())
                    .append("\n").append(source.url()).append("\n");
        }
        var report = new JTextArea(text.toString());
        report.setName("mastery.english");
        report.getAccessibleContext().setAccessibleName("English skills and research library");
        report.setEditable(false);
        report.setLineWrap(true);
        report.setWrapStyleWord(true);
        report.setMargin(new Insets(12, 12, 12, 12));
        report.setFont(tabs.getFont().deriveFont((float) fontSize));
        report.setCaretPosition(0);
        tabs.addTab("English skills", new JScrollPane(report));
    }

    void studyPlan(StudyPanel study) {
        int index=tabs.indexOfTab("Study plan");
        if (index<0) tabs.addTab("Study plan",study);
        else tabs.setComponentAt(index,study);
    }

    void showStudyPlan() { tabs.setSelectedIndex(tabs.indexOfTab("Study plan")); }

    void gitSkills(java.util.Set<String> saved, Consumer<Mode> open) {
        skills("git","Git",GitGuide.SKILLS,saved,open,m -> m.goal,"Predict HEAD in Guide, solve the challenge and select Save skill.");
    }

    void dockerSkills(java.util.Set<String> saved, Consumer<DockerSandbox.Mode> open) {
        var modes = java.util.Arrays.stream(DockerSandbox.Mode.values()).filter(m -> m!=DockerSandbox.Mode.FREE).toList();
        skills("docker","Docker",modes,saved,open,m -> m.goal,"Complete a simulated deployment and select Save skill.");
    }

    void linuxSkills(java.util.Set<String> saved, Consumer<LinuxSandbox.Mode> open) {
        var modes = java.util.Arrays.stream(LinuxSandbox.Mode.values()).filter(m -> m!=LinuxSandbox.Mode.FREE).toList();
        skills("linux","Linux",modes,saved,open,m -> m.goal,"Solve a challenge in the virtual project and select Save skill.");
    }

    private <T extends Enum<T>> void skills(String id,String title,List<T> modes,java.util.Set<String> saved,
                                           Consumer<T> open,java.util.function.Function<T,String> goal,String instruction) {
        var rows = column();
        var summary = card(rows);
        long done = modes.stream().filter(m -> saved.contains(m.name())).count();
        text(summary,id+"Count",title+" skills · " + done + "/" + modes.size() + " verified",true);
        text(summary,id+"Help",instruction+" These optional skills do not change course checkpoints or quiz scores.",false);
        for (var mode : modes) {
            var row = card(rows);
            text(row,id+"Title."+mode.name(),mode + (saved.contains(mode.name()) ? " · Verified" : ""),true);
            text(row,id+"Goal."+mode.name(),goal.apply(mode),false);
            button(row,id+"."+mode.name(),saved.contains(mode.name()) ? "Review" : "Practice")
                    .addActionListener(e -> open.accept(mode));
        }
        var list = scroll(id+"Skills",rows);
        int index = tabs.indexOfTab(title+" skills");
        if (index<0) tabs.addTab(title+" skills",list);
        else tabs.setComponentAt(index,list);
    }

    private JScrollPane roadmap(Mastery mastery, Consumer<String> openLesson) {
        var rows = column();
        var review = card(rows);
        var suggestion = mastery.review();
        if (suggestion.isPresent()) {
            var next = suggestion.get();
            text(review, "review", "Recommended review · " + next.lesson().title(), true);
            text(review, "reason", next.reason(), false);
            button(review, "openLesson", "Open lesson").addActionListener(e -> openLesson.accept(next.lesson().id()));
        } else {
            text(review, "review", mastery.tracks().isEmpty() ? "No courses installed."
                    : "All courses mastered! Keep your streak going with flashcards.", true);
        }
        for (var track : mastery.tracks()) {
            var panel = card(rows);
            var course = track.course();
            var id = course.id();
            text(panel, "course." + id, course.title() + (track.mastered() ? " · Mastered" : ""), true);
            var bar = new JProgressBar();
            bar.setName("mastery.progress." + id);
            bar.getAccessibleContext().setAccessibleName(course.title() + " mastery");
            bar.setValue(track.percent());
            bar.setStringPainted(true);
            panel.add(bar);
            var best = track.best().isPresent() ? track.best().getAsInt() + "%" : "not taken";
            text(panel, "stats." + id, "Lessons " + track.lessonsDone() + "/" + track.steps().size()
                    + "   ·   Labs " + track.labsDone() + "/" + track.labsTotal()
                    + "\nBest foundation quiz: " + best + "   ·   Goal: " + Mastery.PASS + "%", false);
            int index = 0;
            for (var module : course.modules()) {
                text(panel, "module." + id + "." + index, module.title(), true);
                for (var lesson : module.lessons()) {
                    var step = track.steps().get(index++);
                    String status = !step.unlocked() ? "Locked" : step.complete() ? "Complete" : !step.read() ? "Read lesson"
                            : step.done() == step.labs().size() ? "Pass topic quiz"
                            : "Labs " + step.done() + "/" + step.labs().size();
                    text(panel, "step." + lesson.id(), index + ". " + lesson.title() + " · " + status, false);
                }
            }
        }
        return scroll("roadmap", rows);
    }

    private JScrollPane badges(Mastery mastery) {
        var rows = column();
        var rules = card(rows);
        text(rules, "rules", "Earn XP once per milestone", true);
        text(rules, "points", "Lesson +" + Mastery.LESSON_XP + "   ·   Lab +" + Mastery.LAB_XP
                + "   ·   Project +100   ·   Foundation pass +" + Mastery.QUIZ_XP
                + "\nPerfect quiz +50   ·   Module +150   ·   Course +500"
                + "\nEnglish awards its course bonus once at the foundation checkpoint."
                + "\nMaster every lesson and lab and score at least " + Mastery.PASS + "% on each quiz.", false);
        int i = 0;
        for (var badge : mastery.badges()) {
            var panel = card(rows);
            text(panel, "badge." + i, (badge.earned() ? "★ Earned" : "☆ Locked") + " · " + badge.title(), true);
            text(panel, "goal." + i++, badge.goal(), false);
        }
        return scroll("badges", rows);
    }

    private JScrollPane flashcards(Flashcards deck) {
        var rows = column();
        var panel = card(rows);
        var status = text(panel, "status", "", true);
        var prompt = text(panel, "question", "", false);
        var answer = text(panel, "answer", "", true);
        var reveal = button(panel, "reveal", "F  ·  Reveal answer");
        var grade = new JPanel(new GridLayout(1, 2, 8, 0));
        grade.setOpaque(false);
        var again = button(grade, "again", "1  ·  Again");
        var known = button(grade, "known", "2  ·  Got it");
        panel.add(grade);
        var restart = button(panel, "restart", "R  ·  Restart deck");
        text(panel, "hint", "Try to answer from memory. Missed cards return at the end of the deck.", false);
        var scroll = scroll("flashcards", rows);
        Runnable refresh = () -> {
            boolean finished = deck.current().isEmpty();
            status.setText("Recalled " + deck.recalled() + "/" + deck.total() + "   ·   Streak " + deck.streak());
            prompt.setText(deck.current().map(l -> l.check()).orElse(deck.total() == 0
                    ? "No flashcards available." : "Deck cleared! You recalled every card."));
            answer.setText(deck.revealed() ? deck.current().orElseThrow().answer() : "");
            answer.setVisible(deck.revealed());
            reveal.setVisible(!finished && !deck.revealed());
            grade.setVisible(deck.revealed());
            Availability.set(restart, deck.total() > 0, "Unlock a lesson with flashcards to start a review.");
            panel.revalidate();
            panel.repaint();
        };
        refresh.run();
        Runnable update = () -> {
            refresh.run();
            var focus = deck.current().isEmpty() ? restart : deck.revealed() ? again : reveal;
            focus.requestFocusInWindow();
            scroll.getVerticalScrollBar().setValue(0);
        };
        bind(scroll, reveal, KeyEvent.VK_F, deck::reveal, update);
        bind(scroll, again, KeyEvent.VK_1, () -> deck.grade(false), update);
        bind(scroll, known, KeyEvent.VK_2, () -> deck.grade(true), update);
        bind(scroll, restart, KeyEvent.VK_R, deck::restart, update);
        return scroll;
    }

    private static void bind(JScrollPane scroll, JButton control, int key, Runnable action, Runnable update) {
        control.addActionListener(e -> {
            action.run();
            update.run();
        });
        scroll.getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, 0), control.getName());
        scroll.getActionMap().put(control.getName(), new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                if (control.isShowing()) control.doClick(0);
            }
        });
    }

    private static JPanel column() {
        var rows = new JPanel();
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        return rows;
    }

    private static JPanel card(JPanel rows) {
        var panel = new CardPanel(null);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(12, 14, 12, 14));
        rows.add(Box.createVerticalStrut(10));
        rows.add(panel);
        return panel;
    }

    private JTextArea text(JPanel panel, String name, String value, boolean heading) {
        var text = new JTextArea();
        ((javax.swing.text.DefaultCaret) text.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        text.setText(value);
        text.setName("mastery." + name);
        text.setEditable(false);
        text.setFocusable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setOpaque(false);
        text.setBorder(new EmptyBorder(4, 0, 6, 0));
        text.setForeground(heading ? accent : UIManager.getColor("Label.foreground"));
        text.setFont(UIManager.getFont("Label.font").deriveFont(heading ? Font.BOLD : Font.PLAIN,
                heading ? fontSize + 1f : (float) fontSize));
        text.setSize(300, Short.MAX_VALUE);
        panel.add(text);
        return text;
    }

    private static JButton button(JPanel panel, String name, String title) {
        var button = new JButton(title);
        button.setName("mastery." + name);
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, button.getPreferredSize().height));
        panel.add(button);
        return button;
    }

    private static JScrollPane scroll(String name, JPanel rows) {
        var content = new JPanel(new BorderLayout()) {
            @Override public Dimension getPreferredSize() {
                var size = super.getPreferredSize();
                if (getParent() instanceof JViewport port) size.width = port.getWidth();
                return size;
            }
        };
        content.add(rows, BorderLayout.NORTH);
        var scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setName("mastery." + name);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) {
                int width = Math.max(1, e.getComponent().getWidth() - 28);
                for (var row : rows.getComponents()) {
                    if (row instanceof CardPanel card) {
                        for (var child : card.getComponents()) {
                            if (child instanceof JTextArea text) text.setSize(width, Short.MAX_VALUE);
                        }
                    }
                }
                rows.revalidate();
            }
        });
        return scroll;
    }
}
