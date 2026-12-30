package com.devlearn.ui;

import com.devlearn.practice.PracticeService;
import com.devlearn.practice.PracticeService.Exercise;
import com.devlearn.practice.PracticeSession;
import com.devlearn.service.ProgressService;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.function.Consumer;
import com.devlearn.mastery.LearningPath;

public final class PracticePanel extends JPanel {
    private final PracticeService service;
    private final ProgressService progress;
    private final Runnable changed;
    private final JComboBox<Exercise> selector;
    private final JTextArea goal = new JTextArea(3, 20);
    private final JLabel status = new JLabel();
    private final JTextArea output = new JTextArea(6, 25);
    private final JTextField input = new JTextField(16);
    private PracticeSession session;
    private int hints;
    private boolean assisted;
    private int step;
    private final JButton next = new JButton("Next challenge  ›");
    private Consumer<String> celebrate = message -> {};
    private boolean updating;
    private final JButton launch = new JButton("Open visual lab");
    private final JPanel bottom = new JPanel(new BorderLayout(8, 0));

    public PracticePanel(PracticeService service, ProgressService progress, Runnable changed, int fontSize) {
        super(new BorderLayout(0, 10));
        this.service = service;
        this.progress = progress;
        this.changed = changed;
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
        top.add(goal, BorderLayout.SOUTH);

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
        actions.add(button("Run", this::run));
        actions.add(button("Hint", () -> {
            if (selected() == null) return;
            assisted = true;
            String hint = hints++ == 0 ? selected().hint() : "Try: " + selected().answers().get(step);
            append("\nHint: " + hint + "\n" + session.prompt());
        }));
        actions.add(button("Reset", this::reset));
        launch.setName("practice.visual");
        launch.addActionListener(e -> openVisual());
        bottom.add(new JLabel("$"), BorderLayout.WEST);
        bottom.add(input);
        bottom.add(actions, BorderLayout.EAST);
        var content = new JPanel(new BorderLayout(0, 10));
        content.add(top, BorderLayout.NORTH);
        content.add(new JScrollPane(output));
        var footer = new JPanel(new BorderLayout());
        footer.add(bottom);
        footer.add(launch, BorderLayout.SOUTH);
        content.add(footer, BorderLayout.SOUTH);
        add(content);
        reset();
    }

    void connect(Consumer<String> back, Consumer<String> celebrate) {
        this.celebrate = celebrate;
        var navigation = new JPanel(new BorderLayout());
        var returnButton = new JButton("‹  Back to Courses");
        returnButton.setName("practice.back");
        returnButton.addActionListener(e -> back.accept(selected() == null ? "" : selected().lessonId()));
        next.setName("practice.next");
        next.addActionListener(e -> nextExercise().ifPresent(selector::setSelectedItem));
        navigation.add(returnButton, BorderLayout.WEST);
        navigation.add(next, BorderLayout.EAST);
        add(navigation, BorderLayout.NORTH);
    }

    void updatePath(LearningPath path) {
        var previous = selected();
        var available = service.exercises().stream().filter(e -> path.unlocked(e.lessonId())).toList();
        updating = true;
        selector.setModel(new DefaultComboBoxModel<>(available.toArray(Exercise[]::new)));
        if (available.contains(previous)) selector.setSelectedItem(previous);
        updating = false;
        if (selected() == null) {
            input.setEnabled(false);
            goal.setText("No exercises available. Check the course installation.");
            next.setEnabled(false);
        } else if (selected() != previous) reset();
        else updateNext();
    }

    private java.util.Optional<Exercise> nextExercise() {
        return service.exercises().stream().filter(e -> e.lessonId().equals(selected().lessonId())
                && !progress.current().exercises().contains(e.id())).findFirst();
    }

    private void updateNext() {
        next.setVisible(progress.current().exercises().contains(selected().id()) && nextExercise().isPresent());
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

    public void updateAppearance(int size) {
        input.setFont(input.getFont().deriveFont((float) size));
        output.setFont(output.getFont().deriveFont((float) size));
        goal.setFont(goal.getFont().deriveFont(size + 2f));
    }

    public void openExercise(String lessonId) {
        service.exercises().stream().filter(e -> e.id().equals(lessonId)).findFirst()
                .ifPresent(selector::setSelectedItem);
        SwingUtilities.invokeLater(input::requestFocusInWindow);
    }

    public void reset() {
        if (selected() == null) return;
        boolean visual = selected().engine().equals("decoder");
        bottom.setVisible(!visual);
        launch.setVisible(visual);
        updateNext();
        session = service.start(selected().id());
        step = hints = 0;
        assisted = false;
        goal.setText(selected().goal());
        status.setText(progress.current().exercises().contains(selected().id()) ? "Completed" : "Ready");
        input.setText("");
        output.setText(switch (selected().engine()) {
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
        var lab = new DecoderLab(answer -> {
            submit(answer);
            dialog.setTitle("Prediction correct! · Experiment or close to return to practice");
        });
        var tabs = new JTabbedPane();
        tabs.addTab("Offline decoder", lab);
        tabs.addTab("Ollama experiment", new ExperimentPanel());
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
            status.setText(result.error() ? "Try again" : "In progress");
            if (!result.error()) output.append("Command accepted. Keep working toward the goal.\n");
        }
        append(session.prompt());
    }

    private void append(String text) {
        output.append(text);
        output.setCaretPosition(output.getDocument().getLength());
    }
}
