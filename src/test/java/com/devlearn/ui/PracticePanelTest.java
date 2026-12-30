package com.devlearn.ui;

import com.devlearn.model.UserProgress;
import com.devlearn.practice.PracticeService;
import com.devlearn.repository.ProgressRepository;
import com.devlearn.service.ProgressService;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class PracticePanelTest {
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path profile;
    @Test void onlySolvedCommandsNotifyProgressAndResetPreservesCompletion() throws Exception {
        var service = new PracticeService();
        var changes = new AtomicInteger();
        try (var progress = new ProgressService(new ProgressRepository() {
            public UserProgress load() { return UserProgress.empty(); }
            public void save(UserProgress progress) {}
            public void reset() {}
        })) {
            SwingUtilities.invokeAndWait(() -> {
                var panel = new PracticePanel(service, progress, changes::incrementAndGet, 16,
                        new com.devlearn.repository.local.ExperimentHistory(profile));
                panel.openExercise("docker-4");
                var input = (JTextField) find(panel, "practice.input");
                var output = (JTextArea) find(panel, "practice.output");
                var status = (JLabel) find(panel, "practice.status");
                ((JButton) find(panel, "practice.hint")).doClick(0);
                assertThat(output.getText()).contains("Hint: Use docker start web");
                input.setText("docker start missing");
                input.postActionEvent();
                assertThat(output.getText()).contains("Error:");
                assertThat(changes.get()).isZero();
                input.setText("docker start web");
                ((JButton) find(panel, "practice.run")).doClick(0);
                assertThat(progress.current().exercises()).containsExactly("docker-4");
                assertThat(changes.get()).isOne();
                ((JButton) find(panel, "practice.reset")).doClick(0);
                assertThat(output.getText()).doesNotContain("Hint:", "Error:");
                assertThat(status.getText()).isEqualTo("Completed");
                panel.openExercise("linux-1");
                assertThat(status.getText()).isEqualTo("Ready");
            });
        }
    }

    private Component find(Container parent, String name) {
        for (Component child : parent.getComponents()) {
            if (name.equals(child.getName())) return child;
            if (child instanceof Container container) {
                var match = find(container, name);
                if (match != null) return match;
            }
        }
        return null;
    }
}
