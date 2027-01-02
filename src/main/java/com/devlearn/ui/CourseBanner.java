package com.devlearn.ui;

import com.devlearn.model.AppSettings.Appearance;
import com.formdev.flatlaf.FlatLaf;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.*;

/** Offline vector artwork. Keep all labels as Swing components for keyboard and screen-reader access. */
final class CourseBanner extends JPanel {
    private record Palette(int ink, int glow, int shade) {}
    private static Palette palette(String id) {
        return switch (id) {
            case "linux" -> new Palette(0x047857, 0x5EE9B4, 0x064E42);
            case "git" -> new Palette(0xB53B1C, 0xFFAD82, 0x73321F);
            case "docker" -> new Palette(0x0365B8, 0x69DAFF, 0x074981);
            case "llm" -> new Palette(0x6D35BC, 0xD2ADFF, 0x4F288B);
            case "english" -> new Palette(0x9F2354, 0xFFAFCD, 0x751D42);
            case "math" -> new Palette(0x00645D, 0x84F2DC, 0x004D47);
            default -> new Palette(0x2455BA, 0x90BFFF, 0x233E75);
        };
    }

    static Color accent(String id) {
        var p = palette(id);
        return new Color(FlatLaf.isLafDark() ? p.glow : p.ink);
    }

    static void backdrop(Graphics graphics, int w, int h, String id, Appearance options) {
        if (id == null || !options.themes() || !options.backgrounds() || options.contrast() || options.intensity() == 0) return;
        var g = (Graphics2D) graphics.create();
        try {
            var color = accent(id);
            float intensity = options.intensity() / 100f;
            g.setComposite(AlphaComposite.SrcOver.derive(intensity * .32f));
            g.setPaint(new GradientPaint(0, 0, color, w * .6f, h * .6f, UIManager.getColor("Panel.background")));
            g.fillRect(0, 0, w, h);
            g.setComposite(AlphaComposite.SrcOver.derive(intensity * .24f));
            g.setColor(color);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (int y = 0; y < h + 72; y += 72) {
                for (int x = 0; x < w + 120; x += 120) {
                    switch (id) {
                        case "linux" -> {
                            g.drawPolyline(new int[]{x,x+6,x}, new int[]{y-5,y,y+5}, 3);
                            g.drawLine(x+9,y+5,x+17,y+5);
                        }
                        case "git" -> {
                            g.drawLine(x,y,x+120,y);
                            g.draw(new CubicCurve2D.Double(x,y,x+60,y,x+60,y-72,x+120,y-72));
                            g.fillOval(x-4,y-4,8,8);
                        }
                        case "docker" -> cube(g, x+60, y-22, 22);
                        default -> {
                            g.drawLine(x,y,x+60,y-36);
                            g.drawLine(x,y,x+60,y+36);
                            g.drawLine(x+60,y-36,x+120,y);
                            g.drawLine(x+60,y+36,x+120,y);
                            g.fillOval(x-4,y-4,8,8);
                        }
                    }
                }
            }
        } finally { g.dispose(); }
    }

    static void primary(JButton button, String id) {
        var p = palette(id);
        button.putClientProperty("FlatLaf.style", ("arc: 16; margin: 7,12,7,12; background: #%06X; "
                + "foreground: #FFFFFF; focusedBackground: #%06X; hoverBackground: #%06X; pressedBackground: #%06X")
                .formatted(p.ink, p.shade, p.shade, p.shade));
    }

    private final String id;
    private final Appearance options;
    private final Timer timer = new Timer(80, e -> repaint());
    private final JPanel copy = new JPanel(new GridLayout(2, 1, 0, 2));

