package com.devlearn.ui;

import com.devlearn.ui.learning.ReadingPage;

import javax.swing.*;
import java.awt.*;
import java.math.BigInteger;

/** Two positive counts. A fresh view has no connection to the progress store. */
final class CountExplorer extends JPanel {
    @FunctionalInterface
    interface Calculation {
        String at(int x, int y);
    }

    record Activity(String title, String instruction, String first, String second,
                    int initialX, int initialY, Calculation result) {}

    static String fraction(int top, int bottom) {
        int factor = BigInteger.valueOf(top).gcd(BigInteger.valueOf(bottom)).intValueExact();
        int denominator = bottom / factor;
        return denominator == 1 ? String.valueOf(top / factor) : top / factor + "/" + denominator;
    }

    CountExplorer(int size, Activity activity) {
        super(new ReadingPage.Stack(5));
        setOpaque(false);
        Font font = UIManager.getFont("Label.font").deriveFont((float) size);
        var x = slider("math.count.x", activity.first(), activity.initialX(), 24, font);
        var y = slider("math.count.y", activity.second(), activity.initialY(), 12, font);
        var result = new JTextArea();
        result.setName("math.count.result");
        result.setEditable(false);
        result.setOpaque(false);
        result.setFont(font);
        result.setForeground(UIManager.getColor("Label.foreground"));
        result.setLineWrap(true);
        result.setWrapStyleWord(true);
        result.getAccessibleContext().setAccessibleName(activity.title() + " result");
        add(result);
        Runnable update = () -> {
            result.setText(activity.result().at(x.getValue(), y.getValue()));
            result.setCaretPosition(0);
            revalidate();
        };
        x.addChangeListener(e -> update.run());
        y.addChangeListener(e -> update.run());
        update.run();
    }

    private JSlider slider(String id, String title, int initial, int limit, Font font) {
        var slider = new JSlider(1, limit, initial);
        slider.setName(id);
        slider.setOpaque(false);
        slider.getAccessibleContext().setAccessibleName(title);
        var label = new JLabel(title + ": " + initial);
        label.setFont(font);
        label.setLabelFor(slider);
        slider.addChangeListener(e -> label.setText(title + ": " + slider.getValue()));
        add(label);
        add(slider);
        return slider;
    }
}
