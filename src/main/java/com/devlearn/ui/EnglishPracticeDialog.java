package com.devlearn.ui;

import com.devlearn.curriculum.EnglishResearch;
import com.devlearn.curriculum.EnglishResearch.PracticeCase;
import com.devlearn.curriculum.EnglishResearch.Track;
import com.devlearn.mastery.LearningPath;
import com.devlearn.ui.learning.ReadingPage;
import javax.swing.*;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Optional tracks share the course's lesson gates, but never each other's drafts. */
final class EnglishPracticeDialog extends JDialog {
    static final class Session {
        private final Track track;
        private final Map<PracticeCase, MessageWorkshop> drafts = new HashMap<>();
        private int index;

        Session(Track track) { this.track = track; }

        void clear() {
            drafts.values().forEach(MessageWorkshop::clearDraft);
            drafts.clear();
            index = 0;
        }
    }

    private final ReadingPage page = new ReadingPage();
    private final JScrollPane scroll = new JScrollPane(page);
    private final JButton lesson = new JButton();
    private final Font font;
    private final String prefix;

    EnglishPracticeDialog(Window owner, EnglishResearch registry, LearningPath path, Session session,
                   int size, Consumer<String> open) {
        super(owner, session.track.title + " · Optional practice", ModalityType.APPLICATION_MODAL);
        prefix = session.track.id + ".";
        var cases = registry.cases(session.track);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        Availability.install(getRootPane());
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        font = UIManager.getFont("Label.font").deriveFont((float)size);
        var select = new JComboBox<String>();
        select.setName(prefix + "case");
        select.getAccessibleContext().setAccessibleName(session.track.title + " scenario");
        for (var item : cases) {
            select.addItem((path.unlocked(item.lesson()) ? "" : "Locked · ")
                    + registry.lessons().get(item.lesson()).level() + " · " + item.title());
        }
        select.setSelectedIndex(session.index);
        select.addActionListener(e -> {
            session.index = select.getSelectedIndex();
            render(registry, path, session);
        });
        lesson.setName(prefix + "lesson");
        lesson.addActionListener(e -> {
            var id = cases.get(session.index).lesson();
            dispose();
            open.accept(path.unlocked(id) ? id : path.blocker(id).id());
        });
        var close = new JButton("Close");
        close.setName(prefix + "close");
        close.addActionListener(e -> dispose());
        for (var component : new JComponent[]{select, lesson, close}) component.setFont(font);
        var actions = new JPanel(new GridLayout(1, 2, 8, 0));
        actions.add(lesson);
        actions.add(close);
        var main = new JPanel(new BorderLayout(8, 8));
        main.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        main.add(select, BorderLayout.NORTH);
        main.add(scroll);
        main.add(actions, BorderLayout.SOUTH);
        setContentPane(main);
        setSize(Math.min(820, owner.getWidth()-30), Math.min(700, owner.getHeight()-30));
        setLocationRelativeTo(owner);
        render(registry, path, session);
    }

    private void render(EnglishResearch registry, LearningPath path, Session session) {
        page.removeAll();
        var item = registry.cases(session.track).get(session.index);
        var id = item.lesson();
        if (!path.unlocked(id)) {
            var first = path.blocker(id);
            lesson.setText("Open prerequisite");
            paragraph("locked", "First finish " + first.title() + ": " + path.remaining(first.id()));
        } else {
            lesson.setText("Open lesson");
            paragraph("guide", item.guide());
            var decision = item.decision();
            paragraph("question", "Quick check · Ungraded\n" + decision.prompt());
            var choices = new JComboBox<>(decision.choices().toArray(String[]::new));
            choices.setName(prefix + "choice");
            choices.setFont(font);
            choices.getAccessibleContext().setAccessibleName(decision.prompt());
            choices.setSelectedIndex(-1);
            page.add(choices);
            var feedback = paragraph("feedback", "Choose a response for feedback. Use the arrow keys to try another.");
            choices.getAccessibleContext().setAccessibleDescription(feedback.getText());
            choices.addActionListener(e -> {
                boolean correct = decision.answer().equals(choices.getSelectedItem());
                feedback.setText((correct ? "Correct. " : "Try again. ") + item.feedback());
                choices.getAccessibleContext().setAccessibleDescription(feedback.getText());
                page.revalidate();
            });
            var workshop = session.drafts.computeIfAbsent(item, key -> new MessageWorkshop(key.task()));
            workshop.resizeText(font.getSize());
            page.add(workshop);
            var sources = new StringBuilder("Sources");
            registry.sources().stream().filter(s -> item.refs().contains(s.id())).forEach(s ->
                    sources.append("\n\n").append(s.citation()).append("\n").append(s.finding())
                            .append("\n").append(s.url()));
            paragraph("sources", sources.toString());
        }
        page.revalidate();
        page.repaint();
        scroll.getViewport().setViewPosition(new Point());
    }

    private JTextArea paragraph(String name, String value) {
        var text = new JTextArea(value);
        text.setName(prefix + name);
        text.getAccessibleContext().setAccessibleName(name);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setOpaque(false);
        text.setFont(font);
        page.add(text);
        return text;
    }
}
