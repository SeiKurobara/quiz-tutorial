package com.devlearn.ui;

import com.devlearn.practice.GitSandbox;
import javax.swing.*;
import java.awt.*;
import java.util.List;

/** Replay paired examples from identical forks, independent of the learner's repository. */
final class GitComparison extends JPanel {
    private record Step(String explanation, String... commands) {}
    private record Example(String name, List<Step> steps) {
        @Override public String toString() { return name; }
    }
    private static final Example[] EXAMPLES = {
        new Example("Merge vs rebase", List.of(
                new Step("Both copies start on docs. Main added app.txt while docs changed README.md.", "git switch docs", "git switch docs"),
                new Step("Merge joins both histories. Rebase copies the docs change onto main with a new ID. Compare parents and the old C1.",
                        "git merge main","git rebase main"))),
        new Example("Reset vs revert", List.of(
                new Step("Reset moves main to C0. Revert records an inverse commit above C2. Both remove app.txt, but only revert keeps C2 in main’s history.",
                        "git reset --hard C0","git revert C2"))),
        new Example("Soft vs mixed vs hard", List.of(
                new Step("Add an unstaged README edit on top of the committed app.txt. Compare the file states below.",
                        "edit README.md Draft","edit README.md Draft","edit README.md Draft"),
                new Step("All three move main to C0. Soft keeps the index. Mixed resets the index but keeps both working files. Hard replaces tracked files.",
                        "git reset --soft C0","git reset --mixed C0","git reset --hard C0"))),
        new Example("Cherry-pick vs merge", List.of(
                new Step("Both copies gain the README edit. Cherry-pick creates a single-parent copy. Merge also connects the original docs commit to main.",
                        "git cherry-pick C1","git merge docs")))
    };
    private final JComboBox<Example> examples = new JComboBox<>(EXAMPLES);
    private final JPanel columns = new JPanel(new GridLayout(1,0,8,0));
    private final JTextArea explanation = text("comparison");
    private final JButton back = new JButton("Back"), next = new JButton("Step");
    private int step;

    static void open(Component parent) {
        var owner = SwingUtilities.getWindowAncestor(parent);
        var dialog = new JDialog(owner,"Compare Git operations · Independent examples", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setContentPane(new GitComparison());
        Availability.install(dialog.getRootPane());
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setSize(owner.getSize());
        dialog.setMinimumSize(new Dimension(820,520));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    GitComparison() {
        super(new BorderLayout(8,8));
        setBorder(BorderFactory.createEmptyBorder(10,12,10,12));
        examples.setName("git.examples");
        examples.getAccessibleContext().setAccessibleName("Operation comparison");
        var controls = new JPanel(new BorderLayout(10,0));
        controls.add(examples);
        var actions = new JPanel(new GridLayout(1,2,6,0));
        back.setName("git.compare.back");
        next.setName("git.compare.step");
        actions.add(back);
        actions.add(next);
        controls.add(actions,BorderLayout.EAST);
        add(controls,BorderLayout.NORTH);
        add(columns);
        explanation.setRows(3);
        add(new JScrollPane(explanation),BorderLayout.SOUTH);
        examples.addActionListener(e -> { step = 0; refresh(); });
        back.addActionListener(e -> { step--; refresh(); });
        next.addActionListener(e -> { step++; refresh(); });
        refresh();
    }

    private void refresh() {
        var steps = EXAMPLES[examples.getSelectedIndex()].steps();
        columns.removeAll();
        for (int i = 0; i < steps.getFirst().commands().length; i++) {
            var lab = new GitSandbox(GitSandbox.Mode.SANDBOX);
            String command = "Starting fork";
            for (int j = 0; j < step; j++) {
                command = steps.get(j).commands()[i];
                String reply = lab.run(command);
                if (reply.startsWith("Error:")) throw new IllegalStateException(reply);
            }
            var state = lab.state();
            var column = new JPanel(new BorderLayout(4,4));
            var title = new JLabel(command);
            title.setToolTipText(command);
            column.add(title,BorderLayout.NORTH);
            var graph = new GitGraph();
            graph.setName("git.compare.graph." + i);
            var detail = text("comparison." + i);
            graph.addListSelectionListener(e -> {
                var selected = graph.getSelectedValue();
                if (selected == null) return;
                detail.setText(state.status() + "\n\n" + state.inspect(selected.id()));
                detail.setCaretPosition(0);
            });
            graph.display(state);
            var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,new JScrollPane(graph),new JScrollPane(detail));
            split.setResizeWeight(.6);
            split.setDividerLocation(210);
            column.add(split);
            columns.add(column);
        }
        explanation.setText(step == 0 ? "Start · Identical sandbox copies. Choose Step to run the next commands. Your own repository stays separate."
                : "Step " + step + "/" + steps.size() + " · " + steps.get(step-1).explanation());
        explanation.setCaretPosition(0);
        Availability.set(back,step > 0,"Already at the starting fork.");
        Availability.set(next,step < steps.size(),"Comparison complete. Go back or choose another example.");
        columns.revalidate();
        columns.repaint();
    }

    private static JTextArea text(String id) {
        var area = new JTextArea();
        area.setName("git."+id);
        area.getAccessibleContext().setAccessibleName(id);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setMargin(new Insets(4,6,4,6));
        return area;
    }
}
