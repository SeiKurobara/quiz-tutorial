package com.devlearn.model;

public record AppSettings(boolean dark, int fontSize, boolean animate, boolean sound) {
    public AppSettings(boolean dark, int fontSize) {
        this(dark, fontSize, true, false);
    }
    public AppSettings {
        if (fontSize != 14 && fontSize != 16 && fontSize != 18) {
            throw new IllegalArgumentException("Font size must be 14, 16 or 18");
        }
    }

    public static AppSettings defaults() {
        return new AppSettings(true, 14);
    }
}
