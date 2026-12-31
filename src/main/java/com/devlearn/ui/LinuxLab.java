package com.devlearn.ui;

import com.devlearn.practice.LinuxSandbox;
import com.devlearn.practice.LinuxSandbox.Mode;
import com.devlearn.service.ProgressService;
import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.*;
import java.util.EnumMap;
import java.util.HashMap;

final class LinuxLab {
    private static final String HELP = """
            Linux Visual Lab · simulated commands
            You are student. The project is the virtual root and home directory. Use simple names, . and .. within it.

            Files
            pwd · ls -la · cd src · cd ..
            mkdir docs · touch notes.txt
            cp README.md docs/start.md
            mv notes.txt draft.txt · rm draft.txt
            rmdir docs (empty directories only)

            Permissions
            ls -l shows owner, group and other bits.
            Each digit adds read 4, write 2 and execute 1. Execute on directories allows traversal. 600 means owner read/write only.
            chmod 600 secret.txt
            sudo chown root secret.txt
            sudo chown student secret.txt
            Only these two simulated users exist. Each has a separate group. Only chown supports simulated sudo.

            Streams
            cat app.log | grep ERROR | wc -l
            grep uses literal, case-sensitive text. A pipe sends stdout into the next read-only command. wc -l counts newlines.
            sort < app.log > sorted.txt
            echo "another line" >> sorted.txt
            cat missing 2> failure.txt
            < reads input, > replaces output, >> appends and 2> captures errors. The lab buffers output before writing. A failed command rolls back unless you redirect the error.

            Environment
            export STAGE=test · printenv STAGE
            echo "$STAGE" · echo '$STAGE'
            Double quotes expand variables. Single quotes preserve the literal text. PATH is data only; no host program lookup.

            Processes and services
            ps lists PID, parent PID, simulated CPU and memory. kill 203 terminates the worker. init and the shell are protected.
            journalctl -u web
            systemctl status web
            systemctl start web · systemctl stop web
            systemctl restart web

            Undo restores the last change. Reset restarts this scenario. Limits: 100 entries, 8192 characters per file, 8 stages, 50 undo steps.
            """;
    private final ProgressService progress;
    private final Runnable changed;
    private final EnumMap<Mode,LinuxSandbox> sessions = new EnumMap<>(Mode.class);
    private Mode current=Mode.FREE;

