package com.devlearn.ui;

import com.devlearn.repository.local.JsonSettingsRepository;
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
    private MainFrame frame;
    @TempDir Path directory;
    private SettingsService settings;

    @BeforeEach
    void showFrame() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Requires a display");
        settings = new SettingsService(new JsonSettingsRepository(directory.resolve("settings.json")));
        onEdt(() -> {
            frame = new ApplicationContext(settings).createMainFrame();
            frame.setVisible(true);
        });
    }

    @AfterEach
    void disposeFrame() throws Exception {
        if (frame != null) {
            onEdt(frame::dispose);
            assertThat(settings.awaitShutdown(5, TimeUnit.SECONDS)).isTrue();
        }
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
        Path directory = Files.createDirectories(Path.of("target/screenshots"));
        for (int width : new int[]{960, 1280}) {
            int height = width == 960 ? 640 : 800;
            onEdt(() -> frame.setSize(width, height));
            for (String theme : new String[]{"dark", "light"}) {
                BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                onEdt(() -> {
                    if (theme.equals("dark") != com.formdev.flatlaf.FlatLaf.isLafDark()) {
                        component("themeToggle", AbstractButton.class).doClick(0);
                    }
                    frame.validate();
                    AbstractButton active = component("nav.DASHBOARD", AbstractButton.class);
                    assertThat(active.getBackground().getRGB()).isEqualTo(new Color(0x2563EB).getRGB());
                    assertThat(active.getForeground().getRGB()).isEqualTo(Color.WHITE.getRGB());
                    for (Page page : Page.values()) {
                        AbstractButton button = component("nav." + page.name(), AbstractButton.class);
                        assertThat(button.isShowing()).isTrue();
                        assertThat(button.getY() + button.getHeight()).isLessThanOrEqualTo(button.getParent().getHeight());
                    }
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
                ImageIO.write(image, "png", directory.resolve(theme + "-" + width + ".png").toFile());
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
