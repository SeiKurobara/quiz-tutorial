package com.devlearn.ui;

import com.devlearn.practice.DockerSandbox;
import com.devlearn.practice.DockerSandbox.Mode;
import com.devlearn.service.ProgressService;
import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.*;
import java.util.EnumMap;
import java.util.Locale;

/** Shared within one window, independent of graded practice and any installed engine. */
final class DockerLab {
    private static final String HELP="""
            The client sends commands to an in-memory engine. No Docker installation, network or host files are used.

            Images → containers
            docker images
            edit index.html "My page"
            docker build -t site:v1 .
            docker run -d --name site -p 8080:80 site:v1
            The fixed Dockerfile copies the current page. Rebuilding a tag does not replace an existing container's image. EXPOSE does not publish a port.

            Lifecycle
            docker create --name web nginx:alpine
            docker start web · docker stop web
            docker restart web · docker rm web
            docker ps · docker ps -a
            docker inspect web · docker logs web · docker port web
            Stop before removal. Only running containers reserve host ports. Use host:container order. Nginx listens on 80 and Redis on 6379.

            Networks
            docker network create app
            docker network connect app web
            docker run -d --name cache --network app redis:alpine
            probe web cache:6379
            docker network inspect app
            docker network disconnect app web
            A custom network enables lookup by name. Use the internal port between containers. A published host port is not required.

            Persistence
            docker volume create store
            docker run -d --name db -v store:/data redis:alpine
            write db "Remember me"
            read db
            docker volume inspect store
            Without a mount the simulated note is discarded on removal. Reattach a named volume to read it again. Both network and volume accept ls and rm NAME.

            Limits
            docker run -d --name web --memory 128m --cpus 0.5 nginx:alpine
            docker stats --no-stream
            This example shows configured limits, not measured utilization. Use 6m–8192m and 0.01–8 CPUs.

            Compose
            docker compose config · docker compose up -d
            docker compose ps · docker compose logs
            docker compose down · docker compose down -v
            The fixed demo starts cache before web. Down keeps named data unless -v is supplied.

            Lab shortcuts: edit, probe, read and write. Use one command per line. Failed changes roll back. Undo restores up to 50 changes. Each scenario permits 24 images, containers, volumes and networks each.
            """;
    private final EnumMap<Mode,DockerSandbox> sessions=new EnumMap<>(Mode.class);
    private final ProgressService progress;
    private final Runnable changed;
    private Mode current=Mode.FREE;

