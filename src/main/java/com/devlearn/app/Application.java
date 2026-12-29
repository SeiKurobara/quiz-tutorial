package com.devlearn.app;

import java.nio.file.Path;

import javax.swing.SwingUtilities;

public final class Application {
    private Application() {}

    public static void main(String[] args) {
        var directory = Path.of(System.getProperty("user.home"), ".devlearn");
        var context = ApplicationContext.load(directory);
        SwingUtilities.invokeLater(() -> context.createMainFrame().setVisible(true));
    }
}
