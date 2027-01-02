package com.devlearn.ui;

import com.devlearn.model.Course;
import com.devlearn.curriculum.Topic;
import com.devlearn.curriculum.EnglishResearch.Track;
import com.devlearn.mastery.LearningPath;
import com.devlearn.mastery.EnglishDiagnostic;
import com.devlearn.mastery.EnglishSkillLab;
import java.util.Map;
import com.devlearn.model.CourseModule;
import com.devlearn.model.Example;
import com.devlearn.model.Lesson;
import com.devlearn.service.ProgressService;
import com.devlearn.ui.learning.LearningLayout;
import static com.devlearn.ui.learning.LearningLayout.*;
import com.devlearn.ui.learning.CommandPane;
import com.devlearn.ui.learning.ReadingPage;
import com.devlearn.model.AppSettings.Appearance;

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
    private Consumer<String> roadmap;
    private GitLab gitLab;
    private LinuxLab linuxLab;
    private DockerLab dockerLab;
    private com.devlearn.curriculum.EnglishResearch english;
    private final Map<String, MessageWorkshop> workshops = new java.util.HashMap<>();
    private EnglishSkillLab skillLab = new EnglishSkillLab();
    private EnglishAudioDialog.Session audio = new EnglishAudioDialog.Session();
    private final Map<Track, EnglishPracticeDialog.Session> tracks = new java.util.EnumMap<>(Track.class);
    void resetDraft() {
        workshops.values().forEach(MessageWorkshop::clearDraft);
        workshops.clear();
        skillLab = new EnglishSkillLab();
        audio = new EnglishAudioDialog.Session();
        tracks.values().forEach(EnglishPracticeDialog.Session::clear);
    }
    void connectEnglish(com.devlearn.curriculum.EnglishResearch registry) { english = registry; }
    void connectDocker(DockerLab lab) { dockerLab=lab; }

    void connectLinux(LinuxLab lab) { linuxLab=lab; }

    void connectGit(GitLab lab) { gitLab = lab; }

    void connectRoadmap(Consumer<String> open) {
        roadmap = open;
        refresh();
    }
    private Appearance appearance = Appearance.defaults();
    private final JPanel tracker = new JPanel(new BorderLayout(0, 6));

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
        setOpaque(false);
        this.fontSize = fontSize;
        scroll.setName("courses.scroll");
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        tracker.setOpaque(false);
        tracker.setBorder(BorderFactory.createEmptyBorder(0, 2, 12, 12));
        add(tracker, BorderLayout.NORTH);
        add(scroll);
        library();
    }

    @Override public void doLayout() {
        CourseBanner.fitHeader(tracker);
        super.doLayout();
    }

    public void library() {
        course = null;
        lesson = null;
        render(true);
    }

    String subject() { return course == null ? null : course.id(); }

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

    public void updateAppearance(int size, Appearance options) {
        appearance = options;
        fontSize = size;
        refresh();
    }

    private void render(boolean reset) {
        if (getRootPane() != null) getRootPane().repaint();
        page.removeAll();
        page.setColumnWidth(lesson == null ? Integer.MAX_VALUE : 900);
        tracker.removeAll();
        tracker.setVisible(lesson != null);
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
        card.add(new CourseBanner(item.id(), item.title(), item.difficulty() + "   ·   " + item.minutes() + " min   ·   "
                + item.modules().size() + " modules", appearance));
        card.add(body(item.description()));
        JProgressBar bar = new JProgressBar(0, 100);
        bar.setValue(percent);
        bar.setPreferredSize(new Dimension(100, 8));
        bar.setForeground(CourseBanner.accent(appearance.themes() ? item.id() : ""));
        bar.getAccessibleContext().setAccessibleName(item.title() + " completion");
        card.add(bar);
        card.add(body(count + " of " + lessons.size() + " lessons complete   ·   " + percent + "%"));
        if (library) {
            var view = primary("course." + item.id(), "View course  ›", () -> openCourse(item.id()));
            if (appearance.themes()) CourseBanner.primary(view, item.id());
            card.add(view);
        } else if (!lessons.isEmpty()) {
            Lesson next = lessons.stream().filter(entry -> path.unlocked(entry.id()) &&
                            !path.cleared(entry.id()) && !path.roadmap().optional(entry.id()))
                    .findFirst().orElse(lessons.getFirst());
            String label = count == 0 ? "Start course" : path.cleared(next.id()) ? "Review course" : "Continue";
            var module = item.modules().stream().filter(m -> m.lessons().contains(next)).findFirst().orElseThrow();
            card.add(body(path.cleared(next.id()) ? "Core checkpoints complete" :
                    module.title() + "  /  " + next.title() + "\nAvailable · " + path.remaining(next.id())));
            card.add(pair(primary("course.start", label, () -> openLesson(next.id())), quizButton()));
        }
        if (roadmap != null) card.add(button("course.map." + item.id(), "View roadmap", () -> roadmap.accept(item.id())));
        if (!library && item.id().equals("english") && english != null) {
            card.add(button("course.skillLab", "Practise unlocked English skills", () -> {
                skillLab.refresh(item, english, topics, path);
                new EnglishLabDialog(SwingUtilities.getWindowAncestor(this), skillLab, fontSize,
                        this::openLesson).setVisible(true);
            }));
            if (lessons.stream().anyMatch(l -> l.id().equals("english-count")) && path.unlocked("english-count")) {
                card.add(button("course.audio", "Listen and speak · Numbers 1–5", () ->
                        new EnglishAudioDialog(SwingUtilities.getWindowAncestor(this), audio, fontSize,
                                EnglishAudioDialog::playClip).setVisible(true)));
            }
            for (var track : Track.values()) {
                card.add(button("course." + track.id, track.title + " · Workplace practice", () ->
                        new EnglishPracticeDialog(SwingUtilities.getWindowAncestor(this), english, path,
                                tracks.computeIfAbsent(track, EnglishPracticeDialog.Session::new),
                                fontSize, this::openLesson).setVisible(true)));
            }
            var results = progress.current().englishDiagnostic();
            card.add(button("course.diagnostic", results.isEmpty() ? "Try the optional starter check" : "Retake starter check", () -> {
                new EnglishCheck(SwingUtilities.getWindowAncestor(this), item, english, path, progress,
                        fontSize, this::openLesson).setVisible(true);
                refresh();
            }));
            if (!results.isEmpty()) {
                EnglishDiagnostic.recommend(item, results, path).ifPresent(advice -> {
                    card.add(body(advice.reason()));
                    card.add(button("course.recommendation", "Open " + advice.next().title(),
                            () -> openLesson(advice.next().id())));
                });
                var report = body(EnglishDiagnostic.report(item, english, results));
                report.setVisible(false);
                var toggle = button("course.report", "Show starter results");
                toggle.addActionListener(e -> {
                    report.setVisible(!report.isVisible());
                    toggle.setText(report.isVisible() ? "Hide starter results" : "Show starter results");
                    page.revalidate();
                });
                card.add(toggle);
                card.add(report);
            }
        }
        if (!library && gitLab != null && item.id().equals("git"))
            card.add(button("course.gitLab", "Open Git Visual Lab", () -> gitLab.open(this)));
        if (!library && linuxLab != null && item.id().equals("linux"))
            card.add(button("course.linuxLab","Open Linux Visual Lab",() -> linuxLab.open(this)));
        if (!library && dockerLab != null && item.id().equals("docker"))
            card.add(button("course.dockerLab","Open Docker Visual Lab",() -> dockerLab.open(this)));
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
                if (path.roadmap().optional(entry.id())) state += "◇ Optional · ";
                JButton row = button("lesson." + entry.id(), state + entry.title(), () -> openLesson(entry.id()));
                if (locked) {
                    Lesson first = path.blocker(entry.id());
                    Availability.set(row, false, "First finish " + first.title() + ": " + path.remaining(first.id()));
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
        intro.add(accent("Learning objective"));
        intro.add(body(lesson.objective()));
        intro.add(accent("How it works"));
        intro.add(body(lesson.explanation()));
        if (gitLab != null && course.id().equals("git"))
            intro.add(button("lesson.gitLab", "Open Git Visual Lab", () -> gitLab.open(this)));
        if (linuxLab != null && course.id().equals("linux"))
            intro.add(button("lesson.linuxLab","Open Linux Visual Lab",() -> linuxLab.open(this)));
        if (dockerLab != null && course.id().equals("docker"))
            intro.add(button("lesson.dockerLab","Open Docker Visual Lab",() -> dockerLab.open(this)));
        for (var scenario : com.devlearn.visual.TransformerTrace.values()) {
            if (!scenario.lessonId.equals(lesson.id())) continue;
            intro.add(primary("lesson.trace", "Explore " + scenario.title() + "  ›", () -> {
                var dialog = new JDialog(SwingUtilities.getWindowAncestor(this), scenario.title(), Dialog.ModalityType.APPLICATION_MODAL);
                dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
                Availability.install(dialog.getRootPane());
                dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                        JComponent.WHEN_IN_FOCUSED_WINDOW);
                dialog.setContentPane(new TraceLab(scenario, appearance.reducedMotion()));
                dialog.setMinimumSize(new Dimension(680, 440));
                dialog.setSize(790, 570);
                dialog.setLocationRelativeTo(this);
                dialog.setVisible(true);
            }));
        }
        var topic = topics.get(lesson.id());
        if (topic != null) {
            intro.add(accent(topic.name()));
            if (!topic.meaning().equals(lesson.objective())) intro.add(body(topic.meaning()));
            intro.add(body(topic.story()));
        }
        page.add(intro);
        var activity = CountActivities.forLesson(lesson.id());
        if (activity != null) {
            var explore = card();
            explore.add(accent(activity.title()));
            explore.add(body("Use the arrow keys to change each count. " + activity.instruction()));
            explore.add(new CountExplorer(fontSize, activity));
            page.add(explore);
        }
        if (java.util.Set.of("math-parts", "math-equivalent", "math-decimals", "math-percent").contains(lesson.id())) {
            var explore = card();
            explore.add(accent("Explore a fraction"));
            explore.add(body("Use the arrow keys to change each count. Compare 1/2 with 2/4. What stays the same?"));
            explore.add(new FractionStrip(fontSize));
            page.add(explore);
        }
        if (lesson.id().equals("math-compare") || lesson.id().equals("math-order")) {
            var explore = card();
            explore.add(accent("Compare on one number line"));
            explore.add(body("Use Up and Down to change the top and bottom numbers. "
                    + "Try A = 2/4 and B = 1/2. Where do their points meet?"));
            explore.add(new FractionLine(fontSize, lesson.id().equals("math-order")));
            page.add(explore);
        }
        if (lesson.id().equals("math-integers") || lesson.id().equals("math-add-integers")) {
            boolean addition = lesson.id().equals("math-add-integers");
            var explore = card();
            explore.add(accent(addition ? "Move along the number line" : "Reflect across zero"));
            explore.add(body("Use the arrow keys to adjust each slider. " + (addition
                    ? "The open circle marks the start. Predict where the filled dot will land."
                    : "The open circle shows your position and the filled dot its opposite. Try zero.")));
            explore.add(new IntegerLine(fontSize, addition));
            page.add(explore);
        }
        page.add(heading("Worked examples"));
        int number = 0;
        for (Example example : lesson.examples()) {
            JPanel sample = section(new ReadingPage.Stack(SM), MD);
            JButton copy = button("lesson.copy." + number, "Copy example");
            copy.putClientProperty("FlatLaf.style", "margin: 3,10,3,10");
            copy.addActionListener(event -> copyCommand(copy, example.command()));
            sample.add(actions(accent("Example " + ++number), copy));
            sample.add(course.id().equals("math") ? accent(example.command()) : new CommandPane(example.command(), fontSize));
            sample.add(body(example.explanation()));
            page.add(sample);
        }
        JPanel notes = card();
        notes.add(accent("Common mistake"));
        notes.add(body(lesson.mistake()));
        notes.add(accent("Tip"));
        notes.add(body(lesson.tip()));
        if (english != null && english.lessons().containsKey(lesson.id())) {
            var alignment = english.lessons().get(lesson.id());
            notes.add(accent(alignment.level() + " · " + alignment.skill()));
            notes.add(body(alignment.descriptor()));
            var sources = card();
            sources.add(body("Reviewed " + english.reviewed() + " · Select a link to copy it."));
            for (var ref : english.references(lesson.id())) {
                var entry = body(ref.kind() + " · " + ref.citation() + "\n" + ref.finding() + "\n" + ref.url());
                entry.setName("lesson.source." + ref.id());
                sources.add(entry);
            }
            sources.setVisible(false);
            var toggle = button("lesson.sources", "Show sources");
            toggle.addActionListener(e -> {
                sources.setVisible(!sources.isVisible());
                toggle.setText(sources.isVisible() ? "Hide sources" : "Show sources");
                page.revalidate();
                page.repaint();
            });
            notes.add(toggle);
            notes.add(sources);
        }
        if (course.id().equals("math") && topic != null) {
            notes.add(accent("Source · OpenStax, Prealgebra 2e"));
            notes.add(body(topic.source()));
            if (lesson.id().equals("math-change"))
                notes.add(body("https://openstax.org/books/prealgebra-2e/pages/1-2-add-whole-numbers"));
        }
        page.add(notes);
        if (english != null && english.workshops().containsKey(lesson.id())) {
            var workshop = workshops.computeIfAbsent(lesson.id(), id -> new MessageWorkshop(english.workshops().get(id)));
            workshop.resizeText(fontSize);
            var writing = card();
            writing.add(accent("Writing workshop · Optional"));
            writing.add(workshop);
            page.add(writing);
        }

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
            String reason = prerequisite();
            Availability.set(quiz, path.topicReady(lesson.id()), reason);
            check.add(quiz);
            if (!quiz.isEnabled()) check.add(body(reason));
        }
        page.add(check);

        JButton mark = primary("lesson.complete", complete ? "✓ Completed" : "Mark complete", () -> {
            progress.completeLesson(lesson.id());
            changed.run();
            refresh();
        });
        Availability.set(mark, !complete, "You already marked this lesson complete.");
        page.add(mark);
        checkpoint(complete, index, mark);
        var earlier = lessons.subList(0, index).reversed().stream().filter(l -> path.unlocked(l.id())).findFirst();
        JButton previous = button("lesson.previous", "‹  Previous", () -> earlier.ifPresent(l -> openLesson(l.id())));
        Availability.set(previous, earlier.isPresent(), "This is the first available lesson in the course.");
        var following = lessons.subList(index + 1, lessons.size()).stream()
                .filter(l -> path.roadmap().optional(l.id()) == path.roadmap().optional(lesson.id())
                        && path.unlocked(l.id())).findFirst();
        JButton next = following.isPresent() || index + 1 < lessons.size()
                ? button("lesson.next", "Next lesson  ›", () -> following.ifPresent(l -> openLesson(l.id())))
                : quizButton();
        if (!path.cleared(lesson.id())) {
            page.add(body("To continue: " + path.remaining(lesson.id())));
            if (index + 1 < lessons.size()) Availability.set(next, false, "To continue: " + path.remaining(lesson.id()));
        } else if (following.isEmpty() && index + 1 < lessons.size()) {
            next = button("lesson.next", "Back to course  ›", () -> openCourse(course.id()));
        }
        page.add(pair(previous, next));
    }

    private String prerequisite() {
        var actions = new java.util.ArrayList<String>();
        if (!progress.current().lessons().contains(lesson.id())) actions.add("mark the lesson complete");
        var ids = labIds.getOrDefault(lesson.id(), List.of());
        for (String id : ids) if (!progress.current().exercises().contains(id)) actions.add(activity(id, ids));
        return "To unlock the quiz: " + String.join(" · ", actions);
    }

    private String activity(String id, List<String> ids) {
        return id.startsWith("visual-") ? "finish the visual lab" : id.startsWith("project-") ? "finish the project"
                : "finish exercise " + (ids.indexOf(id) + 1);
    }

    private void checkpoint(boolean complete, int index, JButton mark) {
        var ids = labIds.getOrDefault(lesson.id(), List.of());
        var pending = ids.stream().filter(id -> !progress.current().exercises().contains(id)).toList();
        boolean quiz = topics.containsKey(lesson.id());
        int total = 1 + ids.size() + (quiz ? 1 : 0);
        int done = (complete ? 1 : 0) + ids.size() - pending.size() + (quiz && path.passed(lesson.id()) ? 1 : 0);
        String subtitle = "Lesson " + (index + 1) + " of " + course.lessons().size() + "   /   " + done + " of " + total + " tasks";
        tracker.add(new CourseBanner(course.id(), course.title(), subtitle, appearance), BorderLayout.NORTH);
        var bar = new JProgressBar(0, total);
        bar.setName("lesson.checkpoint");
        bar.getAccessibleContext().setAccessibleName(subtitle);
        bar.setForeground(CourseBanner.accent(appearance.themes() ? course.id() : ""));
        bar.setValue(done);
        bar.setPreferredSize(new Dimension(100, 6));
        var meter = new JPanel(new BorderLayout());
        meter.setOpaque(false);
        meter.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));
        var summary = body((complete ? "✓" : "○") + " Lesson   "
                + (ids.size() - pending.size()) + "/" + ids.size() + " activities"
                + (quiz ? (path.passed(lesson.id()) ? "   ✓ Quiz" : "   ○ Quiz 80%") : ""));
        meter.add(summary);
        meter.add(bar, BorderLayout.SOUTH);
        tracker.add(meter);
        if (!pending.isEmpty()) {
            String id = pending.getFirst();
            tracker.add(button("lesson.continue", "Next: " + activity(id, ids) + "  ›", () -> practice.accept(id)), BorderLayout.EAST);
        } else if (!complete) {
            tracker.add(button("lesson.continue", "Go to Mark complete  ›", () -> {
                mark.scrollRectToVisible(new Rectangle(mark.getSize()));
                mark.requestFocusInWindow();
            }), BorderLayout.EAST);
        } else if (quiz && !path.passed(lesson.id())) {
            tracker.add(button("lesson.continue", "Take topic quiz  ›", () -> review.accept(lesson.id())), BorderLayout.EAST);
        }
        tracker.revalidate();
        tracker.repaint();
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
        Timer reset = new Timer(1600, event -> button.setText("Copy example"));
        reset.setRepeats(false);
        reset.start();
    }

    private JButton quizButton() {
        boolean ready = path.foundationReady(course.id());
        var action = button("course.quiz", ready ? "Foundation quiz" : "Foundation quiz locked", () -> quiz.accept(course.id()));
        Availability.set(action, ready, path.foundationHelp(course.id()));
        return action;
    }

    private JPanel card() {
        return section(new ReadingPage.Stack(MD), LG);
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
        text.setFont(LearningLayout.heading(fontSize));
        return text;
    }

    private JTextArea accent(String value) {
        JTextArea text = body(value);
        text.setFont(text.getFont().deriveFont(Font.BOLD));
        text.setForeground(CourseBanner.accent(course != null && appearance.themes() ? course.id() : ""));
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
        CourseBanner.primary(button, course != null && appearance.themes() ? course.id() : "");
        return button;
    }
}
