package com.devlearn.ui;

import com.devlearn.practice.GitSandbox;
import com.devlearn.practice.GitSandbox.Mode;
import javax.swing.*;
import java.awt.*;
import java.util.EnumMap;
import java.util.TreeMap;

/** Sessions belong to this learner window and are independent of graded practice. */
final class GitLab {
    private final EnumMap<Mode,GitSandbox> sessions = new EnumMap<>(Mode.class);
    private Mode current = Mode.SANDBOX;

    void open(Component owner) {
        var parent = SwingUtilities.getWindowAncestor(owner);
        var dialog = new JDialog(parent, "Git Visual Lab · Simulated repository", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        Availability.install(dialog.getRootPane());
        var lab = new Workspace();
        dialog.setContentPane(lab);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setMinimumSize(new Dimension(850,540));
        dialog.setSize(Math.min(parent.getWidth()-32,1140),Math.min(parent.getHeight()-32,750));
        dialog.setLocationRelativeTo(parent);
        SwingUtilities.invokeLater(lab.input::requestFocusInWindow);
        dialog.setVisible(true);
    }

    private final class Workspace extends JPanel {
        private final GitGraph graph = new GitGraph();
        private final JTextArea terminal = text("terminal"), detail = text("detail"), files = text("files");
        private final JTextArea goal = text("goal");
        private final JTextField input = new JTextField();
        private final JTabbedPane inspector = new JTabbedPane();
        private final JLabel head = new JLabel(), result = new JLabel();
        private final JButton undo = action("Undo", () -> run("undo")), redo = action("Redo", () -> run("redo"));
        private final JButton smaller = action("−", () -> scale(-2)), larger = action("+", () -> scale(2));

        Workspace() {
            super(new BorderLayout(8,10));
            setBorder(BorderFactory.createEmptyBorder(12,14,12,14));
            var modes = new JComboBox<>(Mode.values());
            modes.setSelectedItem(current);
            modes.setName("git.mode");
            modes.getAccessibleContext().setAccessibleName("Sandbox or challenge");
            modes.addActionListener(e -> {
                current = (Mode)modes.getSelectedItem();
                start();
            });
            var toolbar = new JPanel(new BorderLayout(10,0));
            toolbar.add(modes,BorderLayout.WEST);
            head.setFont(head.getFont().deriveFont(Font.BOLD));
            toolbar.add(head);
            var edits = new JPanel(new GridLayout(1,3,6,0));
            edits.add(undo);
            edits.add(redo);
            edits.add(action("Reset", () -> run("reset")));
            toolbar.add(edits,BorderLayout.EAST);
            add(toolbar,BorderLayout.NORTH);

            var console = new JPanel(new BorderLayout(6,8));
            var guide = new JPanel(new BorderLayout(6,6));
            result.setName("git.result");
            result.setFont(result.getFont().deriveFont(Font.BOLD));
            guide.add(result,BorderLayout.NORTH);
            goal.setRows(3);
            goal.setOpaque(false);
            var goalScroll = new JScrollPane(goal);
            goalScroll.setBorder(null);
            goalScroll.getViewport().setOpaque(false);
            guide.add(goalScroll);
            var aids = new JPanel(new GridLayout(1,2,6,0));
            aids.add(action("Hint", () -> append(current.hint)));
            aids.add(action("Commands", () -> inspector.setSelectedIndex(2)));
            guide.add(aids,BorderLayout.SOUTH);
            console.add(guide,BorderLayout.NORTH);
            var mono = new Font(Font.MONOSPACED,Font.PLAIN,getFont().getSize());
            terminal.setFont(mono);
            if (!UIManager.getBoolean("DevLearn.contrast")) {
                terminal.setBackground(new Color(0x0F172A));
                terminal.setForeground(new Color(0xE2E8F0));
            }
            console.add(new JScrollPane(terminal));
            var entry = new JPanel(new BorderLayout(6,0));
            entry.add(new JLabel("$"),BorderLayout.WEST);
            input.setFont(mono);
            input.setName("git.input");
            input.getAccessibleContext().setAccessibleName("Simulated Git command");
            input.putClientProperty("JTextField.placeholderText","git status");
            input.addActionListener(e -> run(input.getText()));
            entry.add(input);
            entry.add(action("Run", () -> run(input.getText())),BorderLayout.EAST);
            console.add(entry,BorderLayout.SOUTH);

            var history = new JPanel(new BorderLayout(6,6));
            var tools = new JPanel(new BorderLayout());
            tools.add(new JLabel("Commit history · newest first"));
            var zoom = new JPanel(new GridLayout(1,2,4,0));
            smaller.getAccessibleContext().setAccessibleName("Zoom out");
            larger.getAccessibleContext().setAccessibleName("Zoom in");
            zoom.add(smaller);
            zoom.add(larger);
            tools.add(zoom,BorderLayout.EAST);
            history.add(tools,BorderLayout.NORTH);
            graph.addListSelectionListener(e -> {
                if (e.getValueIsAdjusting() || graph.getSelectedValue() == null) return;
                int id = graph.getSelectedValue().id();
                var state = session().state();
                detail.setText(state.inspect(id) + "\n" + String.join(" · ",state.refs(id)));
                detail.setCaretPosition(0);
                inspector.setSelectedIndex(0);
            });
            graph.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                    if (graph.getSelectedValue() != null) inspector.setSelectedIndex(0);
                }
            });
            var commands = text("commands");
            commands.setText(GitSandbox.HELP);
            commands.setCaretPosition(0);
            inspector.setName("git.inspector");
            inspector.addTab("Commit",new JScrollPane(detail));
            inspector.addTab("Files",new JScrollPane(files));
            inspector.addTab("Commands",new JScrollPane(commands));
            var panes = new JSplitPane(JSplitPane.VERTICAL_SPLIT,new JScrollPane(graph),inspector);
            panes.setResizeWeight(.56);
            panes.setDividerLocation(230);
            panes.getTopComponent().setMinimumSize(new Dimension(180,100));
            inspector.setMinimumSize(new Dimension(180,120));
            history.add(panes);
            var split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,console,history);
            split.setResizeWeight(.43);
            console.setMinimumSize(new Dimension(325,200));
            history.setMinimumSize(new Dimension(390,200));
            split.setDividerLocation(380);
            add(split);
            add(new JLabel("In memory only · No quiz credit · Select a commit to inspect it · Esc to close"),BorderLayout.SOUTH);
            start();
        }

        private GitSandbox session() { return sessions.computeIfAbsent(current,GitSandbox::new); }

        private void start() {
            terminal.setText("");
            input.setText("");
            goal.setText(current.goal);
            goal.setCaretPosition(0);
            append(session().state().status());
            append(current == Mode.SANDBOX ? "Try: git merge docs\nOr: edit README.md \"My project\"" : "Use Hint for a worked example.");
            refresh();
            inspector.setSelectedIndex(current == Mode.SNAPSHOT ? 1 : 0);
            input.requestFocusInWindow();
        }

        private void scale(int delta) {
            graph.scale(delta);
            Availability.set(smaller,graph.getFont().getSize()>12,"Minimum graph size.");
            Availability.set(larger,graph.getFont().getSize()<24,"Maximum graph size.");
        }

        private void run(String command) {
            var previous = session().state();
            String response = session().run(command);
            if (command.strip().equals("reset")) { start(); return; }
            append("$ " + command + "\n" + response);
            if (previous != session().state()) {
                refresh();
                inspector.setSelectedIndex(previous.head().equals(session().state().head()) ? 1 : 0);
            }
            if (command.equals(input.getText())) input.setText("");
            input.requestFocusInWindow();
        }

        private void refresh() {
            var repo = session();
            var state = repo.state();
            result.setText(current == Mode.SANDBOX ? "Explore freely" : repo.solved() ? "✓ Challenge complete" : "Your objective");
            head.setText("HEAD → " + state.branch() + "  ·  " + state.head().label());
            head.setToolTipText(head.getText());
            graph.display(state);
            scale(0);
            var text = new StringBuilder(state.status());
            new TreeMap<>(state.work()).forEach((name,value) -> text.append("\n\n").append(name)
                    .append("\nHEAD: ").append(state.head().files().getOrDefault(name,"(absent)"))
                    .append("\nIndex: ").append(state.index().getOrDefault(name,"(absent)"))
                    .append("\nWork: ").append(value));
            files.setText(text.toString());
            files.setCaretPosition(0);
            Availability.set(undo,repo.canUndo(),"Make a repository change first.");
            Availability.set(redo,repo.canRedo(),"Undo a change to replay it.");
        }

        private void append(String value) {
            terminal.append(value + "\n");
            if (terminal.getDocument().getLength() > 32000) terminal.replaceRange("",0,8000);
            terminal.setCaretPosition(terminal.getDocument().getLength());
            if (terminal.isShowing()) {
                terminal.revalidate();
                SwingUtilities.getWindowAncestor(terminal).validate();
                terminal.scrollRectToVisible(new Rectangle(0,terminal.getHeight()-1,1,1));
            }
        }

        private JTextArea text(String name) {
            var area = new JTextArea();
            area.setName("git." + name);
            area.getAccessibleContext().setAccessibleName("Git " + name);
            area.setEditable(false);
            area.setLineWrap(true);
            area.setWrapStyleWord(true);
            area.setMargin(new Insets(6,8,6,8));
            return area;
        }

        private JButton action(String label, Runnable task) {
            var button = new JButton(label);
            button.setName("git." + label.toLowerCase(java.util.Locale.ROOT));
            button.addActionListener(e -> task.run());
            return button;
        }
    }
}
