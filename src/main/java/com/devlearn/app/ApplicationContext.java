package com.devlearn.app;

import com.devlearn.controller.NavigationController;
import com.devlearn.ui.MainFrame;
import com.devlearn.config.ThemeConfig;
import com.devlearn.service.SettingsService;

public record ApplicationContext(SettingsService settings) {
    public MainFrame createMainFrame() {
        ThemeConfig.apply(settings.initial().dark(), settings.initial().fontSize());
        return new MainFrame(new NavigationController(), settings);
    }
}
