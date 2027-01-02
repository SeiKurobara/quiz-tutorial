package com.devlearn.ui;

import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoadmapCanvasTest {
    @Test void zoomKeepsTheCurrentSectionVisible() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var canvas = new RoadmapCanvas();
            var viewport = new JViewport();
            viewport.setView(canvas);
            viewport.setExtentSize(new Dimension(600, 320));
            var nodes = new ArrayList<RoadmapCanvas.Node>();
            for (int i = 0; i < 10; i++)
                nodes.add(new RoadmapCanvas.Node("n" + i, "Module " + i, "Available", "Help",
                        i == 0 ? List.of() : List.of("n" + (i - 1)), Color.BLACK, () -> {}));
            canvas.render(nodes, false, 1, 16, 600, false);
            viewport.setViewSize(canvas.getPreferredSize());
            viewport.setViewPosition(new Point(1650, 0));
            var anchor = canvas.centerNode();
            assertThat(anchor).isEqualTo("n6");
            canvas.render(nodes, false, 1.6, 16, 600, false);
            viewport.setViewSize(canvas.getPreferredSize());
            canvas.reveal(anchor);
            assertThat(viewport.getViewRect().contains(canvas.getComponent(6).getBounds())).isTrue();
        });
    }

    @Test void fitWrapsBranchesAndPreservesNamesAndKeyboardRoutes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var canvas = new RoadmapCanvas();
            var nodes = new ArrayList<RoadmapCanvas.Node>();
            for (int i = 0; i < 21; i++) {
                var parents = i == 0 ? List.<String>of() : List.of("n" + Math.min(i - 1, 15));
                nodes.add(new RoadmapCanvas.Node("n" + i, "Module " + i + " & practice", "Locked · 0/4",
                        "Prerequisites", parents, Color.BLACK, () -> {}));
            }
            for (int width : new int[]{640, 418, 1024}) {
                canvas.render(nodes, false, 1, 18, width, true);
                assertThat(canvas.getPreferredSize().width).isLessThanOrEqualTo(width);
                for (int i = 0; i < nodes.size(); i++) {
                    var button = (JButton) canvas.getComponent(i);
                    assertThat(button.getText()).contains("Module " + i + " &amp; practice", "Locked · 0/4");
                    assertThat(button.getHeight()).isGreaterThanOrEqualTo(button.getPreferredSize().height);
                    for (int j = 0; j < i; j++)
                        assertThat(button.getBounds().intersects(canvas.getComponent(j).getBounds())).isFalse();
                }
                var first = (JButton) canvas.getComponent(0);
                assertThat(first.getActionForKeyStroke(KeyStroke.getKeyStroke("DOWN"))).isNotNull();
                assertThat(canvas.neighbor(first, "DOWN")).isSameAs(canvas.getComponent(1));
                var last = canvas.neighbor(first, "END");
                assertThat(last).isSameAs(canvas.getComponent(20));
                assertThat(canvas.neighbor(last, "HOME")).isSameAs(first);
                var branch = (JButton) canvas.getComponent(16);
                if (width >= 640)
                    assertThat(canvas.neighbor(branch, "RIGHT")).isSameAs(canvas.getComponent(17));
                else assertThat(canvas.neighbor(branch, "DOWN")).isSameAs(canvas.getComponent(17));
            }
        });
    }
}
