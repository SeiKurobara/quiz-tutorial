package com.devlearn.model;

public record AppSettings(boolean dark, int fontSize, boolean animate, boolean sound, Appearance appearance) {
    public record Appearance(boolean themes, boolean backgrounds, int intensity, boolean motion,
                             boolean reducedMotion, boolean contrast) {
        public Appearance {
            if (intensity < 0 || intensity > 100) throw new IllegalArgumentException("Invalid background intensity");
        }
        public static Appearance defaults() { return new Appearance(true, true, 45, false, false, false); }
    }

    public AppSettings(boolean dark, int fontSize, boolean animate, boolean sound) {
        this(dark, fontSize, animate, sound, Appearance.defaults());
    }
    public AppSettings(boolean dark, int fontSize) {
        this(dark, fontSize, true, false);
    }
    public AppSettings {
        if (appearance == null) throw new IllegalArgumentException("Missing appearance settings");
        if (fontSize != 14 && fontSize != 16 && fontSize != 18) {
            throw new IllegalArgumentException("Font size must be 14, 16 or 18");
        }
    }

    public static AppSettings defaults() {
        return new AppSettings(true, 14);
    }
}
