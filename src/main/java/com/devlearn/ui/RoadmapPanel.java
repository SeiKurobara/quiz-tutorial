package com.devlearn.ui;

import com.devlearn.curriculum.Assessment;
import com.devlearn.mastery.LearningPath;
import com.devlearn.model.*;
import com.devlearn.service.ProgressService;
import com.devlearn.service.roadmap.Roadmap;
import com.devlearn.ui.learning.ReadingPage;
import com.formdev.flatlaf.FlatLaf;
import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

final class RoadmapPanel extends JPanel {
    private final List<Course> courses;
    private final List<Assessment> assessments;
    private final Consumer<String> open;
    private final Consumer<Assessment> review;
    private final JComboBox<String> subjects = new JComboBox<>(), modules = new JComboBox<>();
    private final RoadmapCanvas tree = new RoadmapCanvas();
    private final JScrollPane scroll = new JScrollPane(tree);
    private final JLabel summary = new JLabel();
    private final JButton recommendations;
    private final JToggleButton list = new JToggleButton("List");
    private final Map<String, String> membership = new HashMap<>();
    private final Map<String, Point> positions = new HashMap<>();
    private final JButton smaller, larger;
    private LearningPath path;
    private UserProgress progress;
    private AppSettings.Appearance appearance;
    private int size;
    private double zoom = 1;
    private boolean updating;
    private boolean fit;
    private String view;