    LinuxLab(ProgressService progress,Runnable changed) {
        this.progress=progress;
        this.changed=changed;
    }
    void resetProgress() { sessions.clear(); current=Mode.FREE; }
    void openSkill(Component owner,Mode mode) { current=mode; open(owner); }
    void open(Component owner) {
        var parent=SwingUtilities.getWindowAncestor(owner);
        var dialog=new JDialog(parent,"Linux Visual Lab · In-memory simulation",Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        var workspace=new Workspace();
        dialog.setContentPane(workspace);
        Availability.install(dialog.getRootPane());
        var root=dialog.getRootPane();
        root.registerKeyboardAction(e -> dialog.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        root.registerKeyboardAction(e -> workspace.tabs.setSelectedIndex(4),KeyStroke.getKeyStroke("F1"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setMinimumSize(new Dimension(820,520));
        dialog.setSize(Math.min(1140,parent.getWidth()-32),Math.min(750,parent.getHeight()-32));
        dialog.setLocationRelativeTo(parent);
        SwingUtilities.invokeLater(workspace.input::requestFocusInWindow);
        dialog.setVisible(true);
    }

    private static JTextArea area(String name) {
        var text=new JTextArea();
        text.setName("linux."+name);
        text.getAccessibleContext().setAccessibleName("Linux "+name);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setMargin(new Insets(6,8,6,8));
        return text;
    }
    private static JButton button(String label,Runnable action) {
        var b=new JButton(label);
        b.setName("linux."+label.toLowerCase(java.util.Locale.ROOT));
        b.addActionListener(e -> action.run());
        return b;
    }
    private record Node(String path) {
        @Override public String toString() { return path.substring(path.lastIndexOf('/')+1); }
    }
    private final class Workspace extends JPanel {
        private final JTextArea terminal=area("terminal"), goal=area("goal"), detail=area("detail"),
                processes=area("processes"), environment=area("environment"), trace=area("trace");
        private final JTextField input=new JTextField();
        private final JTree tree=new JTree();
        private final JTabbedPane tabs=new JTabbedPane();
        private final JLabel result=new JLabel(), location=new JLabel();
        private final JButton undo=button("Undo",() -> run("undo"));
        private final JButton save=button("Save skill",this::save);
        private final JList<String> steps=new JList<>();
        private String selected;

        Workspace() {
            super(new BorderLayout(8,8));
            setBorder(BorderFactory.createEmptyBorder(12,14,12,14));
            var modes=new JComboBox<>(Mode.values());
            modes.setSelectedItem(current);
            modes.setName("linux.mode");
            modes.getAccessibleContext().setAccessibleName("Linux sandbox or challenge");
            modes.addActionListener(e -> { current=(Mode)modes.getSelectedItem(); start(); });
            var toolbar=new JPanel(new BorderLayout(8,0));
            toolbar.add(modes,BorderLayout.WEST);
            toolbar.add(location);
            var actions=new JPanel(new GridLayout(1,3,4,0));
            actions.add(undo);
            actions.add(button("Reset",() -> { session().reset(); start(); }));
            actions.add(button("Guide",() -> tabs.setSelectedIndex(5)));
            toolbar.add(actions,BorderLayout.EAST);
            add(toolbar,BorderLayout.NORTH);

            var console=new JPanel(new BorderLayout(6,6));
            goal.setRows(4);
            console.add(new JScrollPane(goal),BorderLayout.NORTH);
            terminal.setFont(new Font(Font.MONOSPACED,Font.PLAIN,getFont().getSize()));
            console.add(new JScrollPane(terminal));
            var entry=new JPanel(new BorderLayout(6,0));
            input.setName("linux.input");
            input.setFont(terminal.getFont());
            input.getAccessibleContext().setAccessibleName("Simulated Linux command");
            input.addActionListener(e -> run(input.getText()));
            entry.add(new JLabel("$"),BorderLayout.WEST);
            entry.add(input);
            entry.add(button("Run",() -> run(input.getText())),BorderLayout.EAST);
            console.add(entry,BorderLayout.SOUTH);

            tree.setName("linux.tree");
            tree.getAccessibleContext().setAccessibleName("Virtual filesystem");
            tree.addTreeSelectionListener(e -> {
                if (tree.getLastSelectedPathComponent() instanceof DefaultMutableTreeNode node) {
                    selected=((Node)node.getUserObject()).path();
                    inspect();
                }
            });
            var files=new JSplitPane(JSplitPane.VERTICAL_SPLIT,new JScrollPane(tree),new JScrollPane(detail));
            files.setDividerLocation(185);
            files.setResizeWeight(.55);
            tabs.setName("linux.tabs");
            tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
            tabs.addTab("Files",files);
            tabs.addTab("Processes",new JScrollPane(processes));
            tabs.addTab("Environment",new JScrollPane(environment));
            tabs.addTab("Streams",new JScrollPane(trace));
            var commands=area("commands");
            commands.setText(HELP);
            commands.setCaretPosition(0);
            tabs.addTab("Commands",new JScrollPane(commands));
            var guide=new JPanel(new BorderLayout(6,6));
            var intro=area("instructions");
            intro.setRows(4);
            intro.setText("One way to solve it: select a step and load it into the terminal. Read it, then press Enter. Check the result before continuing. F1 explains commands.");
            intro.setCaretPosition(0);
            guide.add(new JScrollPane(intro),BorderLayout.NORTH);
            steps.setName("linux.steps");
            steps.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            steps.getAccessibleContext().setAccessibleName("Worked command sequence");
            guide.add(new JScrollPane(steps));
            guide.add(button("Load step",() -> {
                if (steps.getSelectedValue()==null) return;
                input.setText(steps.getSelectedValue());
                input.requestFocusInWindow();
            }),BorderLayout.SOUTH);
            tabs.addTab("Guide",guide);
            var split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,console,tabs);
            console.setMinimumSize(new Dimension(300,180));
            tabs.setMinimumSize(new Dimension(310,180));
            split.setResizeWeight(.48);
            split.setDividerLocation(390);
            add(split);
            var footer=new JPanel(new BorderLayout(6,0));
            result.setName("linux.result");
            footer.add(result);
            footer.add(save,BorderLayout.EAST);
            add(footer,BorderLayout.SOUTH);
            start();
        }
        private LinuxSandbox session() { return sessions.computeIfAbsent(current,LinuxSandbox::new); }
        private void start() {
            selected=session().state().cwd();
            goal.setText(current.goal);
            goal.setCaretPosition(0);
            terminal.setText("Simulated shell · F1 for commands\nTry pwd or ls -la\n");
            input.setText("");
            trace.setText("Run a pipeline to see each stream.");
            steps.setListData(current.guide.lines().toArray(String[]::new));
            steps.setSelectedIndex(0);
            tabs.setSelectedIndex(switch(current) {
                case JOBS, WEB -> 1;
                case SHELL -> 2;
                case STREAMS -> 3;
                default -> 0;
            });
            refresh();
            input.requestFocusInWindow();
        }
        private void save() {
            if (!session().solved()) return;
            progress.recordLinuxSkill(current.name());
            changed.run();
            refresh();
        }
        private void run(String command) {
            var before=session().state();
            var reply=session().run(command);
            terminal.append("$ "+command+"\n"+(reply.error()?"Error: ":"")+reply.output().stripTrailing()+"\n");
            if (terminal.getDocument().getLength()>32000) terminal.replaceRange("",0,10000);
            terminal.setCaretPosition(terminal.getDocument().getLength());
            trace.setText(String.join("\n\n",reply.trace()));
            trace.setCaretPosition(0);
            if (!reply.error() && command.equals(steps.getSelectedValue()) && steps.getSelectedIndex()+1<steps.getModel().getSize())
                steps.setSelectedIndex(steps.getSelectedIndex()+1);
            var state=session().state();
            if (!state.cwd().equals(before.cwd())) selected=state.cwd();
            else state.files().forEach((path,file) -> { if (!file.equals(before.files().get(path))) selected=path; });
            if (tabs.getSelectedIndex()!=5) {
                if (reply.trace().size()>1) tabs.setSelectedIndex(3);
                else if (command.matches("(ps|kill|systemctl|journalctl)\\b.*")) tabs.setSelectedIndex(1);
                else if (command.matches("(export|printenv)\\b.*")) tabs.setSelectedIndex(2);
                else tabs.setSelectedIndex(0);
            }
            refresh();
            input.setText("");
            input.requestFocusInWindow();
        }
        private void refresh() {
            var state=session().state();
            location.setText(state.cwd());
            location.setToolTipText(state.cwd());
            var nodes=new HashMap<String,DefaultMutableTreeNode>();
            state.files().forEach((path,file) -> {
                var node=new DefaultMutableTreeNode(new Node(path),file.directory());
                nodes.put(path,node);
                if (!path.equals(LinuxSandbox.ROOT)) nodes.get(path.substring(0,path.lastIndexOf('/'))).add(node);
            });
            tree.setModel(new DefaultTreeModel(nodes.get(LinuxSandbox.ROOT),true));
            for (int i=0;i<tree.getRowCount();i++) tree.expandRow(i);
            var path=new TreePath(nodes.getOrDefault(selected,nodes.get(state.cwd())).getPath());
            tree.setSelectionPath(path);
            tree.scrollPathToVisible(path);
            var jobs=new StringBuilder("Process tree · simulated CPU and memory\n");
            jobs.append(jobTree(state,0,"")).append("\nService · ").append(state.status())
                    .append("\nJournal\n").append(String.join("\n",state.journal()));
            processes.setText(jobs.toString());
            processes.setCaretPosition(0);
            var vars=new StringBuilder("PWD="+state.cwd()+"\n");
            state.env().forEach((key,value) -> vars.append(key).append('=').append(value).append('\n'));
            environment.setText(vars.toString());
            environment.setCaretPosition(0);
            boolean saved=progress.current().linuxSkills().contains(current.name());
            String message=saved ? "Recorded in Mastery → Linux skills" : session().solved() ? "Challenge complete · Save to Mastery"
                    : current==Mode.FREE ? "Choose a challenge to record a skill" : "Complete the goal to save this skill";
            result.setText(message);
            Availability.set(save,session().solved() && !saved,message);
            Availability.set(undo,session().canUndo(),"Make a change first.");
        }
        private String jobTree(LinuxSandbox.State state,int parent,String prefix) {
            var out=new StringBuilder();
            for (var job : state.jobs().values()) if (job.parent()==parent) {
                out.append(prefix).append(job.name()).append(" [").append(job.pid()).append("]  ")
                        .append(job.cpu()).append("% · ").append(job.memory()).append(" MiB\n");
                out.append(jobTree(state,job.pid(),prefix+"    "));
            }
            return out.toString();
        }
        private void inspect() {
            var file=session().state().files().get(selected);
            var text=selected+"\n"+file.permissions()+" · "+Integer.toOctalString(file.mode())+" · "+file.owner()
                    +"\nStudent access: "+(file.allows(4)?"read ":"")+(file.allows(2)?"write ":"")+(file.allows(1)?"execute":"");
            if (!file.directory()) text+="\n\n"+(file.allows(4)?file.content():"Read denied");
            detail.setText(text);
            detail.setCaretPosition(0);
        }
    }
}
