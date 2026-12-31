package com.devlearn.ui;

import com.devlearn.practice.GitSandbox;
import com.devlearn.practice.GitSandbox.Mode;
import com.devlearn.practice.GitGuide;
import com.devlearn.service.ProgressService;
import javax.swing.*;
import java.awt.*;
import java.util.EnumMap;

/** Sessions belong to this learner window and are independent of graded practice. */
final class GitLab {
    private final EnumMap<Mode,GitSandbox> sessions = new EnumMap<>(Mode.class);
    private final EnumMap<Mode,GitGuide> guides = new EnumMap<>(Mode.class);
    private final ProgressService progress;
    private final Runnable changed;
    private Mode current = Mode.SANDBOX;

    GitLab(ProgressService progress, Runnable changed) {
        this.progress = progress;
        this.changed = changed;
    }

    void resetProgress() {
        guides.clear();
        sessions.clear();
        current = Mode.SANDBOX;
    }

    void openSkill(Component owner, Mode mode) {
        current = mode;
        open(owner);
    }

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
        private final GitGraph server = new GitGraph();
        private final JLabel distance = new JLabel();
        private final JPanel resolution = new JPanel();
        private final JTextArea terminal = text("terminal"), detail = text("detail"), files = text("files");
        private final JTextArea goal = text("goal"), reflog = text("reflog");
        private final JTextField input = new JTextField();
        private final JTabbedPane inspector = new JTabbedPane();
        private final JLabel head = new JLabel(), result = new JLabel();
        private final JLabel skill = new JLabel();
        private final JButton save = action("Save skill",this::saveSkill);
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
            var aids = new JPanel(new GridLayout(1,3,4,0));
            aids.add(action("Hint", () -> append(current.hint)));
            var commandsButton = action("Commands", () -> inspector.setSelectedIndex(2));
            commandsButton.setMargin(new Insets(2,2,2,2));
            aids.add(commandsButton);
            aids.add(action("Compare", () -> GitComparison.open(this)));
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
            inspector.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
            inspector.addTab("Commit",new JScrollPane(detail));
            inspector.addTab("Files",new JScrollPane(files));
            inspector.addTab("Commands",new JScrollPane(commands));
            inspector.addTab("Reflog",new JScrollPane(reflog));
            server.setName("git.server");
            server.getAccessibleContext().setAccessibleName("Simulated server history");
            var remote = new JPanel(new BorderLayout());
            remote.add(distance,BorderLayout.NORTH);
            remote.add(new JScrollPane(server));
            var sync = new JPanel(new GridLayout(1,3,4,0));
            sync.add(action("Fetch",() -> run("git fetch origin")));
            sync.add(action("Pull",() -> run("git pull")));
            sync.add(action("Push",() -> run("git push")));
            remote.add(sync,BorderLayout.SOUTH);
            inspector.addTab("Server",remote);
            resolution.setLayout(new BoxLayout(resolution,BoxLayout.Y_AXIS));
            inspector.addTab("Resolve",new JScrollPane(resolution));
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
            var footer = new JPanel(new BorderLayout(6,0));
            footer.add(skill);
            var actions = new JPanel(new GridLayout(1,3,4,0));
            actions.add(action("Guide",this::walkthrough));
            actions.add(save);
            actions.add(action("Next skill",() -> modes.setSelectedItem(GitGuide.SKILLS.stream()
                    .filter(m -> !progress.current().gitSkills().contains(m.name()) && m!=current)
                    .findFirst().orElse(GitGuide.SKILLS.get((GitGuide.SKILLS.indexOf(current)+1)%GitGuide.SKILLS.size())))));
            footer.add(actions,BorderLayout.EAST);
            add(footer,BorderLayout.SOUTH);
            start();
        }

        private void walkthrough() {
            var owner = SwingUtilities.getWindowAncestor(this);
            var dialog = new JDialog(owner,"Worked example · " + current + " · Separate repository",Dialog.ModalityType.APPLICATION_MODAL);
            dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            var view = new GitWalkthrough(guides.computeIfAbsent(current,GitGuide::new));
            view.add(action("Return to lab",dialog::dispose),BorderLayout.NORTH);
            dialog.setContentPane(view);
            Availability.install(dialog.getRootPane());
            dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),KeyStroke.getKeyStroke("ESCAPE"),
                    JComponent.WHEN_IN_FOCUSED_WINDOW);
            dialog.setSize(owner.getSize());
            dialog.setLocationRelativeTo(owner);
            dialog.setVisible(true);
            updateSkill();
            input.requestFocusInWindow();
        }

        private void saveSkill() {
            if (!session().solved() || !guides.containsKey(current) || !guides.get(current).passed()) return;
            progress.recordGitSkill(current.name());
            updateSkill();
            changed.run();
        }

        private void updateSkill() {
            boolean saved = progress.current().gitSkills().contains(current.name());
            boolean predicted = guides.containsKey(current) && guides.get(current).passed();
            String status = current==Mode.SANDBOX ? "In memory · Choose a challenge for Mastery"
                    : saved ? "Recorded in Mastery → Git skills"
                    : !predicted ? "Open Guide and predict HEAD"
                    : !session().solved() ? "Prediction passed · Solve the challenge"
                    : "Verified · Save to optional Mastery";
            skill.setText(status);
            skill.setToolTipText(status);
            Availability.set(save,!saved && predicted && session().solved(),status);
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
            inspector.setSelectedIndex(session().state().pending()!=null ? 5 : switch (current) {
                case FETCH, PULL, SYNC -> 4;
                case SNAPSHOT, RESTORE, UNDO_COMMIT -> 1;
                case RECOVER -> 3;
                default -> 0;
            });
            input.requestFocusInWindow();
        }

        private void scale(int delta) {
            graph.scale(delta);
            server.scale(delta);
            Availability.set(smaller,graph.getFont().getSize()>12,"Minimum graph size.");
            Availability.set(larger,graph.getFont().getSize()<24,"Maximum graph size.");
        }

        private void run(String command) {
            var previous = session().state();
            String response = session().run(command,this::editRebase);
            if (command.strip().equals("reset")) { start(); return; }
            append("$ " + command + "\n" + response);
            if (previous != session().state()) {
                refresh();
                inspector.setSelectedIndex(session().state().pending()!=null ? 5
                        : !previous.remote().equals(session().state().remote()) ? 4
                        : previous.head().equals(session().state().head())
                        || command.strip().startsWith("git reset") ? 1 : 0);
            }
            if (command.equals(input.getText())) input.setText("");
            input.requestFocusInWindow();
        }

        private java.util.List<GitSandbox.Commit> editRebase(java.util.List<GitSandbox.Commit> commits) {
            var order = new DefaultListModel<GitSandbox.Commit>();
            order.addAll(commits);
            var list = new JList<>(order);
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setVisibleRowCount(Math.min(8,commits.size()));
            list.getAccessibleContext().setAccessibleName("Replay order, oldest first");
            var labels = new DefaultListCellRenderer();
            list.setCellRenderer((view,c,row,selected,focus) -> labels.getListCellRendererComponent(
                    view,c.label() + "  " + c.message(),row,selected,focus));
            var panel = new JPanel(new BorderLayout(6,6));
            panel.add(new JLabel("Pick in order, oldest first. Drop skips a commit."),BorderLayout.NORTH);
            var scroll = new JScrollPane(list);
            scroll.setPreferredSize(new Dimension(480,190));
            panel.add(scroll);
            var controls = new JPanel(new GridLayout(1,3,6,0));
            var up = action("Up", () -> shift(list,order,-1));
            var down = action("Down", () -> shift(list,order,1));
            var drop = action("Drop", () -> {
                int i = list.getSelectedIndex();
                order.remove(i);
                if (!order.isEmpty()) list.setSelectedIndex(Math.min(i,order.size()-1));
            });
            list.addListSelectionListener(e -> {
                int i = list.getSelectedIndex();
                Availability.set(up,i>0,"Select a commit below the first row.");
                Availability.set(down,i>=0 && i+1<order.size(),"Select a commit above the last row.");
                Availability.set(drop,i>=0,"Select a commit to skip.");
            });
            list.setSelectedIndex(0);
            controls.add(up);
            controls.add(down);
            controls.add(drop);
            panel.add(controls,BorderLayout.SOUTH);
            int choice = JOptionPane.showConfirmDialog(this,panel,"Interactive rebase",
                    JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE);
            return choice == JOptionPane.OK_OPTION ? java.util.Collections.list(order.elements()) : null;
        }

        private void shift(JList<GitSandbox.Commit> list, DefaultListModel<GitSandbox.Commit> order, int delta) {
            int i = list.getSelectedIndex();
            order.add(i+delta,order.remove(i));
            list.setSelectedIndex(i+delta);
            list.ensureIndexIsVisible(i+delta);
        }

        private void showConflicts(GitSandbox.State state) {
            resolution.removeAll();
            var pending = state.pending();
            if (pending == null) {
                resolution.add(new JLabel("No merge in progress. Try the Resolve challenge."));
            } else {
                var controls = new JPanel(new GridLayout(1,2,4,0));
                var finish = action("Continue",() -> run("git merge --continue"));
                Availability.set(finish,pending.unresolved().isEmpty(),"Resolve and stage each file first.");
                controls.add(finish);
                controls.add(action("Abort",() -> run("git merge --abort")));
                resolution.add(controls);
                if (pending.unresolved().isEmpty()) resolution.add(new JLabel("All conflicts staged. Continue to commit."));
                for (String path : new java.util.TreeSet<>(pending.unresolved())) {
                    var conflict = pending.conflicts().get(path);
                    var panel = new JPanel(new BorderLayout(4,4));
                    panel.setBorder(BorderFactory.createTitledBorder(path));
                    var values = text("versions."+path);
                    values.setRows(3);
                    values.setText("Base: " + java.util.Objects.toString(conflict.base(),"(absent)")
                            + "\nCurrent: " + java.util.Objects.toString(conflict.ours(),"(deleted)")
                            + "\nIncoming: " + java.util.Objects.toString(conflict.theirs(),"(deleted)"));
                    values.setCaretPosition(0);
                    panel.add(new JScrollPane(values),BorderLayout.NORTH);
                    var custom = new JTextField();
                    custom.setName("git.custom."+path);
                    custom.getAccessibleContext().setAccessibleName("Resolution for "+path);
                    custom.putClientProperty("JTextField.placeholderText","Enter custom text, then Apply");
                    String work = state.work().get(path);
                    boolean edited = !conflict.markers().equals(work);
                    if (edited) custom.setText(work);
                    var edit = new JPanel(new BorderLayout());
                    edit.add(custom);
                    var apply = action("Apply",() -> run("edit " + path + " \"" + custom.getText() + "\""));
                    edit.add(apply,BorderLayout.EAST);
                    custom.addActionListener(e -> apply.doClick());
                    panel.add(edit);
                    var actions = new JPanel(new GridLayout(1,3,4,0));
                    actions.add(action("Current",() -> run("git checkout --ours "+path)));
                    actions.add(action("Incoming",() -> run("git checkout --theirs "+path)));
                    var stage = action("Stage",() -> run("git add "+path));
                    Availability.set(stage,edited,"Choose a side or apply custom text first.");
                    custom.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                        public void insertUpdate(javax.swing.event.DocumentEvent e) { changedUpdate(e); }
                        public void removeUpdate(javax.swing.event.DocumentEvent e) { changedUpdate(e); }
                        public void changedUpdate(javax.swing.event.DocumentEvent e) {
                            Availability.set(stage,false,"Apply your edit before staging.");
                        }
                    });
                    actions.add(stage);
                    panel.add(actions,BorderLayout.SOUTH);
                    resolution.add(panel);
                }
            }
            resolution.revalidate();
            resolution.repaint();
        }

        private void refresh() {
            var repo = session();
            var state = repo.state();
            updateSkill();
            result.setText(current == Mode.SANDBOX ? "Explore freely" : repo.solved() ? "✓ Challenge complete" : "Your objective");
            head.setText(state.position() + "  ·  " + state.head().label());
            head.setToolTipText(head.getText());
            reflog.setText("Recent HEAD positions · newest first\n" + state.logEntries()
                    + "\nInspect: git show HEAD@{1}\nKeep: git branch saved HEAD@{1}");
            reflog.setCaretPosition(0);
            graph.display(state);
            server.display(state,true);
            distance.setText(state.remote().distance(state) + " (last fetch or push)");
            distance.setToolTipText(distance.getText());
            showConflicts(state);
            scale(0);
            var text = new StringBuilder(state.status());
            var paths = new java.util.TreeSet<>(state.head().files().keySet());
            paths.addAll(state.index().keySet());
            paths.addAll(state.work().keySet());
            paths.forEach(name -> text.append("\n\n").append(name)
                    .append("\nHEAD: ").append(state.head().files().getOrDefault(name,"(absent)"))
                    .append("\nIndex: ").append(state.index().getOrDefault(name,"(absent)"))
                    .append("\nWork: ").append(state.work().getOrDefault(name,"(absent)")));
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
