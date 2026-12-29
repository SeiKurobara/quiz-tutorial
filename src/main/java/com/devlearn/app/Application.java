package com.devlearn.app;

import com.devlearn.repository.local.JsonSettingsRepository;
import com.devlearn.service.SettingsService;
import java.nio.file.Path;

import javax.swing.SwingUtilities;

public final class Application {
    private Application() {}

    public static void main(String[] args) {
        var file = Path.of(System.getProperty("user.home"), ".devlearn", "settings.json");
        var settings = new SettingsService(new JsonSettingsRepository(file));
        var context = new ApplicationContext(settings);
        SwingUtilities.invokeLater(() -> {
            context.createMainFrame().setVisible(true);
        });
    }
}