    CourseBanner(String course, String title, String subtitle, Appearance options) {
        super(new BorderLayout());
        this.options = options;
        id = options.themes() ? course : "";
        setName("banner." + course);
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(12, 78, 12, 18));
        copy.setOpaque(false);
        var heading = new JLabel(title);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, heading.getFont().getSize2D() + 5));
        var detail = new JLabel(subtitle);
        detail.setForeground(options.contrast() ? heading.getForeground() : accent(id));
        detail.setToolTipText(subtitle);
        copy.add(heading);
        copy.add(detail);
        add(copy);
        if (designed() && options.motion() && !options.reducedMotion()) {
            addHierarchyListener(e -> {
                if (isShowing()) timer.start();
                else timer.stop();
            });
        }
    }

    static void fitHeader(JPanel header) {
        var top = ((BorderLayout) header.getLayout()).getLayoutComponent(BorderLayout.NORTH);
        if (top instanceof CourseBanner banner)
            banner.setVisible(!com.devlearn.ui.learning.LearningLayout.shortWindow(header));
    }

    private boolean designed() {
        return options.themes() && options.backgrounds() && options.intensity() > 0 && !options.contrast();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            int w = getWidth(), h = getHeight();
            boolean dark = FlatLaf.isLafDark();
            Color accent = accent(id);
            var surface = new Color(dark ? 0x1B2639 : 0xFFFFFF);
            var shape = new RoundRectangle2D.Double(0, 0, w - 1, h - 1, 22, 22);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(options.contrast() && dark ? Color.BLACK : surface);
            g.fill(shape);
            g.setColor(accent);
            g.draw(shape);
            g.clip(shape);
            if (designed()) {
                float depth = options.intensity() / 100f;
                g.setComposite(AlphaComposite.SrcOver.derive(depth));
                g.setPaint(new GradientPaint(0, 0, surface, w, h, new Color(dark ? palette(id).shade : palette(id).glow)));
                g.fill(shape);
                int start = Math.min(w, 98 + copy.getPreferredSize().width);
                if (w - start > 50) {
                    var art = (Graphics2D) g.create();
                    art.clipRect(start, 0, w - start, h);
                    art.setComposite(AlphaComposite.SrcOver.derive(Math.min(1f, depth * 1.5f)));
                    double scale = Math.min(h / 88., (w - start) / 275.);
                    art.translate(w - 285 * scale, h / 2. - 44 * scale);
                    art.scale(scale, scale);
                    if (timer.isRunning()) art.translate(0, 3 * Math.sin(System.nanoTime() / 1.2e9));
                    art.setColor(accent);
                    art.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    artwork(art);
                    art.dispose();
                }
            }
            g.setComposite(AlphaComposite.SrcOver);
            g.translate(18, (h - 46) / 2);
            g.setColor(new Color(palette(id).ink));
            g.fillRoundRect(0, 0, 46, 46, 15, 15);
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (id) {
                case "linux" -> {
                    g.drawPolyline(new int[]{12, 20, 12}, new int[]{14, 23, 32}, 3);
                    g.drawLine(23, 32, 34, 32);
                }
                case "git" -> {
                    g.drawLine(16, 13, 16, 33);
                    g.draw(new QuadCurve2D.Double(16, 30, 30, 30, 30, 20));
                    for (int[] point : new int[][]{{16,13},{16,33},{30,20}}) g.fillOval(point[0]-4, point[1]-4, 8, 8);
                }
                case "docker" -> cube(g, 23, 10, 12);
                case "math" -> {
                    g.drawLine(12, 23, 34, 23);
                    g.fillOval(20, 12, 6, 6);
                    g.fillOval(20, 28, 6, 6);
                }
                case "llm" -> {
                    for (int i = 0; i < 3; i++) {
                        g.rotate(Math.PI / 3, 23, 23);
                        g.drawOval(8, 17, 30, 12);
                    }
                }
                default -> g.drawRoundRect(12, 11, 22, 24, 5, 5);
            }
        } finally { g.dispose(); }
    }

    private void artwork(Graphics2D g) {
        for (int x = 8; x < 280; x += 16)
            for (int y = 6; y < 88; y += 16) g.fillOval(x, y, 2, 2);
        switch (id) {
            case "math" -> {
                g.drawLine(16, 48, 256, 48);
                for (int x = 16; x <= 256; x += 30) g.drawLine(x, 38, x, 58);
                node(g, 196, 48, 6);
            }
            case "linux" -> {
                g.drawRoundRect(28, 12, 117, 66, 10, 10);
                g.drawLine(28, 29, 145, 29);
                for (int x = 39; x <= 59; x += 10) g.fillOval(x, 19, 4, 4);
                g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 16));
                g.drawString("$ cd src", 39, 49);
                g.drawString("~/src ▌", 39, 68);
                g.drawPolyline(new int[]{145,178,178,209}, new int[]{44,44,69,69}, 4);
                g.drawPolyline(new int[]{178,178,209}, new int[]{44,20,20}, 3);
                for (int y : new int[]{12,61}) g.drawPolygon(new int[]{209,209,224,229,247,247},
                        new int[]{y+17,y,y,y+4,y+4,y+17}, 6);
            }
            case "git" -> {
                g.drawLine(0, 51, 280, 51);
                g.draw(new CubicCurve2D.Double(40,51,80,51,64,17,110,17));
                g.drawLine(110,17,167,17);
                g.draw(new CubicCurve2D.Double(167,17,210,17,194,51,234,51));
                g.draw(new CubicCurve2D.Double(101,51,131,51,122,78,166,78));
                for (int[] point : new int[][]{{40,51},{101,51},{110,17},{167,17},{166,78},{234,51}})
                    node(g, point[0], point[1], 6);
            }
            case "docker" -> {
                for (int x = 58; x < 240; x += 48) cube(g, x, 37, 22);
                for (int x = 82; x < 205; x += 48) cube(g, x, 0, 22);
            }
            default -> {
                for (int layer = 0; layer < 5; layer++) {
                    int x = 18 + layer * 60;
                    for (int y = 12 + layer % 2 * 16; y < 88; y += 32) {
                        if (layer < 4) for (int z = 12 + (1 - layer % 2) * 16; z < 88; z += 32)
                            g.drawLine(x, y, x + 60, z);
                        node(g, x, y, 5);
                    }
                }
            }
        }
    }

    private static void node(Graphics2D g, int x, int y, int r) {
        g.fillOval(x-r, y-r, r*2, r*2);
        g.drawOval(x-r-3, y-r-3, r*2+6, r*2+6);
    }

    private static void cube(Graphics2D g, int x, int y, int r) {
        g.drawPolygon(new int[]{x,x+r,x+r,x,x-r,x-r},
                new int[]{y,y+r/2,y+r*3/2,y+2*r,y+r*3/2,y+r/2}, 6);
        g.drawPolyline(new int[]{x-r,x,x+r}, new int[]{y+r/2,y+r,y+r/2}, 3);
        g.drawLine(x,y+r,x,y+2*r);
    }
}
