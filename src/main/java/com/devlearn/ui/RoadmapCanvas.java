package com.devlearn.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.*;
import java.util.List;

/** Native buttons retain focus and screen-reader support; only the connectors are painted. */
final class RoadmapCanvas extends JPanel {
    record Node(String id, String title, String status, String help, List<String> parents,
                Color color, Runnable open) {}
    private final Map<String, JButton> buttons = new LinkedHashMap<>();
    private List<Node> nodes = List.of();
    private boolean list;

    RoadmapCanvas() {
        super(null);
        setOpaque(false);
        setName("roadmap.canvas");
        getAccessibleContext().setAccessibleName("Learning path. Tab through topics and press Space to open.");
    }

    private int depth(Node node, Map<String, Node> index, Map<String, Integer> depths) {
        if (depths.containsKey(node.id())) return depths.get(node.id());
        depths.put(node.id(), 0);
        int level = 0;
        for (String id : node.parents()) {
            if (index.containsKey(id)) level = Math.max(level, 1 + depth(index.get(id), index, depths));
        }
        depths.put(node.id(), level);
        return level;
    }

    void render(List<Node> items, boolean asList, double scale, int size, int viewport, boolean fit) {
        removeAll();
        buttons.clear();
        nodes = items;
        list = asList;
        Map<String, Node> index = new HashMap<>();
        items.forEach(item -> index.put(item.id(), item));
        Map<String, Integer> depths = new HashMap<>();
        Map<Integer, Integer> rows = new HashMap<>();
        int columns = list ? 1 : 1 + items.stream().mapToInt(item -> depth(item, index, depths)).max().orElse(0);
        int cell = Math.max(30, (viewport - 28) / columns);
        boolean compact = fit && cell < 12 * size;
        int font = compact ? Math.min(size, Math.max(12, cell / 3)) : (int) Math.round(size * (list ? 1 : scale));
        int gap = list ? 0 : fit ? Math.min(cell / 4, 32) : 3 * font;
        int width = list ? Math.max(280, viewport - 44) : fit ? Math.min(cell - gap, size * 16) : font * 16;
        int height = 0;
        for (var item : items) {
            String caption = compact ? "<center>" + (item.id().startsWith("review:") ? "◇" : depths.get(item.id()) + 1)
                    + "<br>" + item.status().charAt(0) + "</center>"
                    : "<div style='width:" + (int)((width-36) * .75)
                    + "pt'><b>" + escape(item.title()) + "</b><br>" + escape(item.status()) + "</div>";
            var button = new JButton("<html>" + caption + "</html>");
            button.setName("map.node." + item.id());
            button.setFont(UIManager.getFont("Label.font").deriveFont((float) font));
            button.setForeground(item.color());
            button.setHorizontalAlignment(compact ? SwingConstants.CENTER : SwingConstants.LEFT);
            button.setMargin(compact ? new Insets(4,0,4,0) : new Insets(8, 8, 8, 8));
            button.getAccessibleContext().setAccessibleName(item.title() + " · " + item.status());
            button.getAccessibleContext().setAccessibleDescription(item.help());
            button.setToolTipText("<html><div style='width:240px'>" + escape(item.help()).replace("\n","<br>") + "</div></html>");
            button.addActionListener(e -> item.open().run());
            button.addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) {
                    button.scrollRectToVisible(new Rectangle(button.getSize()));
                }
            });
            buttons.put(item.id(), button);
            add(button);
            height = Math.max(height, button.getPreferredSize().height + 6);
        }
        int maxY = 0;
        for (var item : items) {
            int col = list ? 0 : depths.get(item.id());
            int row = rows.merge(col, 1, Integer::sum) - 1;
            int y = 10 + row * (height + 12);
            buttons.get(item.id()).setBounds(10 + col * (width + gap), y, width, height);
            maxY = Math.max(maxY, y + height);
        }
        setPreferredSize(new Dimension(20 + columns * width + (columns - 1) * gap, maxY + 10));
        revalidate();
        repaint();
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (list) return;
        var pen = (Graphics2D) g.create();
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setStroke(new BasicStroke(2));
        for (var node : nodes) {
            var to = buttons.get(node.id());
            for (String id : node.parents()) {
                var from = buttons.get(id);
                if (from == null) continue;
                int x = from.getX() + from.getWidth(), y = from.getY() + from.getHeight()/2;
                int end = to.getX(), mid = end - Math.min(18, (end-x)/2), target = to.getY() + to.getHeight()/2;
                pen.setColor(node.color());
                pen.drawPolyline(new int[]{x, mid, mid, end}, new int[]{y, y, target, target}, 4);
                pen.fillPolygon(new int[]{end-9, end, end-9}, new int[]{target-5, target, target+5}, 3);
            }
        }
        pen.dispose();
    }
}
