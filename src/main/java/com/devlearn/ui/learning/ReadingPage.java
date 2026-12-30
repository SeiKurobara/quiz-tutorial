package com.devlearn.ui.learning;

import javax.swing.*;
import javax.swing.text.JTextComponent;
import java.awt.*;

/** Measures wrapped paragraphs at the viewport width, including inside cards. */
public final class ReadingPage extends JPanel implements Scrollable {
    private int columnWidth = Integer.MAX_VALUE;

    public void setColumnWidth(int width) {
        columnWidth = width;
        revalidate();
    }

    @Override public Insets getInsets() {
        Insets in = super.getInsets();
        int extra = Math.max(0, getWidth() - columnWidth) / 2;
        return new Insets(in.top, in.left + extra, in.bottom, in.right + extra);
    }
    public ReadingPage() {
        super(new Stack(14));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(2, 2, 16, 10));
    }

    @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension(650, 450); }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
    @Override public int getScrollableUnitIncrement(Rectangle r, int axis, int direction) { return 22; }
    @Override public int getScrollableBlockIncrement(Rectangle r, int axis, int direction) {
        return Math.max(22, r.height - 40);
    }

    public static final class Pair extends GridLayout {
        public Pair() {
            super(1, 2, 10, 8);
        }

        private int heightAt(Container parent, int width) {
            setRows(width < superWidth(parent) ? 2 : 1);
            return preferredLayoutSize(parent).height;
        }

        private int superWidth(Container parent) {
            int longest = Math.max(parent.getComponent(0).getPreferredSize().width,
                    parent.getComponent(1).getPreferredSize().width);
            return 2 * longest + getHgap();
        }
    }

    public record Stack(int gap) implements LayoutManager {
        @Override public void addLayoutComponent(String name, Component component) {}
        @Override public void removeLayoutComponent(Component component) {}
        @Override public Dimension minimumLayoutSize(Container parent) { return new Dimension(); }
        @Override public Dimension preferredLayoutSize(Container parent) {
            return measure(parent, parent.getWidth() > 0 ? parent.getWidth() : 650, false);
        }
        @Override public void layoutContainer(Container parent) {
            measure(parent, parent.getWidth(), true);
        }

        private Dimension measure(Container parent, int width, boolean layout) {
            Insets in = parent.getInsets();
            int available = Math.max(1, width - in.left - in.right);
            int y = in.top;
            for (Component child : parent.getComponents()) {
                if (!child.isVisible()) continue;
                if (y > in.top) y += gap;
                int height;
                if (child instanceof Container box && box.getLayout() instanceof Stack stack) {
                    height = stack.measure(box, available, false).height;
                } else if (child instanceof Container row && row.getLayout() instanceof Pair pair) {
                    height = pair.heightAt(row, available);
                } else {
                    if (child instanceof JTextComponent text && text.getWidth() != available) {
                        text.setSize(available, Short.MAX_VALUE);
                    }
                    height = child.getPreferredSize().height;
                }
                if (layout) child.setBounds(in.left, y, available, height);
                y += height;
            }
            return new Dimension(width, y + in.bottom);
        }
    }
}
