package com.devlearn.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.Map;

/** Disabled controls cannot receive keyboard focus. F1 exposes the same help at window level. */
final class Availability {
    private static final String REASON = "devlearn.reason";
    private static final String ORIGINAL = "devlearn.originalTip";
    private Availability() {}

    static void set(JComponent control, boolean enabled, String reason) {
        if (control.getClientProperty(REASON) == null && !enabled) {
            control.putClientProperty(ORIGINAL, control.getToolTipText());
            if (control.getClientProperty("devlearn.helpInstalled") == null) {
                control.putClientProperty("devlearn.helpInstalled", true);
                control.addMouseListener(new MouseAdapter() {
                    @Override public void mousePressed(MouseEvent event) {
                        if (control.isEnabled() || !control.isShowing()) return;
                        var popup = new JPopupMenu();
                        var help = new JTextArea(control.getToolTipText(), 0, 32);
                        help.setWrapStyleWord(true);
                        help.setLineWrap(true);
                        help.setEditable(false);
                        help.setOpaque(false);
                        help.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
                        popup.add(help);
                        popup.show(control, 0, control.getHeight());
                    }
                });
            }
        }
        control.setEnabled(enabled);
        if (enabled && control.getClientProperty(REASON) == null) return;
        control.putClientProperty(REASON, enabled ? null : reason);
        control.setToolTipText(enabled ? (String) control.getClientProperty(ORIGINAL) : reason);
        control.getAccessibleContext().setAccessibleDescription(enabled ? null : reason);
    }

    static void install(JRootPane root) {
        root.registerKeyboardAction(e -> explain(root), KeyStroke.getKeyStroke("F1"), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    static void explain(JRootPane root) {
        Map<String, String> reasons = new LinkedHashMap<>();
        collect(root, reasons);
        var text = new StringBuilder();
        reasons.forEach((reason, label) -> text.append(label).append("\n").append(reason).append("\n\n"));
        if (text.isEmpty()) text.append("All actions on this page are available.");
        var help = new JTextArea(text.toString().strip(), 12, 38);
        help.setName("availability.reasons");
        help.setLineWrap(true);
        help.setWrapStyleWord(true);
        help.setEditable(false);
        help.setCaretPosition(0);
        help.getAccessibleContext().setAccessibleName("Unavailable actions");
        JOptionPane.showMessageDialog(root, new JScrollPane(help), "Why is this unavailable?", JOptionPane.INFORMATION_MESSAGE);
    }

    private static void collect(Container parent, Map<String, String> reasons) {
        for (var child : parent.getComponents()) {
            if (!child.isShowing()) continue;
            if (child instanceof JComponent c && !c.isEnabled() && c.getClientProperty(REASON) instanceof String reason) {
                String name = c.getAccessibleContext().getAccessibleName();
                if (name != null && name.startsWith("Locked   ·")) name = "Locked lessons";
                reasons.merge(reason, name == null ? "Control" : name, (a, b) -> a.equals(b) ? a : a + ", " + b);
            }
            if (child instanceof Container nested) collect(nested, reasons);
        }
    }
}
