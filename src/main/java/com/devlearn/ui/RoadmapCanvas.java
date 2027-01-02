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
    private boolean vertical;

    RoadmapCanvas() {
        super(null);
        setOpaque(false);
        setName("roadmap.canvas");
        getAccessibleContext().setAccessibleName("Learning path. Use arrow keys or Tab to move and Space to open.");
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
        var focused = buttons.entrySet().stream().filter(e -> e.getValue().isFocusOwner())
                .map(Map.Entry::getKey).findFirst().orElse(null);
        removeAll();
        buttons.clear();
        nodes = items;
        list = asList;
        vertical = fit && !list;
        Map<String, Node> index = new HashMap<>();
        items.forEach(item -> index.put(item.id(), item));
        Map<String, Integer> depths = new HashMap<>();
        Map<Integer, Integer> rows = new HashMap<>();
        int levels = list ? 1 : 1 + items.stream().mapToInt(item -> depth(item, index, depths)).max().orElse(0);
        int font = list || fit ? size : Math.max(12, (int) Math.round(size * scale));
        int gap = list ? 0 : vertical ? 16 : 3 * font;
        int available = Math.max(120, viewport - 32);
        int columns = vertical ? Math.max(1, (available + gap) / (14 * font + gap)) : levels;
        int width = list || vertical ? (available + gap) / columns - gap : font * 16;
        int height = 0;
        for (var item : items) {
            String caption = "<div style='width:" + (int)((width-36) * .75)
                    + "pt'><b>" + escape(item.title()) + "</b><br>" + escape(item.status()) + "</div>";
            var button = new JButton("<html>" + caption + "</html>");
            button.setName("map.node." + item.id());
            button.setFont(UIManager.getFont("Label.font").deriveFont((float) font));
            button.setForeground(item.color());
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setMargin(new Insets(8, 8, 8, 8));
            button.getAccessibleContext().setAccessibleName(item.title() + " · " + item.status());
            button.getAccessibleContext().setAccessibleDescription(item.help());
            button.setToolTipText("<html><div style='width:240px'>" + escape(item.help()).replace("\n","<br>") + "</div></html>");
            button.addActionListener(e -> item.open().run());
            for (String key : List.of("UP", "DOWN", "LEFT", "RIGHT", "HOME", "END")) {
                button.registerKeyboardAction(e -> neighbor(button, key).requestFocusInWindow(),
                        KeyStroke.getKeyStroke(key), WHEN_FOCUSED);
            }
            button.addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) {
                    button.scrollRectToVisible(new Rectangle(button.getSize()));
                }
            });
            buttons.put(item.id(), button);
            add(button);
            height = Math.max(height, button.getPreferredSize().height + 6);
        }
        // Fit puts successive depths below one another. Wide branches wrap within their level.
        int[] starts = new int[levels];
        if (vertical) {
            int[] counts = new int[levels];
            for (var item : items) counts[depths.get(item.id())]++;
            for (int i = 1; i < levels; i++)
                starts[i] = starts[i-1] + Math.ceilDiv(counts[i-1], columns);
        }
        int maxY = 0;
        for (var item : items) {
            int level = list ? 0 : depths.get(item.id());
            int sibling = rows.merge(level, 1, Integer::sum) - 1;
            int col = vertical ? sibling % columns : level;
            int row = vertical ? starts[level] + sibling / columns : sibling;
            int y = 10 + row * (height + (vertical ? 32 : 12));
            buttons.get(item.id()).setBounds(10 + col * (width + gap), y, width, height);
            maxY = Math.max(maxY, y + height);
        }
        setPreferredSize(new Dimension(20 + columns * width + (columns - 1) * gap, maxY + 10));
        revalidate();
        repaint();
        if (focused != null && buttons.containsKey(focused)) buttons.get(focused).requestFocusInWindow();
    }

    String centerNode() {
        Rectangle area = getVisibleRect();
        return buttons.entrySet().stream().filter(e -> area.intersects(e.getValue().getBounds()))
                .min(Comparator.comparingDouble(e -> {
                    Rectangle r = e.getValue().getBounds();
                    return Point.distanceSq(area.getCenterX(), area.getCenterY(), r.getCenterX(), r.getCenterY());
                })).map(Map.Entry::getKey).orElse(null);
    }

    void reveal(String id) {
        var button = buttons.get(id);
        if (button != null) scrollRectToVisible(button.getBounds());
    }

    JButton neighbor(JButton current, String key) {
        var order = Comparator.comparingInt(JButton::getY).thenComparingInt(JButton::getX);
        if (key.equals("HOME")) return Collections.min(buttons.values(), order);
        if (key.equals("END")) return Collections.max(buttons.values(), order);
        boolean horizontal = key.equals("LEFT") || key.equals("RIGHT");
        int direction = key.equals("LEFT") || key.equals("UP") ? -1 : 1;
        return buttons.values().stream().filter(b -> direction * (horizontal
                        ? b.getX() - current.getX() : b.getY() - current.getY()) > 0)
                .min(Comparator.comparingInt((JButton b) -> Math.abs(horizontal
                                ? b.getX() - current.getX() : b.getY() - current.getY()))
                        .thenComparingInt(b -> Math.abs(horizontal
                                ? b.getY() - current.getY() : b.getX() - current.getX())))
                .orElse(current);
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
                pen.setColor(node.color());
                if (vertical) {
                    int x = from.getX() + from.getWidth()/2, y = from.getY() + from.getHeight();
                    int end = to.getX() + to.getWidth()/2, target = to.getY();
                    if (target - y > 32) {
                        // Route past intervening rows in the left gutter, never through a caption.
                        pen.drawPolyline(new int[]{x,x,4,4,end,end},
                                new int[]{y,y+12,y+12,target-14,target-14,target}, 6);
                    } else {
                        pen.drawPolyline(new int[]{x,x,end,end}, new int[]{y,y+14,y+14,target}, 4);
                    }
                    pen.fillPolygon(new int[]{end-5,end,end+5}, new int[]{target-9,target,target-9}, 3);
                    continue;
                }
                int x = from.getX() + from.getWidth(), y = from.getY() + from.getHeight()/2;
                int end = to.getX(), mid = end - Math.min(18, (end-x)/2), target = to.getY() + to.getHeight()/2;
                pen.drawPolyline(new int[]{x, mid, mid, end}, new int[]{y, y, target, target}, 4);
                pen.fillPolygon(new int[]{end-9, end, end-9}, new int[]{target-5, target, target+5}, 3);
            }
        }
        pen.dispose();
    }
}
