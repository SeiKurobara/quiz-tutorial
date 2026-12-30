package com.devlearn.ui;

import com.devlearn.repository.local.ExperimentHistory;
import com.devlearn.visual.LocalExperiment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static javax.swing.SwingUtilities.invokeAndWait;

class ExperimentPanelIT {
    private JFrame window;
    private JTabbedPane tabs;

    @Test void offlineRetrievalFeedsAnExplicitComparisonAndSave(@TempDir Path dir) throws Exception {
        var history = new ExperimentHistory(dir);
        var client = mock(LocalExperiment.class);
        when(client.discover()).thenReturn(new LocalExperiment.Inventory(List.of("Fixture A","Fixture B"),List.of("Fixture embed"),"Simulated inventory"));
        when(client.run(anyString(),anyString(),any())).thenAnswer(call -> {
            assertThat(SwingUtilities.isEventDispatchThread()).isFalse();
            assertThat((String)call.getArgument(1)).contains("git switch -c topic").doesNotContain("Docker");
            return "Simulated response for layout review";
        });
        try {
            invokeAndWait(() -> {
                com.devlearn.config.ThemeConfig.apply(true,18,false);
                window = new JFrame("Lab preview · test fixtures");
                window.setContentPane(new ExperimentPanel(client,history));
                window.setSize(800,520);
                window.setVisible(true);
                tabs = (JTabbedPane)find(window,"lab.tabs");
                tabs.setSelectedIndex(1);
            });
            action("rank");
            capture("retrieval");
            verifyNoInteractions(client);
            action("discover");
            invokeAndWait(() -> button("use").doClick(0));
            invokeAndWait(() -> ((JComboBox<?>)find(window,"lab.second")).setSelectedIndex(2));
            action("run");
            verify(client,times(2)).run(anyString(),anyString(),any());
            assertThat(history.load()).isEmpty();
            capture("comparison");
            action("save");
            assertThat(history.load()).singleElement().asString().contains("Fixture A","Fixture B","git switch");
            invokeAndWait(() -> tabs.setSelectedIndex(3));
            action("load");
            capture("history");
        } finally {
            invokeAndWait(() -> { if (window != null) window.dispose(); });
        }
    }

    private void action(String name) throws Exception {
        var ready = new CountDownLatch(1);
        invokeAndWait(() -> {
            button("discover").addPropertyChangeListener("enabled", e -> {
                if (Boolean.TRUE.equals(e.getNewValue())) ready.countDown();
            });
            assertThat(button(name).isEnabled()).isTrue();
            button(name).doClick(0);
        });
        assertThat(ready.await(10,TimeUnit.SECONDS)).as(name).isTrue();
    }

    private JButton button(String name) { return (JButton)find(window,"lab."+name); }

    private Component find(Container container, String id) {
        for (var c : container.getComponents()) {
            if (id.equals(c.getName())) return c;
            if (c instanceof Container nested) {
                var match = find(nested,id);
                if (match != null) return match;
            }
        }
        return null;
    }

    private void capture(String name) throws Exception {
        if (!Boolean.getBoolean("devlearn.captureScreenshots")) return;
        var image = new BufferedImage(800,520,BufferedImage.TYPE_INT_RGB);
        invokeAndWait(() -> {
            window.validate();
            var g = image.createGraphics();
            try { window.printAll(g); } finally { g.dispose(); }
        });
        ImageIO.write(image,"png",Files.createDirectories(Path.of("target/screenshots")).resolve("lab-"+name+".png").toFile());
    }
}