    DockerLab(ProgressService progress,Runnable changed) { this.progress=progress; this.changed=changed; }
    void resetProgress() { sessions.clear(); current=Mode.FREE; }
    void openSkill(Component owner,Mode mode) { current=mode; open(owner); }
    void open(Component owner) {
        var parent=SwingUtilities.getWindowAncestor(owner);
        var dialog=new JDialog(parent,"Docker Visual Lab · In-memory engine",Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        var workspace=new Workspace();
        dialog.setContentPane(workspace);
        var root=dialog.getRootPane();
        Availability.install(root);
        root.registerKeyboardAction(e -> dialog.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        root.registerKeyboardAction(e -> workspace.tabs.setSelectedIndex(4),KeyStroke.getKeyStroke("F1"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setMinimumSize(new Dimension(820,520));
        dialog.setSize(Math.min(1140,parent.getWidth()-32),Math.min(750,parent.getHeight()-32));
        dialog.setLocationRelativeTo(parent);
        SwingUtilities.invokeLater(workspace.input::requestFocusInWindow);
        dialog.setVisible(true);
    }

    private static JTextArea text(String id) {
        var area=new JTextArea();
        area.setName("docker."+id);
        area.getAccessibleContext().setAccessibleName("Docker "+id);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setMargin(new Insets(6,8,6,8));
        return area;
    }
    private static JButton button(String label,Runnable task) {
        var b=new JButton(label);
        b.setName("docker."+label.toLowerCase(Locale.ROOT));
        b.addActionListener(e -> task.run());
        return b;
    }

    private final class Workspace extends JPanel {
        private final JTextArea terminal=text("terminal"),goal=text("goal"),detail=text("detail"),
                layers=text("layers"),compose=text("compose");
        private final JTextField input=new JTextField();
        private final JTabbedPane tabs=new JTabbedPane();
        private final JLabel summary=new JLabel(),result=new JLabel();
        private final JList<String> containers=new JList<>(),steps=new JList<>();
        private final JComboBox<String> images=new JComboBox<>();
        private final JTree topology=new JTree();
        private final JButton undo=button("Undo",() -> run("undo"));
        private final JButton save=button("Save skill",this::save);
        private final JButton start=control("Start"),stop=control("Stop"),remove=control("Remove");

        Workspace() {
            super(new BorderLayout(8,8));
            setBorder(BorderFactory.createEmptyBorder(12,14,12,14));
            var modes=new JComboBox<>(Mode.values());
            modes.setSelectedItem(current);
            modes.setName("docker.mode");
            modes.getAccessibleContext().setAccessibleName("Docker sandbox or challenge");
            modes.addActionListener(e -> { current=(Mode)modes.getSelectedItem(); begin(); });
            var bar=new JPanel(new BorderLayout(8,0));
            bar.add(modes,BorderLayout.WEST);
            bar.add(summary);
            var actions=new JPanel(new GridLayout(1,3,4,0));
            actions.add(undo);
            actions.add(button("Reset",() -> { session().reset(); begin(); }));
            actions.add(button("Guide",() -> tabs.setSelectedIndex(5)));
            bar.add(actions,BorderLayout.EAST);
            add(bar,BorderLayout.NORTH);

            var console=new JPanel(new BorderLayout(6,6));
            goal.setRows(4);
            console.add(new JScrollPane(goal),BorderLayout.NORTH);
            terminal.setFont(new Font(Font.MONOSPACED,Font.PLAIN,getFont().getSize()));
            console.add(new JScrollPane(terminal));
            var entry=new JPanel(new BorderLayout(4,0));
            input.setName("docker.input");
            input.getAccessibleContext().setAccessibleName("Simulated Docker command");
            input.setFont(terminal.getFont());
            input.addActionListener(e -> run(input.getText()));
            entry.add(new JLabel("$"),BorderLayout.WEST);
            entry.add(input);
            entry.add(button("Run",() -> run(input.getText())),BorderLayout.EAST);
            console.add(entry,BorderLayout.SOUTH);

            containers.setName("docker.containers");
            containers.getAccessibleContext().setAccessibleName("Containers, select to inspect");
            containers.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            var renderer=new DefaultListCellRenderer();
            containers.setCellRenderer((list,name,row,selected,focus) -> {
                var c=session().state().containers().get(name);
                String label=c==null?name:name+"   ·   "+c.status()+"   ·   "+c.ports();
                return renderer.getListCellRendererComponent(list,label,row,selected,focus);
            });
            containers.addListSelectionListener(e -> inspect());
            var list=new JSplitPane(JSplitPane.VERTICAL_SPLIT,new JScrollPane(containers),new JScrollPane(detail));
            list.setDividerLocation(120);
            list.setResizeWeight(.35);
            var controls=new JPanel(new GridLayout(1,3,4,0));
            controls.add(start); controls.add(stop); controls.add(remove);
            var engine=new JPanel(new BorderLayout(4,4));
            engine.add(list);
            engine.add(controls,BorderLayout.SOUTH);
            tabs.setName("docker.tabs");
            tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
            tabs.addTab("Containers",engine);
            topology.setName("docker.topology");
            topology.getAccessibleContext().setAccessibleName("Virtual networks, ports and volumes");
            tabs.addTab("Connections",new JScrollPane(topology));
            var build=new JPanel(new BorderLayout(4,4));
            images.setName("docker.images");
            images.getAccessibleContext().setAccessibleName("Local image");
            images.addActionListener(e -> inspectImage());
            build.add(images,BorderLayout.NORTH);
            build.add(new JScrollPane(layers));
            tabs.addTab("Images",build);
            tabs.addTab("Compose",new JScrollPane(compose));
            var commands=text("commands");
            commands.setText(HELP);
            commands.setCaretPosition(0);
            tabs.addTab("Commands",new JScrollPane(commands));
            var guide=new JPanel(new BorderLayout(4,4));
            var instructions=text("instructions");
            instructions.setRows(3);
            instructions.setText("Load a step, then press Enter. Check the terminal and inspect the engine after each change. F1 explains the commands.");
            instructions.setCaretPosition(0);
            guide.add(new JScrollPane(instructions),BorderLayout.NORTH);
            steps.setName("docker.steps");
            steps.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            steps.getAccessibleContext().setAccessibleName("Worked command sequence");
            guide.add(new JScrollPane(steps));
            guide.add(button("Load step",() -> {
                if (steps.getSelectedValue()!=null) input.setText(steps.getSelectedValue());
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
            result.setName("docker.result");
            footer.add(result);
            footer.add(save,BorderLayout.EAST);
            add(footer,BorderLayout.SOUTH);
            begin();
        }
        private DockerSandbox session() { return sessions.computeIfAbsent(current,DockerSandbox::new); }
        private JButton control(String label) {
            String op=label.equals("Remove")?"rm":label.toLowerCase(Locale.ROOT);
            return button(label,() -> run("docker "+op+" "+containers.getSelectedValue()));
        }
        private void begin() {
            goal.setText(current.goal);
            goal.setCaretPosition(0);
            terminal.setText("Simulated Docker client · F1 for commands\nTry docker ps -a or docker images\n");
            input.setText("");
            steps.setListData(current.guide.lines().toArray(String[]::new));
            steps.setSelectedIndex(0);
            tabs.setSelectedIndex(switch(current) {
                case NETWORK, STORAGE -> 1;
                case BUILD -> 2;
                case STACK, INCIDENT -> 3;
                default -> 0;
            });
            refresh(null,null);
            input.requestFocusInWindow();
        }
        private void save() {
            if (!session().solved()) return;
            progress.recordDockerSkill(current.name());
            changed.run();
            refresh(containers.getSelectedValue(),(String)images.getSelectedItem());
        }
        private void run(String command) {
            var previous=session().state();
            String output=session().run(command);
            terminal.append("$ "+command+"\n"+output+"\n");
            if (terminal.getDocument().getLength()>32000) terminal.replaceRange("",0,10000);
            terminal.setCaretPosition(terminal.getDocument().getLength());
            if (!output.startsWith("Error:") && command.equals(steps.getSelectedValue()) && steps.getSelectedIndex()+1<steps.getModel().getSize())
                steps.setSelectedIndex(steps.getSelectedIndex()+1);
            var state=session().state();
            String selected=containers.getSelectedValue(),image=(String)images.getSelectedItem();
            for (var e : state.containers().entrySet()) if (!e.getValue().equals(previous.containers().get(e.getKey()))) selected=e.getKey();
            for (var e : state.images().entrySet()) if (!e.getValue().equals(previous.images().get(e.getKey()))) image=e.getKey();
            refresh(selected,image);
            input.setText("");
            input.requestFocusInWindow();
        }
        private void inspect() {
            String selected=containers.getSelectedValue();
            var c=selected==null?null:session().state().containers().get(selected);
            detail.setText(c==null?"Select a container or create one with docker run.":selected+"\n"+c.describe());
            detail.setCaretPosition(0);
            Availability.set(start,c!=null && !c.running(),c==null?"Select a container.":"Already running.");
            Availability.set(stop,c!=null && c.running(),"Select a running container.");
            Availability.set(remove,c!=null && !c.running(),"Select a stopped or created container.");
        }
        private void inspectImage() {
            var tag=(String)images.getSelectedItem();
            if (tag==null) return;
            var state=session().state();
            layers.setText("Selected image · bottom to top\n"+state.images().get(tag).layers()
                    +"\n\nBuild context · index.html\n"+state.page()+"\n\nDockerfile\n"+DockerSandbox.DOCKERFILE);
            layers.setCaretPosition(0);
        }
        private void refresh(String selected,String image) {
            var state=session().state();
            long running=state.containers().values().stream().filter(DockerSandbox.Container::running).count();
            summary.setText(running+" running · "+state.images().size()+" images");
            containers.setListData(state.containers().keySet().toArray(String[]::new));
            if (selected!=null && state.containers().containsKey(selected)) containers.setSelectedValue(selected,true);
            else if (!state.containers().isEmpty()) containers.setSelectedIndex(0);
            inspect();
            images.setModel(new DefaultComboBoxModel<>(state.images().keySet().toArray(String[]::new)));
            if (image!=null && state.images().containsKey(image)) images.setSelectedItem(image);
            inspectImage();
            var root=new DefaultMutableTreeNode("Docker client → in-memory engine");
            for (String network : state.networks()) {
                var node=new DefaultMutableTreeNode(network+(network.equals("bridge")?" · default":" · name discovery"));
                state.containers().forEach((name,c) -> {
                    if (c.networks().contains(network)) node.add(new DefaultMutableTreeNode(name+" · "+c.status()+" · "+c.ports()));
                });
                root.add(node);
            }
            state.volumes().forEach((name,note) -> {
                var node=new DefaultMutableTreeNode("Volume: "+name+" · note: "+(note.isEmpty()?"(empty)":note));
                state.containers().forEach((key,c) -> {
                    if (c.volume().equals(name)) node.add(new DefaultMutableTreeNode(key+":/data"));
                });
                root.add(node);
            });
            topology.setModel(new DefaultTreeModel(root));
            for (int i=0;i<topology.getRowCount();i++) topology.expandRow(i);
            var services=new StringBuilder("demo · cache starts before web\n");
            state.containers().forEach((key,c) -> { if (c.compose()) services.append(key+" · "+c.status()+" · "+c.ports()+"\n"); });
            compose.setText(services+"\ncompose.yaml\n"+DockerSandbox.COMPOSE);
            compose.setCaretPosition(0);
            boolean saved=progress.current().dockerSkills().contains(current.name());
            String status=saved?"Recorded in Mastery → Docker skills":session().solved()?"Challenge complete · Save to Mastery"
                    :current==Mode.FREE?"Choose a challenge to record a skill":"Complete the goal to save this skill";
            result.setText(status);
            Availability.set(save,session().solved() && !saved,status);
            Availability.set(undo,session().canUndo(),"Make a change first.");
        }
    }
}
