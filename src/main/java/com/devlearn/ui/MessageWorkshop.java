package com.devlearn.ui;

import com.devlearn.ui.learning.ReadingPage;
import com.devlearn.curriculum.EnglishResearch.Workshop;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.List;

/** One optional draft per lesson in this window. Nothing is submitted to the quiz or progress services. */
final class MessageWorkshop extends JPanel {
    private final JTextArea draft = new JTextArea(5, 24);
    private final List<JCheckBox> checks;
    private final JButton compare = new JButton("Compare with a model");
    private final JTextArea model;
    private final JTextArea status = paragraph("");

    MessageWorkshop(Workshop task) {
        super(new ReadingPage.Stack(7));
        setOpaque(false);
        checks = task.checklist().stream().map(JCheckBox::new).toList();
        model = paragraph("One possible message: " + task.model()
                + "\nYour wording can differ. Check the details and revise your draft.");
        add(paragraph(task.prompt() + " Use your own words. This ungraded draft lasts until you close the app or reset progress."));
        draft.setName("writing.draft");
        draft.getAccessibleContext().setAccessibleName(task.prompt());
        draft.setLineWrap(true);
        draft.setWrapStyleWord(true);
        draft.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS,
                getFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS));
        draft.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS,
                getFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS));
        add(new JScrollPane(draft));
        for (int i = 0; i < checks.size(); i++) {
            var check = checks.get(i);
            check.setName("writing.check." + i);
            check.addActionListener(e -> updateStatus());
            add(check);
        }
        status.setName("writing.status");
        add(status);
        compare.setName("writing.compare");
        compare.addActionListener(e -> {
            model.setVisible(!model.isVisible());
            compare.setText(model.isVisible() ? "Hide model" : "Compare with a model");
            revalidate();
            repaint();
        });
        add(compare);
        model.setName("writing.model");
        model.setVisible(false);
        add(model);
        draft.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { edited(); }
            public void removeUpdate(DocumentEvent e) { edited(); }
            public void changedUpdate(DocumentEvent e) { edited(); }
        });
        edited();
    }

    private static JTextArea paragraph(String value) {
        var text = new JTextArea(value);
        text.setEditable(false);
        text.setOpaque(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        return text;
    }

    private void edited() {
        boolean started = !draft.getText().isBlank();
        checks.forEach(check -> {
            check.setSelected(false);
            Availability.set(check, started, "Write a message before reviewing it.");
        });
        Availability.set(compare, started, "Write a first draft to compare.");
        if (!started) {
            model.setVisible(false);
            compare.setText("Compare with a model");
        }
        updateStatus();
    }

    private void updateStatus() {
        long reviewed = checks.stream().filter(AbstractButton::isSelected).count();
        status.setText("Self-review: " + reviewed + "/" + checks.size() + " details checked. "
                + (reviewed == checks.size() ? "Read it once more from the reader’s point of view." : "Editing resets the checklist."));
    }

    void resizeText(int size) {
        var font = UIManager.getFont("Label.font").deriveFont((float)size);
        draft.setFont(font);
        for (var child : getComponents()) child.setFont(font);
    }

    void clearDraft() { draft.setText(""); }
}
