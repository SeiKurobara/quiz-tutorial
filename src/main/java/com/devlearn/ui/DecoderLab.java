package com.devlearn.ui;

import com.devlearn.visual.TinyDecoder;
import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;

/** A six-stage, hand-weighted decoder. The learner predicts before sampling. */
final class DecoderLab extends JPanel {
    private static final String[] STAGES = {"Tokens", "Embeddings", "Causal attention", "Logits", "Sampling", "Feedback"};
    private static final String[] HELP = {
            "Each space separates words in this toy. Real tokenizers can split a word into several pieces.",
            "The three axes represent pets, programming and drinks. Rotate the projection to compare words.",
            "Read across a row. Each word can use itself and earlier words. A dash masks a future position.",
            "The final row mixes vectors. These raw scores rank possible completions; they need not sum to one.",
            "Adjust the controls. Lower temperatures sharpen the distribution. Predict the highest bar before drawing.",
            "Append the sampled word to the prompt. The next prediction can use the entire expanded sequence."
    };
    private static final String[] MATH = {
            "Positions start at 1 here. Inputs are split on whitespace; punctuation stays attached.",
            "pet/dog/cat = (1,0,0), java/write/code = (0,1,0), drink/cup/tea = (0,0,1). Others = (.2,.2,.2).",
            "One head: Q = K = V = input vectors. Softmax over permitted dot products divided by √3.",
            "The first three logits are 4 × the attention-weighted mean vector. The fourth is a constant 0.5.",
            "For T > 0 use softmax(logits / T). Keep K, normalize, keep the shortest prefix reaching P, normalize again. T = 0 is greedy.",
            "Draw one uniform number in [0,1). Select the first cumulative probability above the draw."
    };
    private final JTextField prompt = new JTextField("my pet");
    private final JLabel title = new JLabel();
    private final JTextArea help = new JTextArea(3, 32);
    private final JSpinner temperature = spin("Temperature", 1.0, 0., 3., .1);
    private final JSpinner k = spin("Top K", 4, 1, 4, 1);
    private final JSpinner p = spin("Top P", 1., .1, 1., .1);
    private final JSlider rotate = new JSlider(-180, 180, 25);
    private final JCheckBox math = new JCheckBox("Math");
    private final JComboBox<String> guess = new JComboBox<>(TinyDecoder.WORDS.toArray(String[]::new));
    private final JButton play = new JButton("Play"), previous = new JButton("Back"), next = new JButton("Step");
    private final JPanel chart = new JPanel() {
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            var g = (Graphics2D) graphics.create();
            try { draw(g, getWidth(), getHeight()); } finally { g.dispose(); }
        }
    };
    private final Timer clock = new Timer(2100, e -> advance());
    private final Consumer<String> finish;
    private TinyDecoder model = new TinyDecoder("my pet");
    private int stage;
    private String sampled;

    DecoderLab(Consumer<String> finish) {
        super(new BorderLayout(8, 8));
        this.finish = finish;
        addHierarchyListener(e -> { if (!isShowing()) pause(); });
        setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        var header = new JPanel(new BorderLayout(8, 8));
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        header.add(title, BorderLayout.NORTH);
        prompt.setName("decoder.prompt");
        prompt.getAccessibleContext().setAccessibleName("Toy prompt, one to eight words");
        header.add(prompt);
        var apply = new JButton("Apply prompt");
        apply.addActionListener(e -> apply());
        prompt.addActionListener(e -> apply());
        header.add(apply, BorderLayout.EAST);
        header.add(math, BorderLayout.WEST);
        help.setEditable(false);
        help.setOpaque(false);
        help.setLineWrap(true);
        help.setWrapStyleWord(true);
        header.add(help, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        chart.setBackground(new Color(0x102039));
        chart.setPreferredSize(new Dimension(680, 240));
        chart.setName("decoder.chart");
        add(chart);
        var bottom = new JPanel(new BorderLayout());
        var knobs = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 2));
        for (var spinner : new JSpinner[]{temperature, k, p}) {
            var label = new JLabel(spinner.getName());
            label.setLabelFor(spinner);
            knobs.add(label);
            knobs.add(spinner);
            spinner.addChangeListener(e -> {
                if (stage == 5) stage = 4;
                render();
            });
        }
        rotate.setPreferredSize(new Dimension(108, 26));
        rotate.getAccessibleContext().setAccessibleName("Rotate embedding view");
        rotate.addChangeListener(e -> chart.repaint());
        knobs.add(new JLabel("Rotate"));
        knobs.add(rotate);
        bottom.add(knobs, BorderLayout.NORTH);
        var actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 4));
        var speed = new JComboBox<>(new String[]{"0.5×", "1×", "2×"});
        speed.setSelectedIndex(1);
        speed.getAccessibleContext().setAccessibleName("Playback speed");
        speed.addActionListener(e -> {
            int delay = 4200 >> speed.getSelectedIndex();
            clock.setDelay(delay);
            clock.setInitialDelay(delay);
        });
        var reset = new JButton("Reset");
        reset.addActionListener(e -> {
            prompt.setText("my pet");
            temperature.setValue(1.);
            k.setValue(4);
            p.setValue(1.);
            rotate.setValue(25);
            guess.setSelectedIndex(0);
            apply();
        });
        math.addActionListener(e -> render());
        previous.addActionListener(e -> { pause(); stage--; render(); });
        play.addActionListener(e -> {
            if (clock.isRunning()) pause();
            else { clock.start(); play.setText("Pause"); }
        });
        next.setName("decoder.next");
        next.addActionListener(e -> { pause(); advance(); });
        guess.setName("decoder.guess");
        guess.getAccessibleContext().setAccessibleName("Predict the most likely token");
        for (var control : new JComponent[]{reset, previous, play, speed, guess, next}) actions.add(control);
        bottom.add(actions);
        add(bottom, BorderLayout.SOUTH);
        render();
    }

    private static JSpinner spin(String label, Number initial, Comparable<?> min, Comparable<?> max, Number step) {
        var spinner = new JSpinner(new SpinnerNumberModel(initial, min, max, step));
        spinner.setName(label);
        spinner.setPreferredSize(new Dimension(78, 32));
        return spinner;
    }

    private void apply() {
        pause();
        try {
            model = new TinyDecoder(prompt.getText());
            stage = 0;
            render();
        } catch (IllegalArgumentException ex) {
            help.setText(ex.getMessage() + ". Previous example is still active.");
        }
    }

    private double[] probabilities() {
        return TinyDecoder.distribution(model.logits(), ((Number) temperature.getValue()).doubleValue(),
                (Integer) k.getValue(), ((Number) p.getValue()).doubleValue());
    }

    private void advance() {
        if (stage == 4) {
            var values = probabilities();
            if (values[guess.getSelectedIndex()] < Arrays.stream(values).max().orElseThrow()) {
                help.setText("Try the longest bar. A draw can differ from the highest probability.");
                return;
            }
            double draw = Math.random();
            int i = 0;
            while (i < values.length - 1 && draw >= values[i]) draw -= values[i++];
            sampled = TinyDecoder.WORDS.get(i);
            finish.accept("predicted");
        } else if (stage == 5) {
            prompt.setText(String.join(" ", model.tokens()) + " " + sampled);
            apply();
            return;
        }
        stage++;
        if (stage == 4) pause();
        render();
    }

    private void render() {
        title.setText("Toy decoder   ·   " + (stage + 1) + " / 6   ·   " + STAGES[stage]);
        help.setText(math.isSelected() ? MATH[stage] : HELP[stage]);
        help.setCaretPosition(0);
        Availability.set(previous, stage > 0, "This is the first stage. Use Step to move forward.");
        Availability.set(play, stage < 4, stage == 4 ? "Predict a word before drawing." : "Append the word or reset to play again.");
        Availability.set(rotate, stage == 1, "Rotation is available in stage 2, Embeddings.");
        guess.setVisible(stage == 4);
        next.setText(stage == 4 ? "Predict & draw" : stage == 5 ? "Append" : "Step");
        Availability.set(next, stage != 5 || model.tokens().size() < 8, "The eight-word window is full. Apply a shorter prompt.");
        if (stage == 5 && model.tokens().size() == 8) help.append(" Window full. Shorten the prompt.");
        chart.getAccessibleContext().setAccessibleName(title.getText() + " " + model.tokens()
                + (stage >= 4 ? " " + TinyDecoder.WORDS + " " + Arrays.toString(probabilities()) : ""));
        chart.repaint();
    }

    private void pause() { clock.stop(); play.setText("Play"); }
    @Override public void removeNotify() { pause(); super.removeNotify(); }

    private void draw(Graphics2D g, int w, int h) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        var tokens = model.tokens();
        int n = tokens.size(), dx = (w - 96) / n;
        g.setFont(getFont().deriveFont(Font.BOLD, 14f));
        g.setColor(Color.WHITE);
        g.drawString("Input: " + String.join(" ", tokens), 16, 24);
        if (stage == 0) {
            for (int i = 0; i < n; i++) {
                int x = 18 + i * dx;
                g.setColor(new Color(i % 2 == 0 ? 0x1559AC : 0x096B65));
                g.fillRoundRect(x, h / 2 - 27, dx - 5, 56, 12, 12);
                g.setColor(Color.WHITE);
                g.drawString("#" + (i + 1), x + 6, h / 2 - 5);
                g.drawString(shortName(tokens.get(i)), x + 6, h / 2 + 16);
            }
        } else if (stage == 1) {
            double a = Math.toRadians(rotate.getValue());
            int cx = w * 3 / 4, cy = h * 2 / 3, scale = h / 3;
            for (int i = 0; i < n; i++) {
                var v = model.vector(i);
                int x = cx + (int)(scale * (v[0] * Math.cos(a) - v[2] * Math.sin(a)));
                int y = cy - (int)(scale * (v[1] - .35 * (v[0] * Math.sin(a) + v[2] * Math.cos(a))));
                g.setColor(Color.getHSBColor((float)i/n, .48f, 1));
                g.drawString((i + 1) + "  " + shortName(tokens.get(i)) + "   " + Arrays.toString(v), 16, 48 + i * ((h - 55) / n));
                g.drawLine(cx, cy, x, y);
                g.fillOval(x - 5, y - 5, 10, 10);
                g.drawString("" + (i + 1), x + 8, y);
            }
        } else if (stage == 2) {
            int dy = (h - 54) / n;
            for (int i = 0; i < n; i++) {
                var row = model.attention(i);
                g.drawString("#" + (i + 1), 88 + i * dx, 46);
                g.drawString(shortName(tokens.get(i)), 10, 52 + i * dy + dy / 2 + 5);
                for (int j = 0; j < n; j++) {
                    int x = 80 + j * dx, y = 52 + i * dy;
                    g.setColor(new Color(23, 49 + (int)(85 * row[j]), 84 + (int)(145 * row[j])));
                    g.fillRect(x, y, dx - 2, dy - 2);
                    g.setColor(Color.WHITE);
                    g.drawString(j > i ? "—" : String.format(Locale.ROOT, "%.2f", row[j]), x + 8, y + dy / 2 + 4);
                }
            }
        } else {
            var values = stage == 3 ? model.logits() : probabilities();
            for (int i = 0; i < values.length; i++) {
                int y = 46 + i * ((h - 76) / 4);
                g.setColor(new Color(0x41CDB6));
                g.fillRoundRect(85, y - 12, (int)((w - 180) * values[i] / (stage == 3 ? 4 : 1)), 16, 8, 8);
                g.setColor(Color.WHITE);
                g.drawString(TinyDecoder.WORDS.get(i), 16, y);
                g.drawString(String.format(Locale.ROOT, stage == 3 ? "%.2f" : "%.1f%%",
                        values[i] * (stage == 3 ? 1 : 100)), w - 81, y);
            }
            if (stage == 5) g.drawString("Sampled next word: " + sampled, 16, h - 14);
        }
    }

    private String shortName(String token) { return token.length() > 6 ? token.substring(0, 5) + "…" : token; }
}
