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
        apply(dark, fontSize, false);
    }

    public static void apply(boolean dark, int fontSize, boolean contrast) {
        UIManager.put("defaultFont", null);
        if (!(dark ? FlatDarkLaf.setup() : FlatLightLaf.setup())) {
            throw new IllegalStateException("Unable to install FlatLaf");
        }
        UIManager.put("Panel.background", new ColorUIResource(contrast ? (dark ? 0 : 0xFFFFFF) : (dark ? 0x111827 : 0xF9FAFB)));
        UIManager.put("defaultFont", new FontUIResource(UIManager.getFont("Label.font").deriveFont((float) fontSize)));
        UIManager.put("Label.foreground", new ColorUIResource(contrast ? (dark ? 0xFFFFFF : 0) : (dark ? 0xF9FAFB : 0x111827)));
        UIManager.put("Button.disabledText", contrast ? new ColorUIResource(dark ? 0xDDDDDD : 0x333333) : null);
        UIManager.put("Component.focusWidth", contrast ? 3 : null);
        UIManager.put("DevLearn.contrast", contrast);
        UIManager.put("Component.focusColor", new ColorUIResource(dark ? 0x3B82F6 : 0x2563EB));
        UIManager.put("Button.arc", 12);
        UIManager.put("TextComponent.arc", 12);
        FlatLaf.updateUI();
    }
}
