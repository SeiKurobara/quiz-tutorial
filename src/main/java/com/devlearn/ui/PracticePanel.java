package com.devlearn.ui;

import com.devlearn.practice.PracticeService;
import com.devlearn.practice.PracticeService.Exercise;
import com.devlearn.practice.PracticeSession;
import com.devlearn.service.ProgressService;
import com.devlearn.repository.local.ExperimentHistory;
import com.devlearn.visual.LocalExperiment;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.function.Consumer;
import com.devlearn.mastery.LearningPath;
import static com.devlearn.ui.learning.LearningLayout.*;

public final class PracticePanel extends JPanel {
    private final PracticeService service;
    private final ProgressService progress;
    private final Runnable changed;
    private final JComboBox<Exercise> selector;
    private final JTextArea goal = new JTextArea(3, 20);
    private final JLabel meter = new JLabel();
    private final JSplitPane split = new JSplitPane();
    private final JPanel instructions = section(new BorderLayout(SM, SM), MD);
    private final JLabel terminalTitle = new JLabel("  ›_   Simulated terminal");
    private int splitMode = -1;
    private final JLabel status = new JLabel();
    private final JTextArea output = new JTextArea(6, 25);
    private final JTextField input = new JTextField(16);
    private final JLabel inputPrefix = new JLabel("$");
    private final JButton submitAnswer;
    private PracticeSession session;
    private int hints;
    private boolean assisted;
    private int step;
    private final JButton next = new JButton("Next challenge  ›");
    private Consumer<String> celebrate = message -> {};
    private boolean updating;
    private final JButton launch = new JButton("Open visual lab");
    private final JButton visualLab = new JButton();
    private final JPanel bottom = new JPanel(new BorderLayout(8, 0));
    private final JPanel heading = new JPanel(new BorderLayout(0, 8));
    private com.devlearn.model.AppSettings.Appearance appearance = com.devlearn.model.AppSettings.Appearance.defaults();
    private final java.util.Map<String, com.devlearn.model.Course> owners = new java.util.HashMap<>();

    private final ExperimentHistory history;

