package com.devlearn.ui;

import com.devlearn.mastery.StudyPlan;
import com.devlearn.mastery.StudyPlan.Item;
import com.devlearn.model.QuizAttempt;
import javax.swing.*;
import java.awt.*;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

final class StudyPanel extends JPanel {
    private final StudyPlan plan;
    private final Set<String> practiceIds;
    private final JComboBox<String> subject=new JComboBox<>();
    private final JList<Item> topics=new JList<>();
    private final JTextArea details=new JTextArea();
    private final JButton prerequisite=new JButton();
    private final JButton lesson=new JButton("Lesson"), exercise=new JButton("Practice lab"),
            review=new JButton("Adaptive practice"), quiz=new JButton("Topic quiz");

    StudyPanel(StudyPlan plan,List<QuizAttempt> reviews,int fontSize,Consumer<String> openLesson,
               Consumer<String> openExercise,Consumer<String> openQuiz,Consumer<Item> openStudy) {
        super(new BorderLayout(8,8));
        this.plan=plan;
        practiceIds=reviews.stream().map(QuizAttempt::id).collect(Collectors.toSet());
        setBorder(BorderFactory.createEmptyBorder(8,8,8,8));
        var header=new JPanel(new BorderLayout(8,4));
        var summary=new JLabel(plan.summary());
        summary.setName("study.summary");
        summary.setFont(summary.getFont().deriveFont(Font.BOLD,(float)fontSize));
        header.add(summary);
        subject.addItem("All subjects");
        plan.items().stream().map(Item::subject).distinct().sorted().forEach(subject::addItem);
        subject.setName("study.subject");
        subject.getAccessibleContext().setAccessibleName("Filter study topics by subject");
        subject.addActionListener(e -> filter());
        header.add(subject,BorderLayout.EAST);
        add(header,BorderLayout.NORTH);
        topics.setName("study.topics");
        topics.setFont(topics.getFont().deriveFont((float)fontSize));
        topics.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        topics.getAccessibleContext().setAccessibleName("Suggested topics in priority order");
        topics.addListSelectionListener(e -> showTopic());
        details.setName("study.details");
        details.getAccessibleContext().setAccessibleName("Study recommendation and retention history");
        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setFont(summary.getFont().deriveFont(Font.PLAIN));
        details.setMargin(new Insets(8,10,8,10));
        var split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,new JScrollPane(topics),new JScrollPane(details));
        split.setDividerLocation(125);
        split.setResizeWeight(.36);
        add(split);
        var buttons=new JPanel(new GridLayout(2,2,6,4));
        bind(buttons,lesson,"lesson",i -> openLesson.accept(i.id()));
        bind(buttons,exercise,"lab",i -> openExercise.accept(i.exercise()));
        bind(buttons,review,"practice",openStudy);
        bind(buttons,quiz,"quiz",i -> openQuiz.accept(i.id()));
        var actions=new JPanel(new BorderLayout(0,4));
        prerequisite.setName("study.prerequisite");
        prerequisite.addActionListener(e -> openLesson.accept(topics.getSelectedValue().prerequisite().id()));
        actions.add(prerequisite,BorderLayout.NORTH);
        actions.add(buttons);
        add(actions,BorderLayout.SOUTH);
        filter();
    }

    private void bind(JPanel panel,JButton button,String name,Consumer<Item> action) {
        button.setName("study."+name);
        button.addActionListener(e -> action.accept(topics.getSelectedValue()));
        panel.add(button);
    }

    private void filter() {
        topics.setListData(plan.items().stream().filter(i -> subject.getSelectedIndex()==0 ||
                i.subject().equals(subject.getSelectedItem())).toArray(Item[]::new));
        if (topics.getModel().getSize()>0) topics.setSelectedIndex(0);
        else showTopic();
    }

    private void showTopic() {
        var item=topics.getSelectedValue();
        prerequisite.setVisible(item!=null && item.prerequisite()!=null);
        if (prerequisite.isVisible()) {
            prerequisite.setText("Review prerequisite · "+item.prerequisite().title());
            prerequisite.setToolTipText(prerequisite.getText());
        }
        boolean ready=item!=null && item.ready();
        Availability.set(lesson,item!=null,"Select an unlocked topic.");
        Availability.set(exercise,item!=null && !item.exercise().isEmpty(),"No unfinished exercise for this lesson.");
        Availability.set(review,ready,"Complete the lesson and required labs to practice a topic quiz.");
        Availability.set(quiz,ready,"Complete the lesson and required labs to take the full topic quiz.");
        if (item==null) {
            details.setText("No unlocked topics to recommend.");
            return;
        }
        var text=new StringBuilder(item.toString()).append("\n").append(item.reason());
        if (ready) {
            text.append("\n\nAdaptive practice · ").append(switch(item.level()) {
                case GUIDED -> "Guided with lesson tips";
                case STANDARD -> "Standard, without hints";
                case RECALL -> "Recall before revealing choices";
            }).append("\nOnly the full topic quiz counts toward the checkpoint.");
            if (!item.history().isEmpty()) {
                text.append("\n\n").append(item.retention()).append("\nRecent results · newest first");
                item.history().reversed().stream().limit(5).forEach(a -> text.append("\n")
                        .append(Instant.ofEpochMilli(a.timestamp()).atZone(ZoneId.systemDefault()).toLocalDate())
                        .append(practiceIds.contains(a.id())?" · Adaptive practice":" · Topic quiz")
                        .append(" · ").append(a.correct()).append("/").append(a.total()).append(" (").append(a.percent()).append("%)"));
                if (item.due()!=null) text.append("\nReview date: ").append(item.due());
            }
        }
        text.append("\n\nDaily goal · Score 80% or higher on up to three different topics today, in practice or a topic quiz. ")
                .append("The list prioritizes weak results, due reviews and unfinished checkpoints. Upcoming reviews can wait.")
                .append("\n\nSpacing · After a pass, return in 1, 3, 7, 14 and then 30 days. Only checks on or after the due date count as delayed. ")
                .append("An early pass keeps the date. A score below 80% restarts the schedule.");
        details.setText(text.toString());
        details.setCaretPosition(0);
    }
}
