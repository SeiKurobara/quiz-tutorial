package com.devlearn.ui;

import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;
import com.devlearn.repository.ProgressRepository;
import com.devlearn.repository.local.JsonQuizRepository;
import com.devlearn.service.ProgressService;
import com.devlearn.service.QuizService;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class QuizzesPanelTest {
    @Test
    void navigatesReviewsAndRecordsOncePerSubmission() throws Exception {
        var quizzes = new QuizService(new JsonQuizRepository());
        var repository = mock(ProgressRepository.class);
        when(repository.load()).thenReturn(UserProgress.empty());
        try (var progress = new ProgressService(repository)) {
            var changes = new AtomicInteger();
            SwingUtilities.invokeAndWait(() -> {
                var panel = new QuizzesPanel(quizzes, progress, changes::incrementAndGet, 18);
                panel.setSize(650, 450);
                click(panel, "start.linux");
                click(panel, "option.1");
                click(panel, "next");
                click(panel, "previous");
                assertThat(find(panel, "option.1", AbstractButton.class).isSelected()).isTrue();
                click(panel, "next");
                click(panel, "next");
                find(panel, "answer", JTextField.class).setText("cd");
                click(panel, "next");
                click(panel, "previous");
                assertThat(find(panel, "answer", JTextField.class).getText()).isEqualTo("cd");
                click(panel, "next");
                find(panel, "answer", JTextField.class).setText("mkdir docs");
                click(panel, "next");
                click(panel, "option.1");
                click(panel, "option.3");
                JButton submit = find(panel, "submit", JButton.class);
                submit.doClick(0);
                submit.doClick(0);
                assertThat(find(panel, "score", JLabel.class).getText()).contains("4/5", "80%");
                click(panel, "review");
                click(panel, "next");
                assertThat(find(panel, "response", JTextArea.class).getText()).contains("Unanswered");
                assertThat(find(panel, "explanation", JTextArea.class).getText()).contains("-A");
                click(panel, "retry");
                assertThat(find(panel, "option.1", AbstractButton.class).isSelected()).isFalse();
                for (int i = 0; i < 4; i++) click(panel, "next");
                click(panel, "submit");
                assertThat(progress.current().attempts()).extracting(QuizAttempt::correct).containsExactly(4, 0);
                assertThat(progress.current().attempts()).extracting(a -> UUID.fromString(a.id())).doesNotHaveDuplicates();
                assertThat(changes).hasValue(2);
                panel.reset();
                click(panel, "start.docker");
                assertThat(find(panel, "title", JLabel.class).getText()).isEqualTo("Docker");
            });
        }
    }

    private static void click(Container panel, String name) {
        find(panel, name, AbstractButton.class).doClick(0);
    }

    private static <T> T find(Container panel, String name, Class<T> type) {
        for (Component child : panel.getComponents()) {
            if (("quiz." + name).equals(child.getName())) return type.cast(child);
            if (child instanceof Container nested) {
                T found = find(nested, name, type);
                if (found != null) return found;
            }
        }
        return null;
    }
}