    public PracticePanel(PracticeService service, ProgressService progress, Runnable changed, int fontSize,
                         ExperimentHistory history) {
        super(new BorderLayout(0, 10));
        this.history = history;
        this.service = service;
        this.progress = progress;
        this.changed = changed;
        setOpaque(false);
        heading.setOpaque(false);
        bottom.setOpaque(false);
        selector = new JComboBox<>(service.exercises().toArray(Exercise[]::new));
        selector.setName("practice.exercise");
        selector.getAccessibleContext().setAccessibleName("Exercise");
        selector.setMaximumRowCount(12);
        selector.addActionListener(e -> { if (!updating) reset(); });
        status.setName("practice.status");
        status.setFont(status.getFont().deriveFont(Font.BOLD));
        var top = new JPanel(new BorderLayout(12, 10));
        top.add(selector);
        top.add(status, BorderLayout.EAST);
        goal.setName("practice.goal");
        goal.setFont(status.getFont().deriveFont(fontSize + 2f));
        goal.setEditable(false);
        goal.setOpaque(false);
        goal.setLineWrap(true);
        goal.setWrapStyleWord(true);
        var goalScroll = new JScrollPane(goal);
        goalScroll.setBorder(null);
        goalScroll.setOpaque(false);
        goalScroll.getViewport().setOpaque(false);
        instructions.add(goalScroll);
        instructions.add(meter, BorderLayout.NORTH);
        goal.getAccessibleContext().setAccessibleName("Challenge instructions and hints");

        var mono = new Font(Font.MONOSPACED, Font.PLAIN, fontSize);
        output.setName("practice.output");
        output.getAccessibleContext().setAccessibleName("Simulated terminal output");
        output.setEditable(false);
        output.setFont(mono);
        output.setBackground(new Color(0x0F172A));
        output.setForeground(new Color(0xE2E8F0));
        output.setBorder(new EmptyBorder(12, 14, 12, 14));
        input.setName("practice.input");
        input.getAccessibleContext().setAccessibleName("Command");
        input.putClientProperty("JTextField.placeholderText", "Enter a command");
        input.setFont(mono);
        input.addActionListener(e -> run());
        var actions = new JPanel(new GridLayout(1, 3, 6, 0));
        submitAnswer = button("Run", this::run);
        actions.add(submitAnswer);
        actions.add(button("Hint", () -> {
            if (selected() == null) return;
            assisted = true;
            String hint = hints++ == 0 ? selected().hint() : "Try: " + selected().answers().get(step);
            goal.setText(selected().goal() + "\n\nHint: " + hint);
            append("\nHint: " + hint + "\n" + session.prompt());
        }));
        actions.add(button("Reset", this::reset));
        launch.setName("practice.visual");
        launch.addActionListener(e -> openVisual());
        bottom.add(inputPrefix, BorderLayout.WEST);
        bottom.add(input);
        bottom.add(actions, BorderLayout.EAST);
        var content = new JPanel(new BorderLayout(0, SM));
        terminalTitle.setFont(terminalTitle.getFont().deriveFont(Font.BOLD));
        content.add(terminalTitle, BorderLayout.NORTH);
        var terminal = new JScrollPane(output);
        terminal.setBorder(null);
        content.add(terminal);
        var footer = new JPanel(new BorderLayout());
        for (var panel : new JPanel[]{footer, actions, content, top}) panel.setOpaque(false);
        footer.add(bottom);
        footer.add(launch, BorderLayout.SOUTH);
        content.add(footer, BorderLayout.SOUTH);
        split.setName("practice.split");
        split.setBorder(null);
        split.setOpaque(false);
        split.setContinuousLayout(true);
        split.setLeftComponent(instructions);
        split.setRightComponent(content);
        split.setDividerSize(SM);
        split.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) { adapt(); }
        });
        var workspace = new JPanel(new BorderLayout(0, SM));
        workspace.setOpaque(false);
        workspace.add(top, BorderLayout.NORTH);
        workspace.add(split);
        add(workspace);
        reset();
    }

    @Override public void doLayout() {
        CourseBanner.fitHeader(heading);
        super.doLayout();
    }

    private void adapt() {
        if (split.getWidth() == 0) return;
        int mode = split.getWidth() >= Math.max(760, 45 * input.getFont().getSize())
                ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT;
        if (mode == splitMode) return;
        splitMode = mode;
        split.setOrientation(mode);
        boolean compact = mode == JSplitPane.VERTICAL_SPLIT;
        instructions.remove(meter);
        instructions.add(meter, compact ? BorderLayout.WEST : BorderLayout.NORTH);
        instructions.setBorder(compact ? new EmptyBorder(6, MD, 6, MD) : new EmptyBorder(MD, MD, MD, MD));
        output.setBorder(compact ? new EmptyBorder(6, 10, 6, 10) : new EmptyBorder(12, 14, 12, 14));
        terminalTitle.setVisible(!compact);
        split.getLeftComponent().setMinimumSize(new Dimension(210, 86));
        split.getRightComponent().setMinimumSize(new Dimension(390, 110));
        double share = compact ? .30 : .35;
        split.setResizeWeight(share);
        split.setDividerLocation(share);
    }

    private void updateLab() {
        String id=subject();
        String title=switch (id) {
            case "linux" -> "Linux";
            case "git" -> "Git";
            case "docker" -> "Docker";
            case null, default -> "";
        };
        visualLab.setName("practice."+id+"Lab");
        visualLab.setText(title+" Visual Lab");
        visualLab.setVisible(!title.isEmpty());
    }

    void connect(Consumer<String> back, Consumer<String> celebrate, GitLab lab, LinuxLab linux, DockerLab docker) {
        this.celebrate = celebrate;
        var navigation = new JPanel(new BorderLayout());
        navigation.setOpaque(false);
        var returnButton = new JButton("‹  Back to Courses");
        returnButton.setName("practice.back");
        returnButton.addActionListener(e -> back.accept(selected() == null ? "" : selected().lessonId()));
        next.setName("practice.next");
        next.addActionListener(e -> nextExercise().ifPresent(selector::setSelectedItem));
        navigation.add(returnButton, BorderLayout.WEST);
        visualLab.addActionListener(e -> {
            if ("linux".equals(subject())) linux.open(this);
            else if ("docker".equals(subject())) docker.open(this);
            else lab.open(this);
        });
        updateLab();
        navigation.add(visualLab);
        navigation.add(next, BorderLayout.EAST);
        heading.add(navigation, BorderLayout.SOUTH);
        add(heading, BorderLayout.NORTH);
    }

    void updatePath(LearningPath path) {
        var previous = selected();
        var available = service.exercises().stream().filter(e -> path.unlocked(e.lessonId())).toList();
        updating = true;
        selector.setModel(new DefaultComboBoxModel<>(available.toArray(Exercise[]::new)));
        if (available.contains(previous)) selector.setSelectedItem(previous);
        updating = false;
        Availability.set(input, selected() != null, "No exercises are available. Check the course installation.");
        if (selected() == null) {
            goal.setText("No exercises available. Check the course installation.");
            Availability.set(next, false, "No exercises are available. Check the course installation.");
        } else if (selected() != previous) reset();
        else updateNext();
    }

    private java.util.Optional<Exercise> nextExercise() {
        return service.exercises().stream().filter(e -> e.lessonId().equals(selected().lessonId())
                && !progress.current().exercises().contains(e.id())).findFirst();
    }

    private void updateNext() {
        boolean solved = progress.current().exercises().contains(selected().id());
        var group = service.exercises().stream().filter(e -> e.lessonId().equals(selected().lessonId())).toList();
        long done = group.stream().filter(e -> progress.current().exercises().contains(e.id())).count();
        meter.setText(done + "/" + group.size() + " complete");
        meter.getAccessibleContext().setAccessibleName("Lesson activities: " + meter.getText());
        Availability.set(next, solved && nextExercise().isPresent(), solved
                ? "All exercises for this lesson are complete. Return to Courses." : "Solve this exercise first.");
    }

    private JButton button(String label, Runnable action) {
        var button = new JButton(label);
        button.setName("practice." + label.toLowerCase(java.util.Locale.ROOT));
        button.addActionListener(e -> {
            action.run();
            input.requestFocusInWindow();
        });
        return button;
    }

    private Exercise selected() {
        return (Exercise) selector.getSelectedItem();
    }

    void setCourses(java.util.List<com.devlearn.model.Course> courses) {
        for (var course : courses) course.lessons().forEach(l -> owners.put(l.id(), course));
    }

    String subject() {
        var course = selected() == null ? null : owners.get(selected().lessonId());
        return course == null ? null : course.id();
    }

    private void updateBanner() {
        updateLab();
        var course = selected() == null ? null : owners.get(selected().lessonId());
        var previous = ((BorderLayout) heading.getLayout()).getLayoutComponent(BorderLayout.NORTH);
        if (previous != null) heading.remove(previous);
        if (course != null) {
            heading.add(new CourseBanner(course.id(), course.title(), "Practice   /   " + course.lessons().stream()
                    .filter(l -> l.id().equals(selected().lessonId())).findFirst().orElseThrow().title(), appearance), BorderLayout.NORTH);
            status.setForeground(CourseBanner.accent(appearance.themes() ? course.id() : ""));
        }
        heading.revalidate();
        heading.repaint();
        if (getRootPane() != null) getRootPane().repaint();
    }

    public void updateAppearance(int size, com.devlearn.model.AppSettings.Appearance options) {
        appearance = options;
        updateBanner();
        input.setFont(input.getFont().deriveFont((float) size));
        output.setFont(output.getFont().deriveFont((float) size));
        goal.setFont(goal.getFont().deriveFont((float) size));
        status.setFont(status.getFont().deriveFont(Font.BOLD, (float) size));
        terminalTitle.setFont(terminalTitle.getFont().deriveFont(Font.BOLD, (float) size));
        adapt();
    }

    public void openExercise(String lessonId) {
        service.exercises().stream().filter(e -> e.id().equals(lessonId)).findFirst()
                .ifPresent(selector::setSelectedItem);
        SwingUtilities.invokeLater(input::requestFocusInWindow);
    }

    public void reset() {
        if (selected() == null) return;
        updateBanner();
        boolean visual = selected().engine().equals("decoder");
        boolean english = selected().lessonId().startsWith("english-");
        boolean math = selected().engine().equals("math");
        inputPrefix.setVisible(!math && !english);
        submitAnswer.setText(math || english ? "Check" : "Run");
        terminalTitle.setText(math ? "  Mathematics practice" : english ? "  English practice" : "  ›_   Simulated terminal");
        output.getAccessibleContext().setAccessibleName(math ? "Mathematics feedback" : "Simulated terminal output");
        input.getAccessibleContext().setAccessibleName(math ? "Numeric answer" : english ? "English answer" : "Command");
        input.putClientProperty("JTextField.placeholderText", english || math ? "Type your answer" : "Enter a command");
        bottom.setVisible(!visual);
        launch.setVisible(visual);
        updateNext();
        session = service.start(selected().id());
        step = hints = 0;
        assisted = false;
        goal.setText(selected().goal());
        goal.setCaretPosition(0);
        status.setText(progress.current().exercises().contains(selected().id()) ? "Completed" : "Ready");
        input.setText("");
        output.setText(switch (selected().engine()) {
            case "math" -> com.devlearn.model.MathAnswer.FORMAT + "\n";
            case "decoder" -> "Interactive model · A small, hand-built example, not a trained LLM.\n";
            case "challenge" -> "Recall challenge  ·  Match the lesson example. Input is never executed.\n";
            case "project" -> "Scripted project  ·  One command per step. Hint twice for syntax.\n";
            default -> "Simulated terminal  ·  Local practice only\n";
        });
        output.setLineWrap(true);
        output.setWrapStyleWord(true);
        append(session.prompt());
    }

    private void run() {
        if (selected() == null || selected().engine().equals("decoder")) return;
        String command = input.getText();
        input.setText("");
        submit(command);
    }

    private void openVisual() {
        var dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Visual learning lab", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        Availability.install(dialog.getRootPane());
        var lab = new DecoderLab(answer -> {
            submit(answer);
            dialog.setTitle("Prediction correct! · Experiment or close to return to practice");
        });
        var tabs = new JTabbedPane();
        tabs.addTab("Offline decoder", lab);
        tabs.addTab("Ollama experiment", new ExperimentPanel(new LocalExperiment(), history));
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedIndex() != 0) dialog.setTitle("Visual learning lab");
        });
        for (var scenario : java.util.List.of(com.devlearn.visual.TransformerTrace.HEADS, com.devlearn.visual.TransformerTrace.CACHE))
            tabs.addTab(scenario.title(), new TraceLab(scenario, appearance.reducedMotion()));
        dialog.setContentPane(tabs);
        dialog.setMinimumSize(new Dimension(800, 560));
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void submit(String command) {
        output.append(command + "\n");
        var result = session.run(command);
        if (selected().engine().equals("project") && !result.error() && !result.solved()) {
            step++;
            hints = 0;
        }
        if (!result.output().isEmpty()) output.append((result.error() ? "Error: " : "") + result.output() + "\n");
        if (result.solved()) {
            progress.completeExercise(selected().id(), !assisted);
            status.setText("Completed");
            output.append("Correct! Exercise completed.\n");
            changed.run();
            updateNext();
            celebrate.accept("Exercise complete!");
        } else if (!progress.current().exercises().contains(selected().id())) {
            status.setText(result.error() ? (result.output().startsWith("Unknown command")
                    ? "! Unsupported command" : "× Try again") : "› In progress");
            if (!result.error()) output.append("Command accepted. Keep working toward the goal.\n");
        }
        append(session.prompt());
    }

    private void append(String text) {
        output.append(text);
        output.setCaretPosition(output.getDocument().getLength());
    }
}
