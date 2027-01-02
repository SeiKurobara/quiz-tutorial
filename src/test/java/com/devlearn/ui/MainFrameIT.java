package com.devlearn.ui;

import com.devlearn.service.SettingsService;
import org.junit.jupiter.api.io.TempDir;
import javax.swing.JComboBox;
import java.util.concurrent.TimeUnit;
import com.devlearn.app.ApplicationContext;
import com.devlearn.controller.Page;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.InvocationTargetException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class MainFrameIT {
    private static final boolean CAPTURE = Boolean.getBoolean("devlearn.captureScreenshots");
    private MainFrame frame;
    @TempDir Path directory;
    private SettingsService settings;
    private ApplicationContext context;

    @BeforeEach
    void showFrame() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Requires a display");
        context = ApplicationContext.load(directory);
        settings = context.settings();
        onEdt(() -> {
            frame = context.createMainFrame();
            frame.setVisible(true);
        });
    }

    @AfterEach
    void disposeFrame() throws Exception {
        if (frame != null) {
            onEdt(frame::dispose);
            assertThat(settings.awaitShutdown(5, TimeUnit.SECONDS)).isTrue();
            assertThat(context.progress().awaitShutdown(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void roadmapPreviewDoesNotVisitLockedContentAndReturnsToSameModule() throws Exception {
        onEdt(() -> {
            frame.setSize(960, 640);
            click("nav.SETTINGS");
            component("fontSize", JComboBox.class).setSelectedItem(18);
            click("nav.COURSES");
            click("course.docker");
            click("course.map.docker");
            captureQuiz("roadmap-modules");
            click("map.node.module:docker-1");
            captureQuiz("roadmap-lessons");
            var preview = new java.util.concurrent.atomic.AtomicReference<String>();
            SwingUtilities.invokeLater(() -> {
                for (var window : frame.getOwnedWindows()) {
                    if (window instanceof javax.swing.JDialog dialog && dialog.isShowing()) {
                        try {
                            var text = (javax.swing.JTextArea) find(dialog,"map.preview");
                            preview.set(text.getText());
                            var next = (AbstractButton) find(dialog,"map.continue");
                            var back = (AbstractButton) find(dialog,"map.close");
                            if (SwingUtilities.getAncestorOfClass(javax.swing.JViewport.class, next) != null
                                    || SwingUtilities.getAncestorOfClass(javax.swing.JViewport.class, back) != null)
                                preview.set("Actions scroll away");
                            next.doClick(0);
                        } finally { dialog.dispose(); }
                    }
                }
            });
            click("map.node.docker-2");
            assertThat(preview.get()).contains("Missing:", "Recommended only");
            assertThat(context.progress().current().recent()).containsExactly("docker-1");
            assertThat(context.progress().current().lessons()).isEmpty();
            click("nav.ROADMAP");
            assertThat(component("map.module", JComboBox.class).getSelectedIndex()).isOne();
            click("map.list");
            click("themeToggle");
            captureQuiz("roadmap-list");
            assertThat(component("map.out", AbstractButton.class).isEnabled()).isFalse();
            click("map.reset");
            click("map.fit");
            click("map.node.docker-1");
            assertThat(component("lesson.complete", AbstractButton.class).isShowing()).isTrue();
            click("nav.SETTINGS");
            click("settings.contrast");
            click("settings.reduce");
            click("nav.ROADMAP");
            component("map.subject", JComboBox.class).setSelectedIndex(3);
            click("map.fit");
            captureQuiz("roadmap-fit-contrast");
            var canvas = component("roadmap.canvas", JPanel.class);
            assertThat(canvas.getPreferredSize().width).isLessThanOrEqualTo(canvas.getParent().getWidth());
            for (var child : canvas.getComponents()) {
                var node = (AbstractButton) child;
                assertThat(node.getFont().getSize()).isEqualTo(18);
                assertThat(node.getText()).contains(node.getAccessibleContext().getAccessibleName()
                        .split(" · ")[0].replace("&", "&amp;"));
            }
        });
    }

    @Test
    void courseArtworkAndLockHelpFollowTheSelectedLesson() throws Exception {
        onEdt(() -> {
            assertThat(frame.getRootPane().getActionForKeyStroke(javax.swing.KeyStroke.getKeyStroke("F1"))).isNotNull();
            click("nav.COURSES");
            for (String id : new String[]{"linux", "git", "docker", "llm"}) {
                click("course." + id);
                captureQuiz("course-" + id);
                click("courses.library");
            }
            click("course.linux");
            var locked = component("lesson.linux-2", AbstractButton.class);
            assertThat(locked.getToolTipText()).contains("Where am I?", "exercise");
            assertThat(locked.getAccessibleContext().getAccessibleDescription()).isEqualTo(locked.getToolTipText());
            var help = new java.util.concurrent.atomic.AtomicReference<String>();
            SwingUtilities.invokeLater(() -> {
                for (var window : frame.getOwnedWindows()) {
                    if (window instanceof javax.swing.JDialog dialog && dialog.isShowing()) {
                        if (find(dialog, "availability.reasons") instanceof javax.swing.JTextArea text) help.set(text.getText());
                        dialog.dispose();
                    }
                }
            });
            click("availability.help");
            assertThat(help.get()).contains("Where am I?", "Locked lessons");
            locked.dispatchEvent(new java.awt.event.MouseEvent(locked, java.awt.event.MouseEvent.MOUSE_PRESSED,
                    System.currentTimeMillis(), 0, 1, 1, 1, false));
            var menu = javax.swing.MenuSelectionManager.defaultManager();
            assertThat(menu.getSelectedPath()).isNotEmpty();
            menu.clearSelectedPath();
            click("lesson.linux-1");
            assertThat(component("lesson.review", AbstractButton.class).getToolTipText()).contains("exercise 2", "mark");
            assertThat(component("lesson.checkpoint", javax.swing.JProgressBar.class).getValue()).isZero();
            click("lesson.continue");
            var next = component("practice.next", AbstractButton.class);
            assertThat(next.isEnabled()).isFalse();
            assertThat(next.getToolTipText()).contains("Solve");
            var input = component("practice.input", JTextField.class);
            input.setText("pwd");
            input.postActionEvent();
            assertThat(next.isEnabled()).isTrue();
            assertThat(next.getToolTipText()).isNull();
            click("practice.back");
            assertThat(component("lesson.checkpoint", javax.swing.JProgressBar.class).getValue()).isOne();
            assertThat(component("lesson.review", AbstractButton.class).getToolTipText()).doesNotContain("exercise 1");
            click("nav.SETTINGS");
            click("settings.motion");
            click("settings.reduce");
            assertThat(component("settings.motion", AbstractButton.class).getToolTipText()).contains("Reduce motion");
            click("settings.contrast");
            assertThat(component("settings.backgrounds", AbstractButton.class).isEnabled()).isFalse();
        });
        disposeFrame();
        showFrame();
        assertThat(context.settings().initial().appearance().contrast()).isTrue();
        assertThat(context.settings().initial().appearance().reducedMotion()).isTrue();
    }

    @Test
    void completedDecoderUnlocksOnlyItsOwnVisualQuestion() throws Exception {
        completeCheckpoint("llm-predict");
        disposeFrame();
        showFrame();
        onEdt(() -> {
            frame.setSize(960, 640);
            click("nav.QUIZZES");
            assertThat(component("quiz.topics", JComboBox.class).getItemCount()).isOne();
            assertThat(find(frame, "quiz.assessments")).isNull();
            click("quiz.topic");
            for (int i = 0; i < 4; i++) click("quiz.next");
            assertThat(component("quiz.prompt", javax.swing.JTextArea.class).getText()).contains("write java");
            chooseExample("code");
            captureQuiz("quiz-chart");
            click("quiz.submit");
            assertThat(component("quiz.score", javax.swing.JLabel.class).getText()).contains("1/5");
            click("quiz.review");
            for (int i = 0; i < 4; i++) click("quiz.next");
            assertThat(component("quiz.explanation", javax.swing.JTextArea.class).getText()).contains("Visual lab", "code:");
            captureQuiz("quiz-evidence");
        });
    }

    @Test void shortWorkspaceKeepsReadingAndTerminalSpaceAcrossResizes() throws Exception {
        onEdt(() -> {
            frame.setSize(960, 640);
            click("nav.SETTINGS");
            component("fontSize", JComboBox.class).setSelectedItem(18);
            click("nav.COURSES");
            click("course.linux");
            click("lesson.linux-1");
            frame.validate();
        });
        int[] heights = new int[3];
        onEdt(() -> {
            heights[0] = component("courses.scroll", javax.swing.JScrollPane.class).getViewport().getHeight();
            assertThat(find(component("page.COURSES", JPanel.class), "banner.linux").isShowing()).isFalse();
            assertThat(component("lesson.checkpoint", javax.swing.JProgressBar.class).isShowing()).isTrue();
            click("lesson.practice");
            frame.validate();
        });
        onEdt(() -> {
            frame.validate();
            heights[1] = visibleLines("practice.goal");
            heights[2] = visibleLines("practice.output");
            assertThat(find(component("page.PRACTICE", JPanel.class), "banner.linux").isShowing()).isFalse();
            assertThat(heights).as("lesson pixels, instruction lines, output lines")
                    .satisfies(h -> assertThat(h[0]).isGreaterThanOrEqualTo(400),
                            h -> assertThat(h[1]).isGreaterThanOrEqualTo(3),
                            h -> assertThat(h[2]).isGreaterThanOrEqualTo(8));
            component("practice.input", JTextField.class).setText("pw");
            click("practice.hint");
            frame.setSize(1440, 900);
            frame.validate();
        });
        onEdt(() -> {
            assertThat(component("practice.split", javax.swing.JSplitPane.class).getOrientation())
                    .isEqualTo(javax.swing.JSplitPane.HORIZONTAL_SPLIT);
            assertThat(find(component("page.PRACTICE", JPanel.class), "banner.linux").isShowing()).isTrue();
            assertThat(component("practice.input", JTextField.class).getText()).isEqualTo("pw");
            assertThat(component("practice.goal", javax.swing.JTextArea.class).getText()).contains("Hint:");
            frame.setSize(960, 640);
            frame.validate();
        });
        onEdt(() -> {
            frame.validate();
            assertThat(visibleLines("practice.output")).isGreaterThanOrEqualTo(8);
            assertThat(component("practice.output", javax.swing.JTextArea.class).getText()).contains("Hint:");
            var command = component("practice.input", JTextField.class);
            assertThat(command.getText()).isEqualTo("pw");
            command.setText(command.getText() + "d");
            command.postActionEvent();
            assertThat(context.progress().current().exercises()).contains("linux-1");
        });
    }

    private int visibleLines(String name) {
        var area = component(name, javax.swing.JTextArea.class);
        var insets = area.getInsets();
        return (area.getVisibleRect().height - insets.top - insets.bottom) / area.getFontMetrics(area.getFont()).getHeight();
    }

    @Test void adaptiveLessonAndPracticeLayouts() throws Exception {
        onEdt(() -> {
            frame.setSize(1440, 900);
            click("nav.COURSES");
            click("course.linux");
            click("lesson.linux-1");
            captureQuiz("reading-dark");
            assertThat(component("lesson.complete", AbstractButton.class).getWidth()).isBetween(600, 900);
            click("lesson.practice");
        });
        onEdt(() -> {
            var split = component("practice.split", javax.swing.JSplitPane.class);
            assertThat(split.getOrientation()).isEqualTo(javax.swing.JSplitPane.HORIZONTAL_SPLIT);
            captureQuiz("practice-dark");
            click("themeToggle");
            captureQuiz("practice-light");
            click("practice.back");
            captureQuiz("reading-light");
            click("nav.SETTINGS");
            component("fontSize", JComboBox.class).setSelectedItem(18);
            frame.setSize(960, 640);
            click("nav.COURSES");
            captureQuiz("reading-18");
            click("lesson.practice");
        });
        onEdt(() -> {
            var split = component("practice.split", javax.swing.JSplitPane.class);
            assertThat(split.getOrientation()).isEqualTo(javax.swing.JSplitPane.VERTICAL_SPLIT);
            captureQuiz("practice-small");
            var input = component("practice.input", JTextField.class);
            assertThat(input.getVisibleRect().width).isGreaterThan(150);
            input.setText("pwd");
            input.postActionEvent();
            assertThat(context.progress().current().exercises()).contains("linux-1");
            click("nav.SETTINGS");
            click("settings.contrast");
            click("nav.PRACTICE");
            captureQuiz("practice-contrast");
        });
    }

    private void captureQuiz(String name) {
        frame.validate();
        if (!CAPTURE) return;
        var image = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            frame.printAll(g);
            ImageIO.write(image, "png", Files.createDirectories(Path.of("target/screenshots")).resolve(name + ".png").toFile());
        } catch (java.io.IOException error) {
            throw new AssertionError(error);
        } finally { g.dispose(); }
    }

    @Test
    void quizSelectionSurvivesThemeChangeAndResultSurvivesRestart() throws Exception {
        for (var lesson : context.courses().stream().filter(c -> c.id().equals("git")).findFirst().orElseThrow().lessons()) {
            if (context.curriculum().foundations().contains(lesson.id())) completeCheckpoint(lesson.id());
        }
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("nav.QUIZZES");
            var picker = component("quiz.assessments", JComboBox.class);
            assertThat(picker.getItemCount()).isEqualTo(2);
            click("quiz.cumulative");
            assertThat(component("quiz.title", javax.swing.JLabel.class).getText()).contains("Module");
            click("quiz.list");
            click("quiz.start.git");
            click("quiz.option.2");
            click("themeToggle");
            assertThat(component("quiz.option.2", AbstractButton.class).isSelected()).isTrue();
            for (int i = 0; i < 4; i++) click("quiz.next");
            click("quiz.submit");
            assertThat(component("quiz.score", javax.swing.JLabel.class).getText()).contains("20%");
            click("quiz.review");
            click("quiz.next");
            assertThat(component("quiz.response", javax.swing.JTextArea.class).getText()).contains("Unanswered");
            click("quiz.retry");
        });
        disposeFrame();
        showFrame();
        assertThat(context.progress().current().attempts()).filteredOn(a -> a.courseId().equals("git")).hasSize(1);
        onEdt(() -> {
            click("nav.PROGRESS");
            assertThat(component("metric.Quiz average", javax.swing.JLabel.class).getText()).isEqualTo("84%");
        });
    }

    @Test void guidedGitMasteryRequiresPredictionAndIndependentSolution() throws Exception {
        onEdt(() -> {
            click("nav.MASTERY");
            var tabs = component("mastery.tabs",javax.swing.JTabbedPane.class);
            tabs.setSelectedIndex(tabs.indexOfTab("Git skills"));
            var before = context.progress().current();
            gitDialog("mastery.git.MERGE", dialog -> {
                var save = (AbstractButton)find(dialog,"git.save skill");
                assertThat(save.isEnabled()).isFalse();
                var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>(new AssertionError("Missing Guide"));
                SwingUtilities.invokeLater(() -> {
                    for (var guide : dialog.getOwnedWindows()) {
                        if (!guide.isShowing()) continue;
                        try {
                            var step = (AbstractButton)find(guide,"guide.next");
                            step.doClick(0);
                            var choice = (JComboBox<?>)find(guide,"guide.choice");
                            choice.setSelectedItem("C2");
                            step.doClick(0);
                            assertThat(((javax.swing.JTextArea)find(guide,"guide.notes")).getText()).contains("Try again");
                            choice.setSelectedItem("C3");
                            step.doClick(0);
                            assertThat(step.isEnabled()).isFalse();
                            assertThat(((javax.swing.JList<?>)find(guide,"guide.graph")).getModel().getSize()).isEqualTo(4);
                            ((AbstractButton)find(guide,"guide.back")).doClick(0);
                            assertThat(step.isEnabled()).isTrue();
                            failure.set(null);
                        } catch (Throwable error) { failure.set(error); }
                        finally { guide.dispose(); }
                    }
                });
                ((AbstractButton)find(dialog,"git.guide")).doClick(0);
                if (failure.get()!=null) throw new AssertionError(failure.get());
                assertThat(save.isEnabled()).isFalse();
                assertThat(((javax.swing.JList<?>)find(dialog,"git.graph")).getModel().getSize()).isEqualTo(3);
                var input = (JTextField)find(dialog,"git.input");
                input.setText("git merge docs");
                input.postActionEvent();
                assertThat(context.progress().current()).isEqualTo(before);
                assertThat(save.isEnabled()).isTrue();
                save.doClick(0);
                assertThat(save.isEnabled()).isFalse();
            });
            assertThat(component("mastery.gitCount",javax.swing.JTextArea.class).getText()).contains("1/15");
            assertThat(context.progress().current().gitSkills()).containsExactly("MERGE");
            assertThat(context.progress().current()).usingRecursiveComparison().ignoringFields("gitSkills").isEqualTo(before);
        });
    }

    @Test void gitLabResolvesConflictsAndSeparatesServerFromTracking() throws Exception {
        onEdt(() -> {
            click("nav.COURSES");
            click("course.git");
            var saved = context.progress().current();
            gitDialog("course.gitLab", dialog -> {
                var modes = (JComboBox<?>)find(dialog,"git.mode");
                modes.setSelectedItem(com.devlearn.practice.GitSandbox.Mode.CONFLICT);
                var input = (JTextField)find(dialog,"git.input");
                input.setText("git merge docs");
                input.postActionEvent();
                assertThat(((AbstractButton)find(dialog,"git.continue")).isEnabled()).isFalse();
                ((AbstractButton)find(dialog,"git.incoming")).doClick(0);
                var custom = (JTextField)find(dialog,"git.custom.README.md");
                assertThat(custom.getText()).isEqualTo("Project setup guide");
                custom.setText("Welcome guide");
                ((AbstractButton)find(dialog,"git.apply")).doClick(0);
                ((AbstractButton)find(dialog,"git.stage")).doClick(0);
                ((AbstractButton)find(dialog,"git.continue")).doClick(0);
                assertThat(((javax.swing.JLabel)find(dialog,"git.result")).getText()).contains("complete");
                modes.setSelectedItem(com.devlearn.practice.GitSandbox.Mode.SYNC);
                var graph = (javax.swing.JList<?>)find(dialog,"git.graph");
                var server = (javax.swing.JList<?>)find(dialog,"git.server");
                assertThat(graph.getModel().getSize()).isEqualTo(4);
                assertThat(server.getModel().getSize()).isEqualTo(3);
                ((AbstractButton)find(dialog,"git.fetch")).doClick(0);
                assertThat(graph.getModel().getSize()).isEqualTo(5);
                ((AbstractButton)find(dialog,"git.pull")).doClick(0);
                ((AbstractButton)find(dialog,"git.push")).doClick(0);
                assertThat(server.getModel().getSize()).isEqualTo(5);
                assertThat(((javax.swing.JLabel)find(dialog,"git.result")).getText()).contains("complete");
            });
            assertThat(context.progress().current()).isEqualTo(saved);
        });
    }

    @Test void gitComparisonsAndRecoveryWorkWithoutGradedProgress() throws Exception {
        onEdt(() -> {
            click("nav.COURSES");
            click("course.git");
            var saved = context.progress().current();
            gitDialog("course.gitLab", dialog -> {
                var modes = (JComboBox<?>)find(dialog,"git.mode");
                modes.setSelectedItem(com.devlearn.practice.GitSandbox.Mode.RECOVER);
                assertThat(((javax.swing.JTextArea)find(dialog,"git.reflog")).getText()).contains("HEAD@{1}  C2");
                var input = (JTextField)find(dialog,"git.input");
                input.setText("git reset --hard HEAD@{1}");
                input.postActionEvent();
                assertThat(((javax.swing.JLabel)find(dialog,"git.result")).getText()).contains("complete");
                modes.setSelectedItem(com.devlearn.practice.GitSandbox.Mode.REBASE);
                input.setText("git switch docs");
                input.postActionEvent();
                for (int choice : new int[]{javax.swing.JOptionPane.CANCEL_OPTION,javax.swing.JOptionPane.OK_OPTION}) {
                    SwingUtilities.invokeLater(() -> {
                        for (var child : dialog.getOwnedWindows()) {
                            if (!(child instanceof javax.swing.JDialog editor) || !editor.isShowing()) continue;
                            try {
                                for (var c : editor.getContentPane().getComponents())
                                    if (c instanceof javax.swing.JOptionPane option) option.setValue(choice);
                            } finally { editor.dispose(); }
                        }
                    });
                    input.setText("git rebase -i main");
                    input.postActionEvent();
                    assertThat(((javax.swing.JList<?>)find(dialog,"git.graph")).getModel().getSize())
                            .isEqualTo(choice == javax.swing.JOptionPane.OK_OPTION ? 4 : 3);
                }
                var compare = new GitComparison();
                var examples = (JComboBox<?>)find(compare,"git.examples");
                for (int i=0; i<4; i++) {
                    examples.setSelectedIndex(i);
                    var step = (AbstractButton)find(compare,"git.compare.step");
                    for (int n=0; n<2 && step.isEnabled(); n++) step.doClick(0);
                    assertThat(step.isEnabled()).isFalse();
                    var left = ((javax.swing.JTextArea)find(compare,"git.comparison.0")).getText();
                    var right = ((javax.swing.JTextArea)find(compare,"git.comparison.1")).getText();
                    switch (i) {
                        case 0 -> { assertThat(left).contains("Parents: C1, C2"); assertThat(right).contains("Parents: C2"); }
                        case 1 -> { assertThat(left).contains("C0"); assertThat(right).contains("Revert"); }
                        case 2 -> {
                            assertThat(left).contains("Staged: app.txt");
                            assertThat(right).contains("Untracked: app.txt");
                            assertThat(((javax.swing.JTextArea)find(compare,"git.comparison.2")).getText()).contains("Not staged: none");
                        }
                        case 3 -> { assertThat(left).contains("Parents: C2"); assertThat(right).contains("Parents: C2, C1"); }
                    }
                    ((AbstractButton)find(compare,"git.compare.back")).doClick(0);
                    assertThat(step.isEnabled()).isTrue();
                }
                assertThat(((javax.swing.JLabel)find(dialog,"git.result")).getText()).contains("complete");
            });
            assertThat(context.progress().current()).isEqualTo(saved);
        });
    }

    @Test void gitVisualLabSharesTheSandboxButDoesNotChangeGradedPractice() throws Exception {
        var images = new java.util.LinkedHashMap<String,BufferedImage>();
        onEdt(() -> {
            frame.setSize(960,640);
            click("nav.SETTINGS");
            component("fontSize",JComboBox.class).setSelectedItem(18);
            click("nav.COURSES");
            click("course.git");
            gitDialog("course.gitLab", dialog -> {
                var graph = (javax.swing.JList<?>)find(dialog,"git.graph");
                assertThat(graph.getModel().getSize()).isEqualTo(3);
                graph.setSelectedIndex(1);
                assertThat(((javax.swing.JTextArea)find(dialog,"git.detail")).getText()).contains("Document setup","README.md");
                if (CAPTURE) images.put("fork",paintDialog(dialog));
                var field = (JTextField)find(dialog,"git.input");
                field.setText("git merge docs");
                field.postActionEvent();
                assertThat(graph.getModel().getSize()).isEqualTo(4);
                assertThat(((javax.swing.JTextArea)find(dialog,"git.detail")).getText()).contains("C2, C1");
                if (CAPTURE) images.put("merge",paintDialog(dialog));
                ((AbstractButton)find(dialog,"git.undo")).doClick(0);
                assertThat(graph.getModel().getSize()).isEqualTo(3);
                ((AbstractButton)find(dialog,"git.redo")).doClick(0);
                ((JComboBox<?>)find(dialog,"git.mode")).setSelectedIndex(2);
                for (String command : new String[]{"git switch -c feature","git add .","git commit -m \"Write docs\"","git switch main"}) {
                    field.setText(command);
                    field.postActionEvent();
                }
                assertThat(((javax.swing.JLabel)find(dialog,"git.result")).getText()).contains("complete");
                if (CAPTURE) images.put("challenge",paintDialog(dialog));
            });
            click("themeToggle");
            click("lesson.git-1");
            click("lesson.practice");
            var input = component("practice.input",JTextField.class);
            input.setText("git status");
            var progress = context.progress().current();
            gitDialog("practice.gitLab", dialog -> {
                var modes = (JComboBox<?>)find(dialog,"git.mode");
                assertThat(modes.getSelectedIndex()).isEqualTo(2);
                modes.setSelectedIndex(0);
                assertThat(((javax.swing.JList<?>)find(dialog,"git.graph")).getModel().getSize()).isEqualTo(4);
                modes.setSelectedIndex(1);
                if (CAPTURE) images.put("files",paintDialog(dialog));
                ((AbstractButton)find(dialog,"git.commands")).doClick(0);
                if (CAPTURE) images.put("commands",paintDialog(dialog));
            });
            assertThat(input.getText()).isEqualTo("git status");
            assertThat(context.progress().current()).isEqualTo(progress);
        });
        if (!CAPTURE) return;
        var path = Files.createDirectories(Path.of("target/screenshots"));
        for (var entry : images.entrySet()) ImageIO.write(entry.getValue(),"png",path.resolve("git-"+entry.getKey()+".png").toFile());
    }

    private BufferedImage paintDialog(javax.swing.JDialog dialog) {
        dialog.validate();
        var image = new BufferedImage(dialog.getWidth(),dialog.getHeight(),BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try { dialog.printAll(g); } finally { g.dispose(); }
        return image;
    }

    @Test void fractionExplorerAndPracticeShareTheSameWholeWithoutGrantingProgress() throws Exception {
        for (String id : java.util.List.of("math-place", "math-change", "math-groups", "math-share"))
            completeCheckpoint(id);
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("nav.COURSES");
            click("course.math");
            click("lesson.math-parts");
            var parts = component("math.parts", javax.swing.JSlider.class);
            var count = component("math.selected", javax.swing.JSlider.class);
            var value = component("math.value", javax.swing.JLabel.class);
            assertThat(value.getText()).isEqualTo("2/4 = 0.5 = 50%");
            parts.setValue(3);
            count.setValue(1);
            assertThat(value.getText()).startsWith("1/3 ≈ 0.3333");
            count.setValue(3);
            parts.setValue(2);
            assertThat(value.getText()).isEqualTo("2/2 = 1 = 100%");
            click("lesson.practice");
            var input = component("practice.input", JTextField.class);
            input.setText("4/1");
            input.postActionEvent();
            assertThat(component("practice.output", javax.swing.JTextArea.class).getText()).contains("Check the order");
            assertThat(context.progress().current().exercises()).doesNotContain("math-parts-lab-1");
            input.setText("25%");
            input.postActionEvent();
            assertThat(context.progress().current().exercises()).contains("math-parts-lab-1");
        });
    }

    @Test void orderingKeepsTiesAndClampsCountsWhenPartitionsShrink() throws Exception {
        var math = context.courses().stream().filter(c -> c.id().equals("math")).findFirst().orElseThrow();
        for (var lesson : math.lessons()) {
            if (lesson.id().equals("math-order")) break;
            completeCheckpoint(lesson.id());
        }
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("nav.COURSES");
            click("course.math");
            click("lesson.math-order");
            var order = component("math.order", javax.swing.JLabel.class);
            assertThat(order.getText()).isEqualTo("1/2 < 3/5 < 2/3");
            component("math.A.denominator", javax.swing.JSpinner.class).setValue(4);
            assertThat(order.getAccessibleContext().getAccessibleName()).contains("2/4 equals 1/2");
            component("math.B.denominator", javax.swing.JSpinner.class).setValue(1);
            assertThat(order.getText()).isEqualTo("2/4 = 1/2 < 1/1");
            assertThat(context.progress().current().exercises()).doesNotContain("math-order-lab-1");
        });
    }

    @Test void countExplorersFollowLessonNavigationWithoutChangingProgress() throws Exception {
        var math = context.courses().stream().filter(c -> c.id().equals("math")).findFirst().orElseThrow();
        for (var lesson : math.lessons()) {
            if (lesson.id().equals("math-rates")) break;
            completeCheckpoint(lesson.id());
        }
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("nav.COURSES");
            click("course.math");
            for (String id : java.util.List.of("math-groups", "math-share", "math-ratios", "math-rates")) {
                click("lesson." + id);
                var before = context.progress().current();
                var x = component("math.count.x", javax.swing.JSlider.class);
                var y = component("math.count.y", javax.swing.JSlider.class);
                var text = component("math.count.result", javax.swing.JTextArea.class);
                assertThat(x.getAccessibleContext().getAccessibleName()).isNotBlank();
                assertThat(y.getAccessibleContext().getAccessibleName()).isNotBlank();
                assertThat(text.isEditable()).isFalse();
                x.setValue(5);
                y.setValue(2);
                assertThat(text.getText()).isEqualTo(switch (id) {
                    case "math-groups" -> "Seats now: 10\nSeats with one extra row: 12";
                    case "math-share" -> "Cards per person: 2\nCards left over: 1";
                    case "math-ratios" -> "Red to blue: 5/2\nRed to all: 5/7";
                    default -> "Pages per minute: 5/2\nMinutes per page: 2/5";
                });
                assertThat(context.progress().current()).isEqualTo(before);
                click("courses.modules");
            }
            assertThat(context.progress().current().lessons()).doesNotContain("math-rates");
            assertThat(context.progress().current().exercises()).doesNotContain("math-rates-lab-1");
        });
    }

    @Test void signedLineExplorationAndCheckpointGate() throws Exception {
        var math = context.courses().stream().filter(c -> c.id().equals("math")).findFirst().orElseThrow();
        for (var lesson : math.lessons()) {
            if (lesson.id().equals("math-integers")) break;
            completeCheckpoint(lesson.id());
        }
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("nav.COURSES");
            click("course.math");
            click("lesson.math-integers");
            var position = component("math.start", javax.swing.JSlider.class);
            assertThat(position.getAccessibleContext().getAccessibleName()).isEqualTo("Position");
            position.setValue(-5);
            assertThat(component("math.signed", javax.swing.JTextArea.class).getText())
                    .isEqualTo("Opposite: 5. Distance from zero: 5.");
            assertThat(context.progress().current().exercises()).doesNotContain("math-integers-lab-1");
            assertThat(context.roadmap().required("math-add-integers")).containsExactly("math-integers");
        });
        completeCheckpoint("math-integers");
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("nav.COURSES");
            click("course.math");
            click("lesson.math-add-integers");
            var result = component("math.signed", javax.swing.JTextArea.class);
            assertThat(result.getText()).endsWith("-3 + (5) = 2");
            component("math.start", javax.swing.JSlider.class).setValue(2);
            var change = component("math.change", javax.swing.JSlider.class);
            change.setValue(-5);
            assertThat(result.getText()).isEqualTo("Move 5 steps left. 2 + (-5) = -3");
            change.setValue(0);
            assertThat(result.getText()).startsWith("Stay in place.");
            assertThat(context.progress().current().exercises()).doesNotContain("math-add-integers-lab-1");
        });
    }

    @Test void separateWritingTasksKeepIndependentDraftsAndFeedback() throws Exception {
        var english = context.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
        for (var lesson : english.lessons()) {
            if (lesson.id().equals("english-email")) break;
            completeCheckpoint(lesson.id());
        }
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("nav.COURSES");
            click("course.english");
            click("lesson.english-message");
            var message = component("writing.draft", javax.swing.JTextArea.class);
            message.setText("Hi Jo!");
            click("courses.modules");
            click("lesson.english-email");
            var email = component("writing.draft", javax.swing.JTextArea.class);
            assertThat(email.getText()).isEmpty();
            email.setText("Hi Kim, can we move lunch?");
            for (int i=0; i<4; i++) click("writing.check." + i);
            assertThat(component("writing.status",javax.swing.JTextArea.class).getText()).contains("4/4");
            click("writing.compare");
            assertThat(component("writing.model",javax.swing.JTextArea.class).getText()).contains("Saturday at noon");
            click("courses.modules");
            click("lesson.english-message");
            assertThat(component("writing.draft",javax.swing.JTextArea.class).getText()).isEqualTo("Hi Jo!");
            assertThat(component("writing.status",javax.swing.JTextArea.class).getText()).contains("0/3");
            click("openSettings");
            confirmReset(javax.swing.JOptionPane.YES_OPTION);
            assertThat(message.getText()).isEmpty();
            assertThat(email.getText()).isEmpty();
        });
    }

    @Test void a1DraftSurvivesNavigationAndOnlyConfirmedResetErasesIt() throws Exception {
        var english = context.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
        for (var lesson : english.lessons()) {
            if (lesson.id().equals("english-message")) break;
            completeCheckpoint(lesson.id());
        }
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("nav.COURSES");
            click("course.english");
            click("lesson.english-message");
            var before = context.progress().current();
            var draft = component("writing.draft", javax.swing.JTextArea.class);
            assertThat(component("writing.compare",AbstractButton.class).isEnabled()).isFalse();
            draft.setText("Hi Jo, sorry! I need 15 more minutes.");
            click("writing.compare");
            assertThat(component("writing.model",javax.swing.JTextArea.class).getText()).contains("bus stop");
            click("writing.check.0");
            draft.append(" Please wait at the bus stop.");
            assertThat(component("writing.check.0",AbstractButton.class).isSelected()).isFalse();
            for (int i=0; i<3; i++) click("writing.check." + i);
            assertThat(component("writing.status",javax.swing.JTextArea.class).getText()).contains("3/3");
            click("nav.MASTERY");
            assertThat(component("mastery.english",javax.swing.JTextArea.class).getText())
                    .contains("Writing · Not assessed", "A1 · 12 lessons installed · 48 topic questions",
                            "C2 · 12 lessons installed · 60 topic questions", "4 of 4 correct", "any 4 of 5");
            click("nav.COURSES");
            assertThat(component("writing.draft",javax.swing.JTextArea.class).getText()).endsWith("bus stop.");
            assertThat(context.progress().current()).isEqualTo(before);
            click("openSettings");
            confirmReset(javax.swing.JOptionPane.NO_OPTION);
            assertThat(draft.getText()).isNotEmpty();
            confirmReset(javax.swing.JOptionPane.YES_OPTION);
            assertThat(draft.getText()).isEmpty();
        });
    }

    @Test void technicalPracticeIsIndependentOfBusinessEvenForTheSameLesson() throws Exception {
        onEdt(() -> {
            click("nav.COURSES");
            click("course.english");
            var before = context.progress().current();
            var drafts = new java.util.ArrayList<javax.swing.JTextArea>();
            labDialog("course.technical", dialog -> {
                var choice = (JComboBox<?>)find(dialog, "technical.choice");
                choice.setSelectedIndex(0);
                assertThat(choice.getAccessibleContext().getAccessibleDescription()).contains("Try again");
                choice.setSelectedIndex(1);
                assertThat(choice.getAccessibleContext().getAccessibleDescription()).contains("Correct");
                var draft = (javax.swing.JTextArea)find(dialog, "writing.draft");
                drafts.add(draft);
                draft.setText("Saved: 2 files");
                ((AbstractButton)find(dialog, "writing.compare")).doClick(0);
                assertThat(((javax.swing.JTextArea)find(dialog, "writing.model")).getText()).contains("Waiting: 1 file");
                ((JComboBox<?>)find(dialog, "technical.case")).setSelectedIndex(7);
                assertThat(find(dialog, "technical.locked")).isNotNull();
                assertThat(find(dialog, "writing.draft")).isNull();
            });
            labDialog("course.business", dialog -> {
                assertThat(((JComboBox<?>)find(dialog, "business.case")).getSelectedIndex()).isZero();
                var draft = (javax.swing.JTextArea)find(dialog, "writing.draft");
                assertThat(draft.getText()).isEmpty();
                drafts.add(draft);
                draft.setText("Three boxes");
            });
            labDialog("course.technical", dialog -> {
                var picker = (JComboBox<?>)find(dialog, "technical.case");
                assertThat(picker.getSelectedIndex()).isEqualTo(7);
                picker.setSelectedIndex(0);
                assertThat(((javax.swing.JTextArea)find(dialog, "writing.draft")).getText()).isEqualTo("Saved: 2 files");
            });
            assertThat(context.progress().current()).isEqualTo(before);
            click("openSettings");
            confirmReset(javax.swing.JOptionPane.YES_OPTION);
            assertThat(drafts).allSatisfy(draft -> assertThat(draft.getText()).isEmpty());
        });
    }

    @Test void businessPracticeRespectsPrerequisitesAndKeepsDraftsSeparateFromGrades() throws Exception {
        onEdt(() -> {
            click("nav.COURSES");
            click("course.english");
            var before = context.progress().current();
            labDialog("course.business", dialog -> {
                var choices = (JComboBox<?>)find(dialog, "business.choice");
                var feedback = (javax.swing.JTextArea)find(dialog, "business.feedback");
                choices.setSelectedIndex(0);
                assertThat(feedback.getText()).contains("Try again");
                choices.setSelectedIndex(1);
                assertThat(feedback.getText()).contains("Correct");
                var compare = (AbstractButton)find(dialog, "writing.compare");
                var draft = (javax.swing.JTextArea)find(dialog, "writing.draft");
                assertThat(compare.isEnabled()).isFalse();
                draft.setText("Three boxes");
                compare.doClick(0);
                assertThat(find(dialog, "writing.model").isVisible()).isTrue();
                var check = (AbstractButton)find(dialog, "writing.check.0");
                check.doClick(0);
                draft.append(", please.");
                assertThat(check.isSelected()).isFalse();
                var cases = (JComboBox<?>)find(dialog, "business.case");
                cases.setSelectedIndex(7);
                assertThat(find(dialog, "writing.draft")).isNull();
                assertThat(find(dialog, "business.choice")).isNull();
                assertThat(((javax.swing.JTextArea)find(dialog, "business.locked")).getText())
                        .contains("First finish", "80%");
                cases.setSelectedIndex(0);
            });
            labDialog("course.business", dialog -> {
                assertThat(((javax.swing.JTextArea)find(dialog, "writing.draft")).getText())
                        .isEqualTo("Three boxes, please.");
                assertThat(((javax.swing.JTextArea)find(dialog, "business.sources")).getText()).contains("https://doi.org/");
            });
            assertThat(context.progress().current()).isEqualTo(before);
        });
    }

    @Test void audioLabSupportsTranscriptSelfReviewAndLocalDraftWithoutAwardingCredit() throws Exception {
        onEdt(() -> {
            click("nav.COURSES");
            click("course.english");
            var before = context.progress().current();
            labDialog("course.audio", dialog -> {
                var answer = (JTextField)find(dialog, "audio.answer");
                var text = (javax.swing.JTextArea)find(dialog, "audio.prompt");
                var mode = (JComboBox<?>)find(dialog, "audio.mode");
                answer.setText("6");
                answer.postActionEvent();
                assertThat(text.getText()).contains("Try again");
                ((AbstractButton)find(dialog, "audio.transcript")).doClick(0);
                answer.setText(text.getText().split("Recording: ")[1].substring(0, 1));
                answer.postActionEvent();
                assertThat(text.getText()).contains("Correct");
                answer.setText("unfinished");
                mode.setSelectedIndex(1);
                assertThat(answer.isVisible()).isFalse();
                ((AbstractButton)find(dialog, "audio.review")).doClick(0);
                assertThat(text.getText()).contains("Example:", "please.");
                mode.setSelectedIndex(2);
                assertThat(text.getText()).contains("Repeat the word");
            });
            labDialog("course.audio", dialog -> {
                ((JComboBox<?>)find(dialog, "audio.mode")).setSelectedIndex(0);
                var answer = (JTextField)find(dialog, "audio.answer");
                assertThat(answer.getText()).isEqualTo("unfinished");
                ((AbstractButton)find(dialog, "audio.next")).doClick(0);
                assertThat(answer.getText()).isEmpty();
            });
            assertThat(context.progress().current()).isEqualTo(before);
        });
    }

    @Test void audioDeviceFailureLeavesTranscriptAndReplayAvailable() throws Exception {
        var failed = new java.util.concurrent.CountDownLatch(1);
        var offEdt = new java.util.concurrent.atomic.AtomicBoolean();
        var ref = new java.util.concurrent.atomic.AtomicReference<EnglishAudioDialog>();
        onEdt(() -> {
            var dialog = new EnglishAudioDialog(frame, new EnglishAudioDialog.Session(), 18, resource -> {
                offEdt.set(!SwingUtilities.isEventDispatchThread());
                throw new javax.sound.sampled.LineUnavailableException();
            });
            ref.set(dialog);
            find(dialog, "audio.status").addPropertyChangeListener("text", e -> {
                if (e.getNewValue().toString().contains("unavailable")) failed.countDown();
            });
            ((AbstractButton)find(dialog, "audio.play")).doClick(0);
        });
        assertThat(failed.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(offEdt.get()).isTrue();
        onEdt(() -> {
            var dialog = ref.get();
            assertThat(find(dialog, "audio.play").isEnabled()).isTrue();
            ((AbstractButton)find(dialog, "audio.transcript")).doClick(0);
            assertThat(((javax.swing.JTextArea)find(dialog, "audio.prompt")).getText()).contains("Recording:");
            dialog.dispose();
        });
    }

    @Test void englishLabOffersOnlyUnlockedPracticeAndRetainsAnUnfinishedAnswer() throws Exception {
        onEdt(() -> {
            click("nav.COURSES");
            click("course.english");
            var before = context.progress().current();
            labDialog("course.skillLab", dialog -> {
                var skills = (JComboBox<?>)find(dialog,"skill.choose");
                assertThat(skills.getItemCount()).isEqualTo(1);
                var answer = (javax.swing.JTextField)find(dialog,"skill.answer");
                var feedback = (javax.swing.JTextArea)find(dialog,"skill.feedback");
                answer.setText("two");
                answer.postActionEvent();
                assertThat(feedback.getText()).contains("Try again", "Start with o");
                answer.setText(" ONE ");
                answer.postActionEvent();
                assertThat(feedback.getText()).contains("Correct", "Example: one");
                ((AbstractButton)find(dialog,"skill.next")).doClick(0);
                assertThat(answer.getText()).isEmpty();
                answer.setText("tw");
            });
            labDialog("course.skillLab", dialog -> {
                assertThat(((javax.swing.JTextField)find(dialog,"skill.answer")).getText()).isEqualTo("tw");
                ((AbstractButton)find(dialog,"skill.reveal")).doClick(0);
                assertThat(((javax.swing.JTextArea)find(dialog,"skill.feedback")).getText()).contains("Example: two");
            });
            assertThat(context.progress().current()).isEqualTo(before);
        });
    }

    @Test void englishDiagnosticRecommendsPrerequisitesWithoutAwardingCredit() throws Exception {
        onEdt(() -> {
            click("nav.COURSES");
            click("course.english");
            var before = context.progress().current();
            labDialog("course.diagnostic", dialog -> {
                var submit = (AbstractButton)find(dialog,"english.submit");
                assertThat(submit.isEnabled()).isFalse();
                var topics = java.util.List.of("count","signs","alphabet","blend","hello","things","date","be");
                int[] choices = {1,0,3,1,0,2,1,1};
                for (int i=0; i<topics.size(); i++) {
                    ((AbstractButton)find(dialog,"english.english-"+topics.get(i)+"."+choices[i])).doClick(0);
                }
                assertThat(submit.isEnabled()).isTrue();
                submit.doClick(0);
                var report = (javax.swing.JTextArea)find(dialog,"english.report");
                assertThat(report.getText()).contains("Read a name badge · Unsure", "Build a first sentence · Review",
                        "We are here", "How many tickets? · Matched");
                assertThat(((AbstractButton)find(dialog,"english.next")).getText()).contains("How many tickets?");
            });
            var after = context.progress().current();
            assertThat(after.englishDiagnostic()).hasSize(8);
            assertThat(after).usingRecursiveComparison().ignoringFields("englishDiagnostic").isEqualTo(before);
            labDialog("course.diagnostic", dialog ->
                    ((AbstractButton)find(dialog,"english.english-count.0")).doClick(0));
            assertThat(context.progress().current()).isEqualTo(after);
            assertThat(component("lesson.english-signs",AbstractButton.class).isEnabled()).isFalse();
            click("course.recommendation");
            assertThat(component("lesson.next",AbstractButton.class).isEnabled()).isFalse();
        });
    }

    @Test void englishEvidenceAndSkillScoreFollowTheGradedCheckpoint() throws Exception {
        onEdt(() -> {
            click("nav.COURSES");
            click("course.english");
            click("lesson.english-count");
            click("lesson.sources");
            var citation = component("lesson.source.spacing", javax.swing.JTextArea.class);
            assertThat(citation.isShowing()).isTrue();
            assertThat(citation.getText()).contains("10.1111/lang.12479");
            assertThat(component("lesson.next", AbstractButton.class).isEnabled()).isFalse();
            click("lesson.complete");
            click("lesson.practice");
            var input = component("practice.input", JTextField.class);
            input.setText("One");
            input.postActionEvent();
            click("practice.next");
            input.setText("two");
            input.postActionEvent();
            click("practice.back");
            click("lesson.review");
            for (String answer : java.util.List.of("Three","one","two")) {
                component("quiz.answer", JTextField.class).setText(answer);
                click("quiz.next");
            }
            chooseExample("four");
            click("quiz.submit");
            click("nav.COURSES");
            assertThat(component("lesson.next", AbstractButton.class).isEnabled()).isTrue();
            click("nav.MASTERY");
            var tabs = component("mastery.tabs", javax.swing.JTabbedPane.class);
            tabs.setSelectedIndex(tabs.indexOfTab("English skills"));
            assertThat(component("mastery.english", javax.swing.JTextArea.class).getText())
                    .contains("Vocabulary · 4/4", "Reading · Not assessed", "Speaking · Not assessed");
            click("nav.DASHBOARD");
            click("dashboard.study");
            assertThat(component("study.summary", javax.swing.JLabel.class).getText()).contains("1/3");
        });
    }

    @Test void adaptiveStudyUsesSeparateResultsAndPreservesGradedDraft() throws Exception {
        onEdt(() -> {
            click("dashboard.study");
            assertThat(component("study.practice",AbstractButton.class).isEnabled()).isFalse();
            click("nav.COURSES");
            click("course.linux");
            click("lesson.linux-1");
            click("lesson.complete");
            click("lesson.practice");
            var input=component("practice.input",JTextField.class);
            input.setText("pwd");
            input.postActionEvent();
            click("practice.next");
            input.setText("pwd -P");
            input.postActionEvent();
            click("practice.back");
            click("lesson.review");
            component("quiz.answer",JTextField.class).setText("draft");
            click("nav.DASHBOARD");
            click("dashboard.study");
            var before=context.progress().current();
            assertThat(component("study.details",javax.swing.JTextArea.class).getText()).contains("Guided");
            labDialog("study.practice",dialog -> {
                assertThat(find(dialog,"quiz.hint")).isNotNull();
                ((JTextField)find(dialog,"quiz.answer")).setText("-L");
                ((AbstractButton)find(dialog,"quiz.next")).doClick(0);
                ((JTextField)find(dialog,"quiz.answer")).setText("pwd -P");
                ((AbstractButton)find(dialog,"quiz.next")).doClick(0);
                for (int i=0;find(dialog,"quiz.option."+i) instanceof AbstractButton choice;i++)
                    if ("pwd".equals(choice.getActionCommand())) choice.doClick(0);
                ((AbstractButton)find(dialog,"quiz.submit")).doClick(0);
                assertThat(((javax.swing.JTextArea)find(dialog,"quiz.feedback")).getText()).contains("no quiz credit");
            });
            var after=context.progress().current();
            assertThat(after.studyReviews()).hasSize(1);
            assertThat(after.studyReviews().getFirst().percent()).isEqualTo(100);
            assertThat(after).usingRecursiveComparison().ignoringFields("studyReviews").isEqualTo(before);
            assertThat(component("study.summary",javax.swing.JLabel.class).getText()).contains("1/3");
            assertThat(component("study.details",javax.swing.JTextArea.class).getText()).contains("Standard","checkpoint");
            click("nav.QUIZZES");
            assertThat(component("quiz.answer",JTextField.class).getText()).isEqualTo("draft");
            click("nav.COURSES");
            assertThat(component("lesson.next",AbstractButton.class).isEnabled()).isFalse();
        });
    }

    @Test void dockerLabSharesEngineAndSavesOnlyVerifiedSkills() throws Exception {
        onEdt(() -> {
            frame.setSize(960,640);
            click("nav.COURSES");
            click("course.docker");
            labDialog("course.dockerLab",dialog -> {
                var input=(JTextField)find(dialog,"docker.input");
                input.setText("docker run --name web -p 8080:80 nginx:alpine");
                input.postActionEvent();
                assertThat(((javax.swing.JTextArea)find(dialog,"docker.detail")).getText()).contains("running","8080");
                ((AbstractButton)find(dialog,"docker.stop")).doClick(0);
                assertThat(((AbstractButton)find(dialog,"docker.start")).isEnabled()).isTrue();
            });
            click("lesson.docker-1");
            click("lesson.practice");
            var graded=component("practice.input",JTextField.class);
            graded.setText("unfinished");
            var before=context.progress().current();
            labDialog("practice.dockerLab",dialog -> {
                assertThat(((javax.swing.JTextArea)find(dialog,"docker.detail")).getText()).contains("web","exited");
                var modes=(JComboBox<?>)find(dialog,"docker.mode");
                modes.setSelectedItem(com.devlearn.practice.DockerSandbox.Mode.STACK);
                var save=(AbstractButton)find(dialog,"docker.save skill");
                assertThat(save.isEnabled()).isFalse();
                ((AbstractButton)find(dialog,"docker.guide")).doClick(0);
                var input=(JTextField)find(dialog,"docker.input");
                for (int i=0;i<2;i++) {
                    ((AbstractButton)find(dialog,"docker.load step")).doClick(0);
                    input.postActionEvent();
                }
                assertThat(((javax.swing.JTextArea)find(dialog,"docker.compose")).getText()).contains("demo-web-1","demo-cache-1");
                assertThat(((javax.swing.JTree)find(dialog,"docker.topology")).getRowCount()).isGreaterThan(5);
                assertThat(save.isEnabled()).isTrue();
                ((AbstractButton)find(dialog,"docker.undo")).doClick(0);
                assertThat(save.isEnabled()).isFalse();
                input.setText("docker compose up -d");
                input.postActionEvent();
                assertThat(context.progress().current()).isEqualTo(before);
                save.doClick(0);
                assertThat(save.isEnabled()).isFalse();
            });
            assertThat(graded.getText()).isEqualTo("unfinished");
            assertThat(context.progress().current()).usingRecursiveComparison().ignoringFields("dockerSkills").isEqualTo(before);
            assertThat(context.progress().current().dockerSkills()).containsExactly("STACK");
            click("nav.MASTERY");
            var tabs=component("mastery.tabs",javax.swing.JTabbedPane.class);
            tabs.setSelectedIndex(tabs.indexOfTab("Docker skills"));
            assertThat(component("mastery.dockerCount",javax.swing.JTextArea.class).getText()).contains("1/8");
        });
    }

    @Test void linuxLabSharesItsVirtualProjectWithoutChangingGradedPractice() throws Exception {
        onEdt(() -> {
            frame.setSize(960,640);
            click("nav.COURSES");
            click("course.linux");
            labDialog("course.linuxLab", dialog -> {
                var input=(JTextField)find(dialog,"linux.input");
                input.setText("echo welcome > hello.txt");
                input.postActionEvent();
                var detail=(javax.swing.JTextArea)find(dialog,"linux.detail");
                assertThat(detail.getText()).contains("hello.txt","welcome","rw-r--r--");
                input.setText("chmod 000 hello.txt");
                input.postActionEvent();
                assertThat(detail.getText()).contains("Read denied").doesNotContain("welcome");
                ((AbstractButton)find(dialog,"linux.undo")).doClick(0);
                assertThat(detail.getText()).contains("welcome");
            });
            click("lesson.linux-1");
            click("lesson.practice");
            var graded=component("practice.input",JTextField.class);
            graded.setText("unfinished");
            var before=context.progress().current();
            labDialog("practice.linuxLab",dialog -> {
                var input=(JTextField)find(dialog,"linux.input");
                input.setText("cat hello.txt");
                input.postActionEvent();
                assertThat(((javax.swing.JTextArea)find(dialog,"linux.terminal")).getText()).contains("welcome");
                var modes=(JComboBox<?>)find(dialog,"linux.mode");
                modes.setSelectedItem(com.devlearn.practice.LinuxSandbox.Mode.STREAMS);
                ((AbstractButton)find(dialog,"linux.guide")).doClick(0);
                ((AbstractButton)find(dialog,"linux.load step")).doClick(0);
                assertThat(input.getText()).contains("| grep ERROR");
                input.postActionEvent();
                assertThat(((javax.swing.JTextArea)find(dialog,"linux.trace")).getText()).contains("stdout","errors.txt");
                var save=(AbstractButton)find(dialog,"linux.save skill");
                assertThat(save.isEnabled()).isTrue();
                assertThat(context.progress().current()).isEqualTo(before);
                save.doClick(0);
                assertThat(save.isEnabled()).isFalse();
                modes.setSelectedItem(com.devlearn.practice.LinuxSandbox.Mode.WEB);
                input.setText("systemctl start web");
                input.postActionEvent();
                assertThat(((javax.swing.JTextArea)find(dialog,"linux.processes")).getText()).contains("web: active");
            });
            assertThat(graded.getText()).isEqualTo("unfinished");
            assertThat(context.progress().current()).usingRecursiveComparison().ignoringFields("linuxSkills").isEqualTo(before);
            assertThat(context.progress().current().linuxSkills()).containsExactly("STREAMS");
            click("nav.MASTERY");
            var tabs=component("mastery.tabs",javax.swing.JTabbedPane.class);
            tabs.setSelectedIndex(tabs.indexOfTab("Linux skills"));
            assertThat(component("mastery.linuxCount",javax.swing.JTextArea.class).getText()).contains("1/7");
        });
    }

    private void gitDialog(String action, java.util.function.Consumer<javax.swing.JDialog> task) {
        labDialog(action,task);
    }

    private void labDialog(String action, java.util.function.Consumer<javax.swing.JDialog> task) {
        var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>(new AssertionError("Missing lab: "+action));
        SwingUtilities.invokeLater(() -> {
            for (var window : frame.getOwnedWindows()) {
                if (!(window instanceof javax.swing.JDialog dialog) || !dialog.isShowing()) continue;
                try { task.accept(dialog); failure.set(null); }
                catch (Throwable ex) { failure.set(ex); }
                finally { dialog.dispose(); }
            }
        });
        click(action);
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test
    void minimumSizeLearningJourney() throws Exception {
        onEdt(() -> {
            frame.setSize(960, 640);
            click("openSettings");
            component("fontSize", JComboBox.class).setSelectedItem(18);
        });
        for (String step : new String[]{"nav.DASHBOARD", "nav.COURSES", "course.git", "lesson.git-1",
                "lesson.practice", "nav.QUIZZES", "nav.PROGRESS", "nav.SETTINGS",
                "nav.REFERENCE", "nav.MASTERY"}) {
            onEdt(() -> click(step));
            var image = CAPTURE ? new BufferedImage(960, 640, BufferedImage.TYPE_INT_RGB) : null;
            onEdt(() -> {
                frame.validate();
                if (CAPTURE) {
                    var g = image.createGraphics();
                    try { frame.printAll(g); } finally { g.dispose(); }
                }
                if (step.equals("nav.COURSES") || step.equals("lesson.git-1")) {
                    var scroll = component("courses.scroll", javax.swing.JScrollPane.class);
                    assertThat(scroll.getVerticalScrollBar().isVisible()).isTrue();
                    assertThat(scroll.getViewport().getViewPosition().y).as(step).isZero();
                }
                if (step.equals("lesson.practice")) {
                    var run = component("practice.run", AbstractButton.class);
                    assertThat(run.getVisibleRect().width).isEqualTo(run.getWidth());
                    var reset = component("practice.reset", AbstractButton.class);
                    assertThat(reset.getVisibleRect().width).isEqualTo(reset.getWidth());
                }
            });
            if (!CAPTURE) continue;
            Path path = Files.createDirectories(Path.of("target/screenshots"));
            ImageIO.write(image, "png", path.resolve(step + ".png").toFile());
        }
    }

    @Test
    void oldLlmCheckpointsUnlockBothBranchesAndTraceIsUngraded() throws Exception {
        var llm = context.courses().stream().filter(c -> c.id().equals("llm")).findFirst().orElseThrow();
        for (var lesson : llm.lessons()) {
            if (lesson.id().equals("llm-heads")) break;
            completeCheckpoint(lesson.id());
        }
        var saved = context.progress().current();
        disposeFrame();
        showFrame();
        var image = CAPTURE ? new BufferedImage(790,570,BufferedImage.TYPE_INT_RGB) : null;
        onEdt(() -> {
            click("nav.SETTINGS");
            click("settings.reduce");
            component("fontSize", JComboBox.class).setSelectedItem(18);
            click("nav.COURSES");
            click("course.llm");
            assertThat(component("lesson.llm-heads",AbstractButton.class).isEnabled()).isTrue();
            assertThat(component("lesson.llm-prefill",AbstractButton.class).isEnabled()).isFalse();
            click("lesson.llm-cache");
            var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
            SwingUtilities.invokeLater(() -> {
                for (var window : frame.getOwnedWindows()) {
                    if (!(window instanceof javax.swing.JDialog dialog) || !dialog.isShowing()) continue;
                    try {
                        var play = (AbstractButton) find(dialog,"trace.play");
                        assertThat(play.isEnabled()).isFalse();
                        assertThat(play.getToolTipText()).contains("Reduce motion");
                        var next = (AbstractButton) find(dialog,"trace.step");
                        next.doClick(0);
                        next.doClick(0);
                        ((AbstractButton) find(dialog,"trace.math")).doClick(0);
                        var input = (JTextField) find(dialog,"trace.answer");
                        var feedback = (javax.swing.JTextArea) find(dialog,"trace.feedback");
                        input.setText("80");
                        input.postActionEvent();
                        assertThat(feedback.getText()).contains("Try again");
                        input.setText("96");
                        input.postActionEvent();
                        assertThat(feedback.getText()).contains("Correct");
                        dialog.validate();
                        if (CAPTURE) {
                            var g = image.createGraphics();
                            try { dialog.printAll(g); } finally { g.dispose(); }
                        }
                        ((AbstractButton) find(dialog,"trace.back")).doClick(0);
                        assertThat(input.getText()).isEmpty();
                        ((AbstractButton) find(dialog,"trace.reset")).doClick(0);
                        assertThat(((AbstractButton) find(dialog,"trace.back")).isEnabled()).isFalse();
                    } catch (Throwable e) { failure.set(e); }
                    finally { dialog.dispose(); }
                }
            });
            click("lesson.trace");
            assertThat(failure.get()).isNull();
            var now = context.progress().current();
            assertThat(now.lessons()).isEqualTo(saved.lessons());
            assertThat(now.exercises()).isEqualTo(saved.exercises());
            assertThat(now.attempts()).isEqualTo(saved.attempts());
        });
        if (CAPTURE) ImageIO.write(image,"png",Files.createDirectories(Path.of("target/screenshots")).resolve("cache-trace.png").toFile());
    }

    @Test
    void decoderRequiresACorrectPredictionAndPersistsTheVisualCheckpoint() throws Exception {
        var image = CAPTURE ? new BufferedImage(860, 600, BufferedImage.TYPE_INT_RGB) : null;
        onEdt(() -> {
            click("nav.COURSES");
            click("course.llm");
            click("lesson.llm-predict");
            click("lesson.practice.3");
            assertThat(component("practice.input", JTextField.class).isShowing()).isFalse();
            var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
            var timer = new javax.swing.Timer(100, event -> {
                for (var window : frame.getOwnedWindows()) {
                    if (!(window instanceof javax.swing.JDialog dialog) || !dialog.isShowing()) continue;
                    try {
                        var tabs = (javax.swing.JTabbedPane) dialog.getContentPane();
                        var lab = (DecoderLab) tabs.getComponentAt(0);
                        dialog.setSize(860, 600);
                        var next = (AbstractButton) find(lab, "decoder.next");
                        for (int i = 0; i < 4; i++) next.doClick(0);
                        var guess = (JComboBox<?>) find(lab, "decoder.guess");
                        guess.setSelectedItem("tea");
                        next.doClick(0);
                        assertThat(context.progress().current().exercises()).isEmpty();
                        guess.setSelectedItem("cat");
                        dialog.validate();
                        if (CAPTURE) {
                            var g = image.createGraphics();
                            try { dialog.printAll(g); } finally { g.dispose(); }
                        }
                        next.doClick(0);
                        assertThat(next.getText()).isEqualTo("Append");
                        next.doClick(0);
                        assertThat(((JTextField) find(lab, "decoder.prompt")).getText()).startsWith("my pet ");
                    } catch (Throwable problem) {
                        failure.set(problem);
                    } finally {
                        dialog.dispose();
                    }
                }
            });
            timer.start();
            try { click("practice.visual"); } finally { timer.stop(); }
            assertThat(failure.get()).isNull();
            assertThat(context.progress().current().exercises()).containsExactly("visual-decoder");
        });
        if (CAPTURE) ImageIO.write(image, "png", Files.createDirectories(Path.of("target/screenshots")).resolve("decoder.png").toFile());
        disposeFrame();
        showFrame();
        assertThat(context.progress().current().exercises()).containsExactly("visual-decoder");
    }

    @Test
    void referenceNamesReflowAtLargeFontsWithoutLosingSelection() throws Exception {
        onEdt(() -> {
            click("nav.REFERENCE");
            String name = "Position-wise feed-forward network";
            component("reference.search", JTextField.class).setText(name);
            @SuppressWarnings("unchecked")
            javax.swing.JList<com.devlearn.curriculum.Topic> list =
                    component("reference.matches", javax.swing.JList.class);
            var viewport = (javax.swing.JViewport) list.getParent();
            list.setFont(list.getFont().deriveFont(24f));
            viewport.setExtentSize(new java.awt.Dimension(320, 300));
            viewport.doLayout();
            int wide = list.getCellBounds(0, 0).height;
            viewport.setExtentSize(new java.awt.Dimension(162, 300));
            viewport.doLayout();
            var bounds = list.getCellBounds(0, 0);
            assertThat(bounds.height).isGreaterThan(wide);
            assertThat(bounds.width).isLessThanOrEqualTo(162);
            var selected = list.getSelectedValue();
            assertThat(selected.name()).isEqualTo(name);
            var cell = list.getCellRenderer().getListCellRendererComponent(list, selected, 0, true, true);
            cell.setSize(bounds.getSize());
            assertThat(cell.getAccessibleContext().getAccessibleName()).isEqualTo(name);
            assertThat(cell.getPreferredSize().height).isLessThanOrEqualTo(bounds.height);
            assertThat(cell.getForeground()).isEqualTo(list.getSelectionForeground());
            viewport.setExtentSize(new java.awt.Dimension(320, 300));
            viewport.doLayout();
            assertThat(list.getCellBounds(0, 0).height).isEqualTo(wide);
        });
    }

    @Test
    void referenceFiltersByCourseModuleAndText() throws Exception {
        onEdt(() -> {
            click("nav.REFERENCE");
            var course = component("reference.course", JComboBox.class);
            var module = component("reference.module", JComboBox.class);
            var matches = component("reference.matches", javax.swing.JList.class);
            var field = component("reference.search", JTextField.class);
            course.setSelectedIndex(1);
            var linux = context.courses().getFirst();
            assertThat(matches.getModel().getSize()).isEqualTo(linux.lessons().size());
            module.setSelectedIndex(1);
            assertThat(matches.getModel().getSize()).isEqualTo(linux.modules().getFirst().lessons().size());
            field.setText("pwd");
            assertThat(matches.getModel().getSize()).isPositive();
            course.setSelectedIndex(2);
            assertThat(module.getSelectedIndex()).isZero();
            assertThat(matches.getModel().getSize()).isZero();
            field.setText("");
            assertThat(matches.getModel().getSize()).isEqualTo(context.courses().get(1).lessons().size());
        });
    }

    @Test
    void backRestoresReadingPositionAndFailedQuizLeavesNextLocked() throws Exception {
        onEdt(() -> {
            click("dashboard.COURSES");
            frame.validate();
            var scroll = component("courses.scroll", javax.swing.JScrollPane.class);
            scroll.getVerticalScrollBar().setValue(320);
            int before = scroll.getViewport().getViewPosition().y;
            assertThat(before).isPositive();
            click("lesson.practice");
            click("practice.back");
            frame.validate();
            assertThat(scroll.getViewport().getViewPosition().y).isEqualTo(before);
            assertThat(component("lesson.review", AbstractButton.class).isEnabled()).isFalse();
            click("lesson.complete");
            assertThat(component("lesson.review", AbstractButton.class).isEnabled()).isFalse();
            click("lesson.practice");
            var input = component("practice.input", JTextField.class);
            input.setText("pwd");
            input.postActionEvent();
            click("practice.next");
            input.setText("pwd -P");
            input.postActionEvent();
            click("practice.back");
            click("nav.QUIZZES");
            assertThat(component("quiz.topics", JComboBox.class).getItemCount()).isOne();
            click("quiz.topic");
            click("quiz.next");
            click("quiz.next");
            click("quiz.submit");
            click("quiz.review");
            assertThat(component("quiz.explanation", javax.swing.JTextArea.class).getText()).contains("Example 2", "pwd -L");
            click("quiz.lesson");
            assertThat(component("lesson.next", AbstractButton.class).isEnabled()).isFalse();
        });
    }

    @Test
    void lockedReferenceIsReadableButCannotBypassTheFirstCheckpoint() throws Exception {
        onEdt(() -> {
            click("nav.REFERENCE");
            component("reference.search", JTextField.class).setText("uniq");
            click("reference.open");
            assertThat(context.progress().current().recent()).containsExactly("linux-1");
            click("nav.QUIZZES");
            assertThat(component("quiz.start.linux", AbstractButton.class).isEnabled()).isFalse();
            assertThat(find(frame, "quiz.topics")).isNull();
            click("nav.PRACTICE");
            var first = context.courses().stream().map(c -> c.lessons().getFirst().id()).toList();
            assertThat(component("practice.exercise", JComboBox.class).getItemCount()).isEqualTo(
                    (int) context.practice().exercises().stream().filter(e -> first.contains(e.lessonId())).count());
            click("nav.MASTERY");
            var tabs = component("mastery.tabs", javax.swing.JTabbedPane.class);
            assertThat(tabs.indexOfTab("Games")).isNegative();
            tabs.setSelectedIndex(tabs.indexOfTab("Flashcards"));
            click("mastery.reveal");
            click("mastery.known");
            assertThat(context.progress().current().attempts()).isEmpty();
            assertThat(context.progress().current().exercises()).isEmpty();
        });
    }

    @Test void roadmapUsesSavedCheckpointsAndExistingOptionalReview() throws Exception {
        completeCheckpoint("linux-1");
        completeCheckpoint("linux-2");
        disposeFrame();
        showFrame();
        onEdt(() -> {
            click("dashboard.roadmap");
            assertThat(component("map.node.module:linux-3", AbstractButton.class)
                    .getAccessibleContext().getAccessibleName()).contains("Available");
            click("map.node.review:module:linux-1");
            assertThat(component("quiz.title", javax.swing.JLabel.class).getText()).contains("Module");
            assertThat(context.progress().current().attempts()).hasSize(2);
        });
    }

    private void completeCheckpoint(String id) {
        var progress = context.progress();
        progress.completeLesson(id);
        context.practice().exercises().stream().filter(e -> e.lessonId().equals(id))
                .forEach(e -> progress.completeExercise(e.id()));
        progress.record(new com.devlearn.model.QuizAttempt(id, "topic:" + id, 2, 2, 1));
    }

    @Test
    void referenceToTransferProjectAndTopicReview() throws Exception {
        for (var lesson : context.courses().getFirst().lessons()) {
            if (lesson.id().equals("linux-uniq")) break;
            completeCheckpoint(lesson.id());
        }
        onEdt(() -> {
            click("themeToggle");
            int initial = Integer.parseInt(component("mastery.xp", javax.swing.JLabel.class).getText().split(" ")[0]);
            click("nav.REFERENCE");
            var filter = component("reference.search", JTextField.class);
            filter.setText("no-such-topic");
            assertThat(component("reference.matches", javax.swing.JList.class).getModel().getSize()).isZero();
            filter.setText("uniq");
            click("reference.open");
            assertThat(context.progress().current().recent().getFirst()).isEqualTo("linux-uniq");
            click("lesson.practice.2");
            var input = component("practice.input", JTextField.class);
            input.setText("sort stock | uniq -d");
            input.postActionEvent();
            assertThat(context.progress().current().exercises()).doesNotContain("linux-uniq-lab-2");
            input.setText("sort stock | uniq -D");
            input.postActionEvent();
            click("nav.COURSES");
            click("lesson.complete");
            click("lesson.practice");
            input.setText("sort stock | uniq -d");
            input.postActionEvent();
            click("practice.back");
            click("lesson.practice.3");
            for (String command : new String[]{"sort stock", "sort stock | uniq -d", "sort stock | uniq -D"}) {
                input.setText(command);
                input.postActionEvent();
            }
            click("nav.COURSES");
            click("lesson.review");
            for (String answer : new String[]{"-c", "sort stock | uniq -d", "sort stock | uniq -D"}) {
                component("quiz.answer", JTextField.class).setText(answer);
                click("quiz.next");
            }
            chooseExample("uniq stock");
            click("quiz.submit");
            assertThat(component("quiz.score", javax.swing.JLabel.class).getText()).contains("100%");
            click("quiz.retry");
            assertThat(component("quiz.answer", JTextField.class).getText()).isEmpty();
            click("nav.MASTERY");
            assertThat(component("mastery.xp", javax.swing.JLabel.class).getText()).startsWith((initial + 200) + " XP");
            component("mastery.tabs", javax.swing.JTabbedPane.class).setSelectedIndex(1);
            click("mastery.reveal");
            click("mastery.again");
        });
        disposeFrame();
        showFrame();
        assertThat(context.progress().current().exercises()).contains("linux-uniq-lab-2", "project-stock");
        assertThat(context.progress().current().attempts().getLast().courseId()).isEqualTo("topic:linux-uniq");
    }

    @Test
    void lessonToPracticeAndBackSurvivesRestart() throws Exception {
        onEdt(() -> {
            frame.setSize(960, 640);
            click("nav.COURSES");
            click("course.linux");
            assertThat(component("lesson.linux-2", AbstractButton.class).isEnabled()).isFalse();
            click("lesson.linux-1");
            click("lesson.reveal");
            assertThat(component("lesson.answer", Component.class).isShowing()).isTrue();
            click("lesson.complete");
            assertThat(component("lesson.next", AbstractButton.class).isEnabled()).isFalse();
            click("lesson.practice");
            var input = component("practice.input", JTextField.class);
            input.setText("pwd ; echo not-supported");
            input.postActionEvent();
            assertThat(context.progress().current().exercises()).isEmpty();
            input.setText("  pwd  ");
            input.postActionEvent();
            assertThat(context.progress().current().exercises()).containsExactly("linux-1");
            click("practice.next");
            input.setText("pwd -P");
            input.postActionEvent();
            click("practice.back");
            assertThat(component("lesson.next", AbstractButton.class).isEnabled()).isFalse();
            click("lesson.review");
            component("quiz.answer", JTextField.class).setText("-L");
            click("quiz.next");
            assertThat(frame.getGlassPane().isVisible()).isTrue();
            component("quiz.answer", JTextField.class).setText("pwd -P");
            click("quiz.next");
            chooseExample("pwd");
            click("quiz.submit");
            click("quiz.back");
            click("lesson.next");
            assertThat(context.progress().current().recent().getFirst()).isEqualTo("linux-2");
            click("nav.PROGRESS");
            assertThat(component("metric.Exercises", javax.swing.JLabel.class).getText()).isEqualTo("2");
        });
        disposeFrame();
        showFrame();
        onEdt(() -> {
            assertThat(context.progress().current().lessons()).containsExactly("linux-1");
            assertThat(context.progress().current().unassisted()).containsExactlyInAnyOrder("linux-1", "linux-1-lab-2");
            click("dashboard.COURSES");
            assertThat(context.progress().current().recent().getFirst()).isEqualTo("linux-2");
        });
    }

    private void chooseExample(String text) {
        for (int i = 0; i < 3; i++) {
            String name = "quiz.option." + i;
            if (text.equals(component(name, AbstractButton.class).getText())) {
                click(name);
                return;
            }
        }
        throw new AssertionError("Missing example: " + text);
    }

    private void click(String name) {
        var button = component(name, AbstractButton.class);
        assertThat(button.isShowing() && button.isEnabled()).as(name).isTrue();
        button.doClick(0);
    }

    @Test
    void resetRequiresConfirmationAndClearsSavedHistory() throws Exception {
        onEdt(() -> {
            click("dashboard.COURSES");
            click("lesson.complete");
            click("openSettings");
            confirmReset(javax.swing.JOptionPane.NO_OPTION);
            assertThat(context.progress().current().lessons()).isNotEmpty();
            confirmReset(javax.swing.JOptionPane.YES_OPTION);
            assertThat(context.progress().current().lessons()).isEmpty();
        });
        disposeFrame();
        showFrame();
        assertThat(context.progress().current()).isEqualTo(com.devlearn.model.UserProgress.empty());
    }

    private void confirmReset(int answer) {
        SwingUtilities.invokeLater(() -> {
            for (var window : frame.getOwnedWindows()) {
                if (window instanceof javax.swing.JDialog dialog && dialog.isShowing()) {
                    for (var child : dialog.getContentPane().getComponents()) {
                        if (child instanceof javax.swing.JOptionPane pane) pane.setValue(answer);
                    }
                    dialog.dispose();
                }
            }
        });
        click("resetProgress");
    }

    @Test
    void restoresAppearanceAfterRestartAtMinimumSize() throws Exception {
        onEdt(() -> {
            frame.setSize(960, 640);
            component("openSettings", AbstractButton.class).doClick(0);
            component("settings.theme", AbstractButton.class).doClick(0);
            component("fontSize", JComboBox.class).setSelectedItem(18);
            assertThat(component("page.SETTINGS", JPanel.class).isShowing()).isTrue();
        });
        disposeFrame();
        showFrame();
        onEdt(() -> {
            assertThat(com.formdev.flatlaf.FlatLaf.isLafDark()).isFalse();
            assertThat(component("fontSize", JComboBox.class).getSelectedItem()).isEqualTo(18);
            assertThat(component("searchField", JTextField.class).getFont().getSize()).isEqualTo(18);
        });
    }

    @Test
    void opensWithVisibleDashboardAndUsableSize() throws Exception {
        onEdt(() -> {
            assertThat(frame.isShowing()).isTrue();
            assertThat(frame.getWidth()).isGreaterThanOrEqualTo(frame.getMinimumSize().width);
            assertThat(frame.getHeight()).isGreaterThanOrEqualTo(frame.getMinimumSize().height);
            JPanel dashboard = component("page.DASHBOARD", JPanel.class);
            assertThat(dashboard.isShowing()).isTrue();
            assertThat(dashboard.getWidth()).isPositive();
            assertThat(dashboard.getHeight()).isPositive();
        });
    }

    @Test
    void navigationShowsOnlyTheRequestedPage() throws Exception {
        for (Page page : Page.values()) {
            onEdt(() -> component("nav." + page.name(), AbstractButton.class).doClick(0));
            onEdt(() -> {
                for (Page candidate : Page.values()) {
                    String name = "page." + candidate.name();
                    assertThat(component(name, JPanel.class).isShowing())
                            .as("%s showing after navigating to %s", name, page)
                            .isEqualTo(candidate == page);
                }
            });
        }
    }

    @Test
    void dashboardCardsAndKeyboardShortcutsNavigateWithoutHoverShift() throws Exception {
        onEdt(() -> {
            for (Page page : new Page[]{Page.COURSES, Page.PRACTICE, Page.QUIZZES, Page.PROGRESS}) {
                AbstractButton card = component("dashboard." + page.name(), AbstractButton.class);
                var bounds = card.getBounds();
                card.getModel().setRollover(true);
                frame.validate();
                assertThat(card.getBounds()).isEqualTo(bounds);
                card.doClick(0);
                assertThat(component("page." + page.name(), JPanel.class).isShowing()).isTrue();
                var shortcut = javax.swing.KeyStroke.getKeyStroke("alt 1");
                var action = frame.getRootPane().getActionForKeyStroke(shortcut);
                assertThat(action).isNotNull();
                action.actionPerformed(new java.awt.event.ActionEvent(frame, 0, "alt 1"));
                assertThat(component("page.DASHBOARD", JPanel.class).isShowing()).isTrue();
            }
        });
    }

    @Test
    void searchHandlesUnknownQueriesAndOpensFirstMatch() throws Exception {
        onEdt(() -> {
            JTextField search = component("searchField", JTextField.class);
            search.setText("not a page");
            search.postActionEvent();
            assertThat(component("page.DASHBOARD", JPanel.class).isShowing()).isTrue();
            search.setText(" QUIZ ");
            search.postActionEvent();
            assertThat(component("page.QUIZZES", JPanel.class).isShowing()).isTrue();
            assertThat(search.getText()).isEmpty();
        });
    }

    @Test
    void dashboardFitsAtMinimumAndDesktopSizes() throws Exception {
        Path directory = CAPTURE ? Files.createDirectories(Path.of("target/screenshots")) : null;
        for (int width : new int[]{960, 1280}) {
            int height = width == 960 ? 640 : 800;
            onEdt(() -> frame.setSize(width, height));
            for (String theme : new String[]{"dark", "light"}) {
                BufferedImage image = CAPTURE ? new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB) : null;
                onEdt(() -> {
                    if (theme.equals("dark") != com.formdev.flatlaf.FlatLaf.isLafDark()) {
                        component("themeToggle", AbstractButton.class).doClick(0);
                    }
                    frame.validate();
                    var scroll = component("dashboard.scroll", javax.swing.JScrollPane.class);
                    assertThat(scroll.getHorizontalScrollBar().isVisible()).isFalse();
                    assertThat(scroll.getViewport().getViewPosition().y).isZero();
                    AbstractButton active = component("nav.DASHBOARD", AbstractButton.class);
                    assertThat(active.getBackground().getRGB()).isEqualTo(new Color(0x2563EB).getRGB());
                    assertThat(active.getForeground().getRGB()).isEqualTo(Color.WHITE.getRGB());
                    for (Page page : Page.values()) {
                        AbstractButton button = component("nav." + page.name(), AbstractButton.class);
                        assertThat(button.isShowing()).isTrue();
                        assertThat(button.getY() + button.getHeight()).isLessThanOrEqualTo(button.getParent().getHeight());
                    }
                    if (!CAPTURE) return;
                    var graphics = image.createGraphics();
                    try {
                        frame.printAll(graphics);
                    } finally {
                        graphics.dispose();
                    }
                    var point = SwingUtilities.convertPoint(active, active.getWidth() - 18, active.getHeight() / 2, frame);
                    Color fill = new Color(image.getRGB(point.x, point.y));
                    assertThat(fill.getBlue() - fill.getRed()).as("Rendered active navigation fill").isGreaterThan(100);
                });
                if (CAPTURE) ImageIO.write(image, "png", directory.resolve(theme + "-" + width + ".png").toFile());
            }
        }
    }

    @Test
    void themeToggleChangesAndRestoresPanelColor() throws Exception {
        onEdt(() -> {
            AbstractButton toggle = component("themeToggle", AbstractButton.class);
            assertThat(toggle.isShowing()).isTrue();
            Color dark = UIManager.getColor("Panel.background");
            toggle.doClick(0);
            assertThat(UIManager.getColor("Panel.background")).isNotNull().isNotEqualTo(dark);
            toggle.doClick(0);
            assertThat(UIManager.getColor("Panel.background")).isEqualTo(dark);
        });
    }

    private <T extends Component> T component(String name, Class<T> type) {
        Component match = find(frame, name);
        assertThat(match).as(name).isInstanceOf(type);
        return type.cast(match);
    }

    private static Component find(Container parent, String name) {
        for (Component child : parent.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            if (child instanceof Container nested) {
                Component match = find(nested, name);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private static void onEdt(Runnable action) throws Exception {
        try {
            SwingUtilities.invokeAndWait(action);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof AssertionError failure) {
                throw failure;
            }
            throw e;
        }
    }
}
