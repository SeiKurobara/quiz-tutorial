package com.devlearn.app;

import com.devlearn.controller.NavigationController;
import com.devlearn.ui.MainFrame;

public final class ApplicationContext {
    public MainFrame createMainFrame() {
        return new MainFrame(new NavigationController());
    }
}
