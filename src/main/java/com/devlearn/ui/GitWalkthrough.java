package com.devlearn.ui;

import com.devlearn.practice.GitGuide;
import javax.swing.*;
import java.awt.*;

final class GitWalkthrough extends JPanel {
    private final GitGuide guide;
    private final GitGraph graph = new GitGraph();
    private final JTextArea notes = new JTextArea();
    private final JButton back = new JButton("Back"), next = new JButton("Step");
    private final JComboBox<String> choice = new JComboBox<>();
    private final JLabel prompt = new JLabel("Next HEAD:");
    private int index;

    GitWalkthrough(GitGuide guide) {
        super(new BorderLayout(8,8));
        this.guide = guide;
        setBorder(BorderFactory.createEmptyBorder(10,10,10,10));
        notes.setEditable(false);
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        notes.setName("guide.notes");
        notes.getAccessibleContext().setAccessibleName("Worked example and feedback");
        graph.setName("guide.graph");
        graph.getAccessibleContext().setAccessibleName("Example graph, ring marks HEAD");
        var split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,new JScrollPane(notes),new JScrollPane(graph));
        split.setResizeWeight(.48);
        split.setDividerLocation(370);
        add(split);
        var controls = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        back.setName("guide.back");
        next.setName("guide.next");
        choice.setName("guide.choice");
        prompt.setLabelFor(choice);
        choice.addItem("Choose…");
        int size = guide.steps().get(guide.prediction()).before().commits().size();
        for (int id=0; id<=size; id++) choice.addItem("C"+id);
        controls.add(back);
        controls.add(prompt);
        controls.add(choice);
        controls.add(next);
        add(controls,BorderLayout.SOUTH);
        back.addActionListener(e -> { index--; display(); });
        next.addActionListener(e -> {
            if (asking() && !guide.predict(choice.getSelectedIndex()-1)) {
                display();
                notes.insert(choice.getSelectedIndex()==0 ? "Choose a commit first.\n\n"
                        : "Try again. Does this command move to an existing tip, create a commit or leave HEAD in place?\n\n",0);
                notes.setCaretPosition(0);
                choice.requestFocusInWindow();
                return;
            }
            index++;
            display();
        });
        display();
    }

    private boolean asking() { return index==guide.prediction() && !guide.passed(); }

    private void display() {
        var steps = guide.steps();
        boolean end = index==steps.size();
        var state = end ? steps.getLast().after() : steps.get(index).before();
        graph.display(state);
        String instruction = end ? "Walkthrough complete. Close this example and solve the challenge in your own repository."
                : "Step " + (index+1) + "/" + steps.size() + "\n$ " + steps.get(index).command()
                + "\n" + steps.get(index).explanation();
        var text = new StringBuilder(instruction);
        if (asking()) text.append("\n\nPredict HEAD after the command. New commits use the next ID, C").append(state.commits().size()).append(".");
        text.append("\n\nCurrent example:\n").append(state.status())
                .append("\nServer main: C").append(state.remote().server().get("main"));
        if (index>0) text.append("\n\n").append(index-1==guide.prediction() ? "Correct prediction. " : "")
                .append("Last result:\n").append(steps.get(index-1).output());
        notes.setText(text.toString());
        notes.setCaretPosition(0);
        choice.setVisible(asking());
        prompt.setVisible(asking());
        next.setText(asking() ? "Check & step" : "Step");
        Availability.set(back,index>0,"Already at the start.");
        Availability.set(next,!end,"Example complete. Close to return to your own repository.");
    }
}
