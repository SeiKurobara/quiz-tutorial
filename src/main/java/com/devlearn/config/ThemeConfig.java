package com.devlearn.config;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;

public final class ThemeConfig {
    private ThemeConfig() {}

    public static void apply(boolean dark, int fontSize) {
        UIManager.put("defaultFont", null);
        if (!(dark ? FlatDarkLaf.setup() : FlatLightLaf.setup())) {
            throw new IllegalStateException("Unable to install FlatLaf");
        }
        UIManager.put("Panel.background", new ColorUIResource(dark ? 0x111827 : 0xF9FAFB));
        UIManager.put("defaultFont", new FontUIResource(UIManager.getFont("Label.font").deriveFont((float) fontSize)));
        UIManager.put("Label.foreground", new ColorUIResource(dark ? 0xF9FAFB : 0x111827));
        UIManager.put("Component.focusColor", new ColorUIResource(dark ? 0x3B82F6 : 0x2563EB));
        UIManager.put("Button.arc", 12);
        UIManager.put("TextComponent.arc", 12);
        FlatLaf.updateUI();
    }
}
