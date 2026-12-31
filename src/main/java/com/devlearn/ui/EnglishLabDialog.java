package com.devlearn.ui;

import com.devlearn.curriculum.EnglishResearch.Skill;
import com.devlearn.mastery.EnglishSkillLab;
import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;

final class EnglishLabDialog extends JDialog {
    private final EnglishSkillLab lab;
    private final JTextArea prompt = text("skill.prompt");
    private final JTextArea feedback = text("skill.feedback");
    private final JTextField input = new JTextField();
    private Skill skill;
    private boolean saved;

    EnglishLabDialog(Window owner, EnglishSkillLab lab, int size, Consumer<String> open) {
        super(owner, "English · Skill labs", ModalityType.APPLICATION_MODAL);
        this.lab = lab;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        Availability.install(getRootPane());
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        var font = UIManager.getFont("Label.font").deriveFont((float)size);
        var choose = new JComboBox<>(lab.skills().toArray(Skill[]::new));
        choose.setName("skill.choose");
        choose.getAccessibleContext().setAccessibleName("Unlocked English skills");
        skill = choose.getItemAt(0);
        choose.addActionListener(e -> {
            lab.save(skill, input.getText());
            skill = (Skill) choose.getSelectedItem();
            showTask();
        });
        input.setName("skill.answer");
        input.getAccessibleContext().setAccessibleName("Practice answer");
        input.addActionListener(e -> check());
        var header = new JPanel(new BorderLayout(6, 6));
        header.add(choose, BorderLayout.NORTH);
        header.add(new JScrollPane(prompt));
        header.add(input, BorderLayout.SOUTH);
        var actions = new JPanel(new GridLayout(2, 3, 6, 6));
        actions.add(button("hint", "Hint", () -> explain(lab.current(skill).hint())));
        actions.add(button("check", "Check", this::check));
        actions.add(button("reveal", "Show answer", () -> explain(lab.current(skill).evidence())));
        actions.add(button("lesson", "Open lesson", () -> {
            String id = lab.current(skill).lesson();
            dispose();
            open.accept(id);
        }));
        actions.add(button("next", "Next", () -> {
            lab.next(skill);
            showTask();
        }));
        actions.add(button("close", "Close", this::dispose));
        for (var control : actions.getComponents()) control.setFont(font);
        for (var control : new JComponent[]{choose, prompt, feedback, input}) control.setFont(font);
        var main = new JPanel(new BorderLayout(8, 8));
        main.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        var reading = new JPanel(new GridLayout(2, 1, 0, 8));
        reading.add(header);
        reading.add(new JScrollPane(feedback));
        main.add(reading);
        main.add(actions, BorderLayout.SOUTH);
        setContentPane(main);
        setSize(Math.min(780, owner.getWidth()-30), Math.min(620, owner.getHeight()-30));
        setLocationRelativeTo(owner);
        showTask();
    }

    private void showTask() {
        var task = lab.current(skill);
        prompt.setText(task.title() + " · " + (lab.position(skill) + 1) + "/" + lab.count(skill)
                + "\n\n" + task.prompt());
        prompt.getAccessibleContext().setAccessibleName("Practice prompt");
        feedback.getAccessibleContext().setAccessibleName("Practice feedback");
        prompt.setCaretPosition(0);
        input.setText(lab.draft(skill));
        input.getAccessibleContext().setAccessibleDescription(task.prompt());
        explain("Practise unlocked lessons only. No grades, XP or checkpoints. Enter checks your answer. "
                + "Next clears this answer and cycles through the skill. Close keeps unfinished answers in this window.");
    }

    private void check() {
        var task = lab.current(skill);
        if (input.getText().isBlank()) explain("Type an answer or choose Hint.");
        else if (task.matches(input.getText())) explain("Correct. " + task.evidence());
        else explain("Try again. " + task.hint() + "\nChoose Show answer to compare with the worked example.");
        input.selectAll();
        input.requestFocusInWindow();
    }

    private void explain(String value) {
        feedback.setText(value);
        feedback.setCaretPosition(0);
    }

    @Override public void dispose() {
        if (!saved && skill != null) {
            lab.save(skill, input.getText());
            saved = true;
        }
        super.dispose();
    }

    private static JTextArea text(String name) {
        var area = new JTextArea();
        area.setName(name);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setMargin(new Insets(8, 8, 8, 8));
        return area;
    }

    private static JButton button(String name, String label, Runnable action) {
        var button = new JButton(label);
        button.setName("skill." + name);
        button.addActionListener(e -> action.run());
        return button;
    }
}