    RoadmapPanel(List<Course> courses, List<Assessment> assessments, Consumer<String> open, Consumer<Assessment> review) {
        super(new BorderLayout(0, 8));
        this.courses = courses;
        this.assessments = assessments;
        this.open = open;
        this.review = review;
        for (var course : courses) {
            subjects.addItem(course.title());
            for (var module : course.modules())
                module.lessons().forEach(l -> membership.put(l.id(), Roadmap.moduleId(module)));
        }
        subjects.setName("map.subject");
        modules.setName("map.module");
        subjects.getAccessibleContext().setAccessibleName("Subject");
        modules.getAccessibleContext().setAccessibleName("Module or overview");
        subjects.addActionListener(e -> { if (!updating && subjects.getSelectedIndex() >= 0) showSubject(course().id()); });
        modules.addActionListener(e -> { if (!updating) render(); });
        var selectors = new JPanel(new GridLayout(1, 2, 8, 0));
        selectors.add(subjects);
        selectors.add(modules);
        var tools = new JPanel(new GridLayout(1, 0, 6, 0));
        smaller = button("out", "Zoom −", () -> scale(zoom - .15));
        larger = button("in", "Zoom +", () -> scale(zoom + .15));
        tools.add(smaller);
        tools.add(larger);
        var fitButton = button("fit", "Fit width", () -> {
            list.setSelected(false);
            fit = true;
            zoom = 1;
            render();
            scroll.getViewport().setViewPosition(new Point());
        });
        fitButton.setToolTipText("Keep titles readable and follow prerequisites from top to bottom.");
        tools.add(fitButton);
        tools.add(button("reset", "Reset", () -> {
            list.setSelected(false);
            fit = false;
            zoom = 1;
            render();
            scroll.getViewport().setViewPosition(new Point());
        }));
        list.setName("map.list");
        list.addActionListener(e -> { fit = false; render(); });
        tools.add(list);
        var header = new JPanel(new BorderLayout(0, 8));
        header.add(selectors, BorderLayout.NORTH);
        header.add(tools);
        recommendations = button("recommendations", "Recommended study", () ->
                preview(course().title(), "Suggested background only. You can start without completing these topics.", List.of(), advice()));
        header.add(com.devlearn.ui.learning.LearningLayout.actions(summary, recommendations), BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        add(scroll);
        scroll.getHorizontalScrollBar().setUnitIncrement(42);
        scroll.getVerticalScrollBar().setUnitIncrement(28);
        scroll.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                if (list.isSelected() || fit) render();
            }
        });
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) render();
        });
        var footer = new JLabel("Arrow keys move  ·  Space opens  ·  ◇ Optional review");
        footer.setToolTipText(footer.getText());
        add(footer, BorderLayout.SOUTH);
    }

    private JButton button(String id, String label, Runnable action) {
        var button = new JButton(label);
        button.setName("map." + id);
        button.addActionListener(e -> action.run());
        return button;
    }

    private Course course() { return courses.get(subjects.getSelectedIndex()); }

    void showSubject(String id) {
        updating = true;
        for (int i = 0; i < courses.size(); i++) if (courses.get(i).id().equals(id)) subjects.setSelectedIndex(i);
        modules.removeAllItems();
        modules.addItem("All modules");
        course().modules().forEach(m -> modules.addItem(m.title()));
        updating = false;
        render();
    }

    void refresh(LearningPath path, UserProgress progress, int size, AppSettings.Appearance appearance) {
        this.path = path;
        this.progress = progress;
        this.size = size;
        this.appearance = appearance;
        updating = true;
        int selected = subjects.getSelectedIndex();
        subjects.removeAllItems();
        for (var subject : courses) {
            int cleared = (int) subject.lessons().stream().filter(l -> path.cleared(l.id())).count();
            subjects.addItem(subject.title() + "  ·  " + ProgressService.percent(cleared, subject.lessons().size()) + "%");
        }
        subjects.setSelectedIndex(selected);
        updating = false;
        if (modules.getItemCount() == 0) showSubject(course().id());
        else if (isShowing()) render();
    }

    private List<String> advice() {
        int index = modules.getSelectedIndex() - 1;
        var lessons = index < 0 ? course().lessons() : course().modules().get(index).lessons();
        return lessons.stream().flatMap(l -> path.roadmap().recommended(l.id()).stream()).distinct().toList();
    }

    private void scale(double value) {
        String anchor = tree.centerNode();
        fit = false;
        zoom = Math.clamp(value, minimumZoom(), 1.6);
        render();
        tree.reveal(anchor);
    }

    private double minimumZoom() {
        return Math.max(.65, 12.0 / size);
    }

    private void render() {
        if (path == null) return;
        if (view != null) positions.put(view, scroll.getViewport().getViewPosition());
        var course = course();
        int index = modules.getSelectedIndex() - 1;
        view = course.id() + "/" + index + "/" + (list.isSelected() ? "list" : fit ? "fit" : "tree");
        var graph = path.roadmap();
        recommendations.setVisible(!advice().isEmpty());
        var nodes = new ArrayList<RoadmapCanvas.Node>();
        int available = 0;
        for (var module : course.modules()) {
            if (module.lessons().stream().anyMatch(l -> path.unlocked(l.id()))) available++;
        }
        int done = (int) course.lessons().stream().filter(l -> path.cleared(l.id())).count();
        summary.setText(ProgressService.percent(done, course.lessons().size()) + "% complete   ·   Modules: "
                + available + " open, " + (course.modules().size() - available) + " locked");
        if (index < 0) {
            for (var module : course.modules()) {
                String key = Roadmap.moduleId(module);
                var ids = module.lessons().stream().map(Lesson::id).toList();
                var parents = ids.stream().flatMap(id -> graph.required(id).stream()).filter(id -> !ids.contains(id)).distinct().toList();
                var edges = parents.stream().map(membership::get).distinct().toList();
                boolean locked = ids.stream().noneMatch(path::unlocked);
                long finished = ids.stream().filter(path::cleared).count();
                String state = state(locked, finished == ids.size(), ids.stream().anyMatch(id -> path.checkpoint(id).started()));
                String label = state + " · " + finished + "/" + ids.size();
                label += ids.stream().allMatch(graph::optional) ? " · ◇ Optional" : " · Core";
                var advice = ids.stream().flatMap(id -> graph.recommended(id).stream()).distinct().toList();
                String help = module.title() + "\n" + label + "\n" + requirements(parents, advice);
                nodes.add(new RoadmapCanvas.Node(key, module.title(), label, help, edges, color(state), () -> {
                    if (locked) preview(module.title(), module.lessons().getFirst().objective(), parents, advice);
                    else modules.setSelectedIndex(course.modules().indexOf(module) + 1);
                }));
            }
        } else {
            var module = course.modules().get(index);
            for (var lesson : module.lessons()) {
                String id = lesson.id();
                var cp = path.checkpoint(id);
                String state = state(!path.unlocked(id), path.cleared(id), cp.started());
                String label = state + " · " + cp.done() + "/" + cp.total() + (graph.optional(id) ? " · ◇ Optional" : " · Core");
                String help = lesson.title() + "\n" + label + "\n" + path.remaining(id) + "\n"
                        + requirements(graph.required(id), graph.recommended(id));
                nodes.add(new RoadmapCanvas.Node(id, lesson.title(), label, help, graph.required(id), color(state), () -> visit(id)));
            }
        }
        // Module reviews are real optional branches with the same gates as Quizzes.
        for (var assessment : assessments) {
            if (!assessment.id().startsWith("module:") || !assessment.quiz().courseId().equals(course.id())) continue;
            if (index >= 0 && !assessment.id().equals(Roadmap.moduleId(course.modules().get(index)))) continue;
            boolean ready = assessment.required().stream().allMatch(id -> path.unlocked(id) && path.cleared(id));
            boolean passed = progress.attempts().stream().anyMatch(a -> a.courseId().equals(assessment.id()) && a.percent() >= assessment.pass());
            String state = state(!ready, passed, false);
            var edges = index < 0 ? List.of(assessment.id()) : assessment.required().stream()
                    .filter(id -> assessment.required().stream().noneMatch(other -> graph.required(other).contains(id))).toList();
            String title = "◇ Optional review" + (index < 0 ? " · " + assessment.quiz().title() : "");
            nodes.add(new RoadmapCanvas.Node("review:" + assessment.id(), title, state + " · " + assessment.pass() + "%",
                    assessment.quiz().title() + "\nFinish all module checkpoints first.", edges, color(state), () -> {
                if (ready) review.accept(assessment);
                else preview(assessment.quiz().title(), "Optional review · pass at " + assessment.pass() + "%", assessment.required(), List.of());
            }));
        }
        var viewport = scroll.getViewport();
        int width = viewport.getWidth();
        if (!scroll.getVerticalScrollBar().isVisible()) width -= scroll.getVerticalScrollBar().getPreferredSize().width;
        tree.render(nodes, list.isSelected(), zoom, size, width, fit);
        viewport.setViewSize(tree.getPreferredSize());
        viewport.setViewPosition(positions.getOrDefault(view, new Point()));
        Availability.set(smaller, !list.isSelected() && zoom > minimumZoom(), list.isSelected() ? "Switch to tree view to zoom." : "Minimum readable scale.");
        Availability.set(larger, !list.isSelected() && zoom < 1.6, list.isSelected() ? "Switch to tree view to zoom." : "Maximum zoom reached.");
    }

    private String state(boolean locked, boolean complete, boolean started) {
        return locked ? "⊘ Locked" : complete ? "✓ Completed" : started ? "◐ In progress" : "● Available";
    }

    private Color color(String state) {
        if (appearance.contrast() || state.contains("Locked")) return UIManager.getColor("Button.foreground");
        boolean dark = FlatLaf.isLafDark();
        if (state.contains("Completed")) return new Color(dark ? 0x75EBC2 : 0x006041);
        if (state.contains("progress")) return new Color(dark ? 0xFFCD85 : 0x853600);
        return CourseBanner.accent(appearance.themes() ? course().id() : "");
    }

    private void visit(String id) {
        if (path.unlocked(id)) open.accept(id);
        else {
            var graph = path.roadmap();
            var lesson = graph.lesson(id);
            preview(lesson.title(), lesson.objective(), graph.required(id), graph.recommended(id));
        }
    }

    private String requirements(List<String> parents, List<String> advice) {
        return "Required: " + (parents.isEmpty() ? "None" : parents.stream()
                .map(id -> (path.cleared(id) ? "✓ " : "Missing: ") + path.roadmap().lesson(id).title())
                .collect(Collectors.joining(" · "))) + (advice.isEmpty() ? "" : "\nRecommended only: " +
                advice.stream().map(id -> path.roadmap().lesson(id).title()).collect(Collectors.joining(", ")));
    }

    private void preview(String title, String objective, List<String> parents, List<String> advice) {
        var dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Prerequisite preview", Dialog.ModalityType.APPLICATION_MODAL);
        var page = new ReadingPage();
        page.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        var text = new JTextArea(title + "\n\n" + objective + "\n\n" + requirements(parents, advice));
        text.setName("map.preview");
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setOpaque(false);
        page.add(text);
        var actions = new JPanel(new GridLayout(0, 1, 0, 4));
        actions.setBorder(BorderFactory.createEmptyBorder(4, 12, 12, 12));
        var missing = parents.stream().filter(id -> !path.cleared(id)).toList();
        if (!missing.isEmpty()) {
            String id = missing.getFirst();
            var next = path.unlocked(id) ? path.roadmap().lesson(id) : path.blocker(id);
            text.append("\n\nNext: " + path.remaining(next.id()));
            actions.add(button("continue", "Go to " + next.title(), () -> { dialog.dispose(); visit(next.id()); }));
        }
        for (String id : missing.stream().skip(1).toList()) {
            if (path.unlocked(id)) {
                page.add(button("required." + id, "Required · " + path.roadmap().lesson(id).title(),
                        () -> { dialog.dispose(); visit(id); }));
            }
        }
        for (String id : advice) page.add(button("advice." + id, "Recommended · " + owner(id) + " · " + path.roadmap().lesson(id).title(),
                () -> { dialog.dispose(); visit(id); }));
        text.setCaretPosition(0);
        actions.add(button("close", "Back to roadmap", dialog::dispose));
        dialog.add(actions, BorderLayout.SOUTH);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.add(new JScrollPane(page));
        dialog.setSize(570, 380);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private String owner(String id) {
        return courses.stream().filter(c -> c.lessons().contains(path.roadmap().lesson(id)))
                .findFirst().orElseThrow().title();
    }
}
