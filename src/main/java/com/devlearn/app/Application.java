package com.devlearn.app;

import com.devlearn.config.ThemeConfig;

import javax.swing.SwingUtilities;

public final class Application {
    private Application() {}

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ThemeConfig.apply(true);
            new ApplicationContext().createMainFrame().setVisible(true);
        });
    }
}
