package com.devlearn.ui;

import com.devlearn.model.Course;
import com.devlearn.curriculum.Topic;
import com.devlearn.mastery.LearningPath;
import java.util.Map;
import com.devlearn.model.CourseModule;
import com.devlearn.model.Example;
import com.devlearn.model.Lesson;
import com.devlearn.service.ProgressService;
import com.devlearn.ui.components.CardPanel;
import com.devlearn.ui.learning.CommandPane;
import com.devlearn.ui.learning.ReadingPage;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public final class CoursesPanel extends JPanel {
    private final List<Course> courses;
    private final ProgressService progress;
    private final Consumer<String> practice;
    private final Consumer<String> quiz;
    private final Runnable changed;
    private final Map<String, Topic> topics;
    private final Map<String, List<String>> labIds;
    private final Consumer<String> review;
    private int fontSize;
    private final ReadingPage page = new ReadingPage();
    private final JScrollPane scroll = new JScrollPane(page,
            ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    private Course course;
    private Lesson lesson;
    private boolean revealed;
    private LearningPath path;
    private String notice;

    public CoursesPanel(List<Course> courses, ProgressService progress, Consumer<String> practice,
                        Consumer<String> quiz, Runnable changed, int fontSize, Map<String, Topic> topics,
                        Map<String, List<String>> labIds, Consumer<String> review, LearningPath path) {
        super(new BorderLayout());
        this.courses = List.copyOf(courses);
        this.progress = progress;
        this.practice = practice;
        this.quiz = quiz;
        this.changed = changed;
        this.topics = topics;
        this.labIds = labIds;
        this.review = review;
        this.path = path;
        this.fontSize = fontSize;
        scroll.setName("courses.scroll");
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        add(scroll);
        library();
    }

    public void library() {
        course = null;
        lesson = null;
        render(true);
    }

    public void openCourse(String courseId) {
        for (Course item : courses) {
            if (item.id().equals(courseId)) {
                course = item;
                lesson = null;
                render(true);
                return;
            }
        }
    }

    public void openLesson(String lessonId) {
        if (!path.unlocked(lessonId)) {
            var required = path.blocker(lessonId);
            if (required != null) {
                openLesson(required.id());
                notice = "Locked · First finish " + required.title() + " to continue.";
                refresh();
            }
            return;
        }
        for (Course item : courses) {
            for (Lesson entry : item.lessons()) {
                if (entry.id().equals(lessonId)) {
                    course = item;
                    lesson = entry;
                    notice = null;
                    revealed = false;
                    progress.visit(lessonId);
                    render(true);
                    changed.run();
                    return;
                }
            }
        }
    }

    public void refresh() {
        render(false);
    }

    void updatePath(LearningPath path) {
        boolean changed = lesson != null && this.path.topicReady(lesson.id()) != path.topicReady(lesson.id());
        this.path = path;
        if (changed) refresh();
    }

    void backTo(String id) {
        if (lesson == null || !lesson.id().equals(id)) openLesson(id);
        else refresh();
    }

    public void updateAppearance(int size) {
        fontSize = size;
        refresh();
    }

    private void render(boolean reset) {
        page.removeAll();
        Set<String> done = progress.current().lessons();
        if (course == null) {
            page.add(heading("Course library"));
            if (courses.isEmpty()) page.add(body("No courses available yet."));
            for (Course item : courses) page.add(overview(item, done, true));
        } else {
            JButton home = button("courses.library", "‹  Library", this::library);
            if (lesson == null) {
                page.add(home);
                page.add(overview(course, done, false));
                modules();
            } else {
                page.add(pair(home, button("courses.modules", "‹  " + course.title(),
                        () -> openCourse(course.id()))));
                viewer(done.contains(lesson.id()));
            }
        }
        if (reset) scroll.getViewport().setViewPosition(new Point());
        page.revalidate();
        page.repaint();
    }

    private JPanel overview(Course item, Set<String> done, boolean library) {
        List<Lesson> lessons = item.lessons();
        int count = (int) lessons.stream().filter(entry -> done.contains(entry.id())).count();
        int percent = ProgressService.percent(count, lessons.size());
        JPanel card = card();
        card.add(accent(item.difficulty() + "   ·   " + item.minutes() + " min   ·   "
                + item.modules().size() + " modules"));
        card.add(heading(item.title()));
        card.add(body(item.description()));
        JProgressBar bar = new JProgressBar(0, 100);
        bar.setValue(percent);
        bar.setPreferredSize(new Dimension(100, 8));
        bar.setForeground(new Color(percent == 100 ? 0x16A34A : 0x3B82F6));
        bar.getAccessibleContext().setAccessibleName(item.title() + " completion");
        card.add(bar);
        card.add(body(count + " of " + lessons.size() + " lessons complete   ·   " + percent + "%"));
        if (library) {
            card.add(primary("course." + item.id(), "View course  ›", () -> openCourse(item.id())));
        } else if (!lessons.isEmpty()) {
            Lesson next = lessons.stream().filter(entry -> !path.cleared(entry.id()))
                    .findFirst().orElse(lessons.getFirst());
            String label = count == 0 ? "Start course" : path.cleared(next.id()) ? "Review course" : "Continue";
            card.add(pair(primary("course.start", label, () -> openLesson(next.id())), quizButton()));
        }
        return card;
    }

    private void modules() {
        int index = 0;
        for (CourseModule module : course.modules()) {
            JPanel card = card();
            card.add(accent("Module " + ++index));
            card.add(heading(module.title()));
            for (Lesson entry : module.lessons()) {
                boolean locked = !path.unlocked(entry.id());
                String state = locked ? "Locked   ·   " : path.cleared(entry.id()) ? "✓   " : "›   ";
                JButton row = button("lesson." + entry.id(), state + entry.title(), () -> openLesson(entry.id()));
                row.setEnabled(!locked);
                if (locked) {
                    Lesson first = path.blocker(entry.id());
                    row.setToolTipText("First finish " + first.title() + ": " + path.remaining(first.id()));
                }
                row.setHorizontalAlignment(SwingConstants.LEADING);
                card.add(row);
                if (!locked && !path.cleared(entry.id())) card.add(body("Next: " + path.remaining(entry.id())));
            }
            page.add(card);
        }
    }

    private void viewer(boolean complete) {
        List<Lesson> lessons = course.lessons();
        int index = lessons.indexOf(lesson);
        JPanel intro = card();
        if (notice != null && !path.cleared(lesson.id())) intro.add(body(notice));
        intro.add(accent("Lesson " + (index + 1) + " of " + lessons.size() + (complete ? "   ·   ✓ Completed" : "")));
        intro.add(heading(lesson.title()));
        intro.add(accent(path.cleared(lesson.id()) ? "Checkpoint passed" : "Checkpoint"));
        if (!path.cleared(lesson.id())) intro.add(body(path.remaining(lesson.id())));
        intro.add(accent("Objective"));
        intro.add(body(lesson.objective()));
        intro.add(body(lesson.explanation()));
        var topic = topics.get(lesson.id());
        if (topic != null) {
            intro.add(accent(topic.name()));
            if (!topic.meaning().equals(lesson.objective())) intro.add(body(topic.meaning()));
            intro.add(body(topic.story()));
        }
        page.add(intro);
        int number = 0;
        for (Example example : lesson.examples()) {
            JPanel sample = card();
            sample.add(accent("Example " + ++number));
            sample.add(new CommandPane(example.command(), fontSize));
            JButton copy = button("lesson.copy." + (number - 1), "Copy example");
            copy.addActionListener(event -> copyCommand(copy, example.command()));
            sample.add(copy);
            sample.add(body(example.explanation()));
            page.add(sample);
        }
        JPanel notes = card();
        notes.add(accent("Common mistake"));
        notes.add(body(lesson.mistake()));
        notes.add(accent("Tip"));
        notes.add(body(lesson.tip()));
        page.add(notes);

        JPanel exercise = card();
        exercise.add(accent("Try it yourself"));
        exercise.add(body(lesson.practice()));
        int labNumber = 0;
        for (String id : labIds.getOrDefault(lesson.id(), List.of())) {
            String label = ++labNumber == 1 ? "Open practice" : "Exercise " + labNumber;
            if (id.startsWith("project-")) label = "Start project";
            if (id.startsWith("visual-")) label = "Visual learning lab";
            if (progress.current().exercises().contains(id)) label += "   ✓";
            exercise.add(primary(labNumber == 1 ? "lesson.practice" : "lesson.practice." + labNumber,
                    label, () -> practice.accept(id)));
        }
        if (labNumber == 0) exercise.add(body("No interactive lab installed. Try the self-check below."));
        page.add(exercise);

        JPanel check = card();
        check.add(accent("Quick check"));
        check.add(body(lesson.check()));
        JTextArea answer = body(lesson.answer());
        answer.setName("lesson.answer");
        answer.setVisible(revealed);
        JButton reveal = button("lesson.reveal", revealLabel());
        reveal.addActionListener(event -> {
            revealed = !revealed;
            reveal.setText(revealLabel());
            answer.setVisible(revealed);
            page.revalidate();
            if (revealed) SwingUtilities.invokeLater(() ->
                    answer.scrollRectToVisible(new Rectangle(answer.getSize())));
        });
        check.add(reveal);
        check.add(answer);
        if (topic != null) {
            var quiz = button("lesson.review", path.passed(lesson.id())
                    ? "Topic quiz passed  ✓  ·  Retry" : "Take topic quiz", () -> review.accept(lesson.id()));
            quiz.setEnabled(path.topicReady(lesson.id()));
            check.add(quiz);
            if (!quiz.isEnabled()) check.add(body("Mark this lesson complete and finish its exercises to unlock the quiz."));
        }
        page.add(check);

        JButton mark = primary("lesson.complete", complete ? "✓ Completed" : "Mark complete", () -> {
            progress.completeLesson(lesson.id());
            changed.run();
            refresh();
        });
        mark.setEnabled(!complete);
        page.add(mark);
        JButton previous = button("lesson.previous", "‹  Previous", () -> openLesson(lessons.get(index - 1).id()));
        previous.setEnabled(index > 0);
        JButton next = index + 1 < lessons.size()
                ? button("lesson.next", "Next lesson  ›", () -> openLesson(lessons.get(index + 1).id()))
                : quizButton();
        if (!path.cleared(lesson.id())) {
            page.add(body("To continue: " + path.remaining(lesson.id())));
            if (index + 1 < lessons.size()) next.setEnabled(false);
        }
        page.add(pair(previous, next));
    }

    private String revealLabel() {
        return revealed ? "Hide answer" : "Reveal answer";
    }

    private void copyCommand(JButton button, String command) {
        try {
            getToolkit().getSystemClipboard().setContents(new StringSelection(command), null);
            button.setText("Copied!");
        } catch (IllegalStateException | SecurityException | HeadlessException ex) {
            button.setText("Clipboard unavailable");
        }
        Timer reset = new Timer(1600, event -> button.setText("Copy command"));
        reset.setRepeats(false);
        reset.start();
    }

    private JButton quizButton() {
        boolean ready = path.foundationReady(course.id());
        var action = button("course.quiz", ready ? "Foundation quiz" : "Foundation quiz locked", () -> quiz.accept(course.id()));
        action.setEnabled(ready);
        if (!ready) action.setToolTipText("Complete all foundation lessons, exercises and topic quizzes first.");
        return action;
    }

    private JPanel card() {
        JPanel panel = new CardPanel(new ReadingPage.Stack(10));
        panel.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        return panel;
    }

    private JPanel pair(JButton left, JButton right) {
        JPanel panel = new JPanel(new ReadingPage.Pair());
        panel.setOpaque(false);
        panel.add(left);
        panel.add(right);
        return panel;
    }

    private JTextArea body(String value) {
        JTextArea text = new JTextArea();
        ((javax.swing.text.DefaultCaret) text.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        text.setText(value);
        text.setFont(UIManager.getFont("Label.font").deriveFont((float) fontSize));
        text.setForeground(UIManager.getColor("Label.foreground"));
        text.setEditable(false);
        text.setOpaque(false);
        text.setBorder(null);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        return text;
    }

    private JTextArea heading(String value) {
        JTextArea text = body(value);
        text.setFont(text.getFont().deriveFont(Font.BOLD, fontSize + 5f));
        return text;
    }

    private JTextArea accent(String value) {
        JTextArea text = body(value);
        text.setFont(text.getFont().deriveFont(Font.BOLD));
        text.setForeground(new Color(FlatLaf.isLafDark() ? 0x93C5FD : 0x1D4ED8));
        return text;
    }

    private JButton button(String id, String label, Runnable action) {
        JButton button = button(id, label);
        button.addActionListener(event -> action.run());
        return button;
    }

    private JButton button(String id, String label) {
        JButton button = new JButton(label);
        button.setName(id);
        button.setToolTipText(label);
        button.setFont(button.getFont().deriveFont((float) fontSize));
        button.putClientProperty("FlatLaf.style", "margin: 6,10,6,10");
        return button;
    }

    private JButton primary(String id, String label, Runnable action) {
        JButton button = button(id, label, action);
        button.putClientProperty("FlatLaf.style", "margin: 7,10,7,10; background: #2563EB; foreground: #FFFFFF;"
                + " focusedBackground: #1D4ED8; hoverBackground: #1D4ED8; pressedBackground: #1E40AF");
        return button;
    }
}
