package com.devlearn.ui;

import com.devlearn.practice.GitSandbox.*;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/** Newest first. Reserve a lane until its pending parent is drawn. */
final class GitGraph extends JList<Commit> {
    private record Edge(int row, int from, int to) {}
    private final List<Edge> edges = new ArrayList<>();
    private int[] lanes = {};
    private int columns, spacing;
    private State state;
    private boolean server;
    private java.util.Set<Integer> reachable = java.util.Set.of();

    GitGraph() {
        setName("git.graph");
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        getAccessibleContext().setAccessibleName("Commit graph, newest first. Select a commit to inspect its changes.");
        setCellRenderer((list, commit, row, selected, focus) -> {
            var panel = new JPanel(new GridLayout(2,1));
            panel.setBackground(selected ? getSelectionBackground() : getBackground());
            var color = selected ? getSelectionForeground() : getForeground();
            var title = new JLabel(commit.label() + "   " + commit.message());
            title.setFont(getFont().deriveFont(Font.BOLD));
            title.setForeground(color);
            String refs = server ? String.join("   ·   ",state.remote().server().keySet().stream()
                    .filter(b -> state.remote().server().get(b)==commit.id()).sorted().toList())
                    : String.join("   ·   ", state.refs(commit.id()));
            String parent = switch (commit.parents().size()) {
                case 0 -> "Root commit";
                case 1 -> "Parent: C" + commit.parents().getFirst();
                default -> "Parents: C" + commit.parents().getFirst() + ", C" + commit.parents().getLast();
            };
            var info = new JLabel(!reachable.contains(commit.id()) ? "Unreferenced · " + parent : refs.isEmpty() ? parent : refs);
            info.setForeground(selected || refs.isEmpty() || UIManager.getBoolean("DevLearn.contrast")
                    ? color : CourseBanner.accent("git"));
            info.setFont(getFont());
            panel.add(title);
            panel.add(info);
            panel.setBorder(BorderFactory.createEmptyBorder(1, (columns + 1) * spacing, 1, 8));
            panel.getAccessibleContext().setAccessibleName(title.getText() + " " + refs + " parents " + commit.parents());
            return panel;
        });
    }

    void display(State snapshot) {
        display(snapshot,false);
    }

    void display(State snapshot, boolean server) {
        this.server = server;
        state = snapshot;
        reachable = server ? state.remote().published(state) : state.reachable();
        var commits = state.commits().reversed().stream().filter(c -> server ? reachable.contains(c.id())
                : !state.remote().unfetched().contains(c.id())).toList();
        var pending = new ArrayList<Integer>();
        edges.clear();
        lanes = new int[commits.size()];
        for (int row = 0; row < commits.size(); row++) {
            var commit = commits.get(row);
            int lane = reserve(pending,commit.id());
            lanes[row] = lane;
            for (int i = 0; i < pending.size(); i++) {
                if (i != lane && pending.get(i) != -1) edges.add(new Edge(row,i,i));
            }
            pending.set(lane,-1);
            for (int parent : commit.parents()) {
                if (!pending.contains(parent) && pending.get(lane) == -1) pending.set(lane,parent);
                edges.add(new Edge(row,lane,reserve(pending,parent)));
            }
        }
        columns = pending.size();
        setListData(commits.toArray(Commit[]::new));
        scale(0);
        setSelectedValue(server ? commits.getFirst() : state.head(),false);
        ensureIndexIsVisible(getSelectedIndex());
    }

    private static int reserve(List<Integer> pending, int id) {
        if (!pending.contains(id)) {
            int slot = pending.indexOf(-1);
            if (slot == -1) pending.add(id);
            else pending.set(slot,id);
        }
        return pending.indexOf(id);
    }

    void scale(int delta) {
        int size = Math.clamp(getFont().getSize()+delta,12,24);
        setFont(getFont().deriveFont((float)size));
        spacing = size + 10;
        setFixedCellHeight(2 * getFontMetrics(getFont()).getHeight() + 4);
        ensureIndexIsVisible(getSelectedIndex());
        repaint();
    }

    private Color ink(int lane, int row) {
        if (isSelectedIndex(row)) return getSelectionForeground();
        if (UIManager.getBoolean("DevLearn.contrast")) return getForeground();
        return CourseBanner.accent(switch (lane % 4) {
            case 0 -> "git";
            case 1 -> "docker";
            case 2 -> "linux";
            default -> "llm";
        });
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setStroke(new BasicStroke(2.5f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            int h = getFixedCellHeight();
            for (var edge : edges) {
                int x = (edge.from()+1)*spacing, y = edge.row()*h + h/2;
                int end = (edge.to()+1)*spacing;
                g.setColor(ink(edge.to(),edge.row()));
                var path = new Path2D.Double();
                path.moveTo(x,y);
                path.curveTo(x,y+h/3,end,y+h/6,end,y+h/2);
                g.draw(path);
                g.setColor(ink(edge.to(),edge.row()+1));
                g.drawLine(end,(edge.row()+1)*h,end,y+h);
            }
            for (int row = 0; row < lanes.length; row++) {
                int x = (lanes[row]+1)*spacing, y = row*h+h/2;
                g.setColor(ink(lanes[row],row));
                g.fillOval(x-6,y-6,12,12);
                if (!server && state.head().equals(getModel().getElementAt(row))) g.drawOval(x-10,y-10,20,20);
            }
        } finally { g.dispose(); }
    }

}
