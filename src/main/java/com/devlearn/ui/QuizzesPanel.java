package com.devlearn.ui;

import com.devlearn.model.Question;
import com.devlearn.curriculum.Assessment;
import com.devlearn.visual.DecoderQuestion;
import com.devlearn.model.QuestionType;
import com.devlearn.model.Quiz;
import com.devlearn.model.QuizAttempt;
import com.devlearn.mastery.StudyPlan;
import com.devlearn.quiz.QuizEvaluator;
import com.devlearn.service.ProgressService;
import com.devlearn.service.QuizService;
import com.devlearn.ui.components.CardPanel;
import com.devlearn.ui.learning.ReadingPage;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

public final class QuizzesPanel extends JPanel {
    private final QuizService service;
    private final Map<String, Quiz> reviews;
    private final ProgressService progress;
    private final Runnable changed;
    private int fontSize;
    private Runnable saveCurrent = () -> {};
    private boolean summary;
    private final Map<String, List<String>> responses = new HashMap<>();
    private Quiz quiz;
    private int index;
    private QuizEvaluator.Result result;
    private java.util.function.Predicate<String> unlocked = id -> true;
    private java.util.function.Predicate<String> foundationReady = id -> true;
    private java.util.function.Consumer<String> celebrate = message -> {};
    private java.util.function.Consumer<String> back;
    private String topicId;
    private Assessment assessment;
    private StudyPlan.Item study;
    private Runnable closeStudy;
    private java.util.function.Predicate<String> cleared = id -> false;
    private java.util.function.Function<String, String> foundationHelp = id -> "Complete the foundation checkpoints first.";
    private com.devlearn.model.AppSettings.Appearance appearance = com.devlearn.model.AppSettings.Appearance.defaults();

    void connect(java.util.function.Predicate<String> unlocked, java.util.function.Predicate<String> foundationReady,
                 java.util.function.Predicate<String> cleared,
                 java.util.function.Function<String, String> foundationHelp,
                 java.util.function.Consumer<String> celebrate,
                 java.util.function.Consumer<String> back) {
        this.unlocked = unlocked;
        this.foundationReady = foundationReady;
        this.cleared = cleared;
        this.foundationHelp = foundationHelp;
        this.celebrate = celebrate;
        this.back = back;
        refreshChoices();
    }

    void refreshChoices() {
        if (quiz == null) reset();
    }

    public QuizzesPanel(QuizService service, ProgressService progress, Runnable changed, int fontSize) {
        this(service, progress, changed, fontSize, Map.of());
    }

    public QuizzesPanel(QuizService service, ProgressService progress, Runnable changed, int fontSize,
                        Map<String, Quiz> reviews) {
        super(new BorderLayout(0, 12));
        this.reviews = reviews;
        setOpaque(false);
        this.service = service;
        this.progress = progress;
        this.changed = changed;
        this.fontSize = fontSize;
        reset();
    }

    String subject() { return quiz == null ? null : quiz.courseId(); }

    public void reset() {
        saveCurrent = () -> {};
        summary = false;
        quiz = null;
        assessment = null;
        result = null;
        responses.clear();
        JPanel choices = row(new GridLayout(0, 1, 0, 12));
        for (Quiz entry : service.quizzes()) {
            CardPanel card = card();
            card.add(heading(entry.title(), "title." + entry.courseId()), BorderLayout.WEST);
            boolean ready = foundationReady.test(entry.courseId());
            card.add(new JLabel(ready ? entry.questions().size() + " questions" : "Finish foundations first",
                    SwingConstants.CENTER));
            var start = button("start." + entry.courseId(), ready ? "Start quiz" : "Locked", () -> openQuiz(entry.courseId()));
            Availability.set(start, ready, foundationHelp.apply(entry.courseId()));
            start.getAccessibleContext().setAccessibleName(entry.title() + " foundation quiz");
            card.add(start, BorderLayout.EAST);
            choices.add(card);
        }
        if (!reviews.isEmpty()) {
            var selector = new JComboBox<String>();
            selector.setName("quiz.topics");
            selector.getAccessibleContext().setAccessibleName("Topic quizzes");
            var keys = reviews.keySet().stream().filter(unlocked).toList();
            keys.stream().map(reviews::get).forEach(q -> selector.addItem(q.courseId() + " · " + q.title()));
            var topic = card();
            topic.add(selector);
            topic.add(button("topic", "Start topic quiz", () -> openReview(keys.get(selector.getSelectedIndex()))),
                    BorderLayout.EAST);
            if (!keys.isEmpty()) choices.add(topic);
            else choices.add(new JLabel("Topic quizzes unlock after you mark a lesson complete and finish its exercises."));
        }
        var available = service.assessments().stream().filter(a -> a.required().stream().allMatch(cleared)).toList();
        if (!available.isEmpty()) {
            var picker = new JComboBox<>(available.toArray(Assessment[]::new));
            picker.setName("quiz.assessments");
            picker.getAccessibleContext().setAccessibleName("Completed material");
            var cumulative = card();
            cumulative.add(picker);
            cumulative.add(button("cumulative", "Start assessment", () -> {
                var selected = (Assessment) picker.getSelectedItem();
                openAssessment(selected);
            }), BorderLayout.EAST);
            choices.add(cumulative);
        }
        display(heading("Quizzes & assessments", "title"), choices, null, null);
    }

    void openAssessment(Assessment selected) {
        if (selected == null || !selected.required().stream().allMatch(cleared)) return;
        topicId = null;
        assessment = selected;
        start(selected.quiz());
    }

    /** Called only on a separate panel, so a graded quiz can stay open behind the dialog. */
    void openStudy(StudyPlan.Item item, Runnable close, com.devlearn.model.AppSettings.Appearance style) {
        study=item;
        closeStudy=close;
        appearance=style;
        start(item.practice(reviews.get(item.id())));
    }

    private JButton exitButton() {
        return study==null ? button("list","All quizzes",this::reset) : button("close","Close practice",closeStudy);
    }

    public void openQuiz(String courseId) {
        if (!foundationReady.test(courseId)) return;
        assessment = null;
        topicId = null;
        start(service.quiz(courseId));
    }

    public void openReview(String lessonId) {
        if (!unlocked.test(lessonId)) return;
        assessment = null;
        topicId = lessonId;
        start(reviews.get(lessonId));
    }

    private void start(Quiz selected) {
        quiz = selected;
        responses.clear();
        result = null;
        showQuestion(0);
    }

    private void showQuestion(int position) {
        summary = false;
        index = position;
        Question question = quiz.questions().get(index);
        int count = quiz.questions().size();
        boolean last = index == count - 1;
        boolean reviewing = result != null;
        JPanel header = row(new BorderLayout());
        header.add(heading(reviewing ? "Score: %d/%d  (%d%%)".formatted(result.correct(), count, result.percent())
                : quiz.title(), reviewing ? "score" : "title"));
        header.add(exitButton(), BorderLayout.EAST);

        CardPanel card = card();
        card.setLayout(new ReadingPage.Stack(12));
        String instruction = switch (question.type()) {
            case MULTIPLE_CHOICE -> "Choose one";
            case TRUE_FALSE -> "True or false";
            case MULTIPLE_SELECT -> "Select all that apply";
            case COMMAND -> "Match the example syntax";
            case FILL_IN_THE_BLANK -> question.id().startsWith("math-") ? "Number, fraction, decimal or percent"
                    : question.id().startsWith("english-alphabet-")
                    ? "Type a small letter · Case matters" : "Fill in the blank";
        };
        card.add(new JLabel((reviewing ? "Review " : "Question ") + (index + 1) + " of " + count
                + (reviewing ? "" : "   ·   " + instruction)));
        card.add(text("prompt", question.prompt(), true));
        if (study!=null && !reviewing && study.level()==StudyPlan.Level.GUIDED) {
            var help=new StringBuilder("Lesson tip: ").append(study.lesson().tip());
            for (var source : service.sources(question)) help.append("\n").append(source.excerpt());
            card.add(text("hint",help.toString(),false));
        }
        JPanel actions = row(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton previous = button("previous", "Previous");
        Availability.set(previous, index > 0, "This is the first question.");
        actions.add(previous);
        JButton next = button(last && !reviewing ? "submit" : "next",
                last && !reviewing ? "Submit" : "Next");
        JComponent focus;
        Runnable save;
        if (reviewing) {
            save = () -> {};
            card.add(review(result.reviews().get(index)));
            var sources = service.sources(question);
            if (back != null && !sources.isEmpty()) {
                actions.add(button("lesson", "Review lesson", () -> back.accept(sources.getFirst().lessonId())));
            }
            if (!last) actions.add(next);
            JButton retry = study==null ? button("retry", "Retry", () -> start(quiz))
                    : button("done","Finish review",closeStudy);
            actions.add(retry);
            focus = last ? retry : next;
        } else {
            JPanel answers = row(new GridLayout(0, 1, 0, 6));
            Supplier<List<String>> selected = editor(question, answers, next);
            card.add(answers);
            save = () -> responses.put(question.id(), selected.get());
            actions.add(next);
            focus = answers.getComponent(0) instanceof JPanel line
                    ? (JComponent) line.getComponent(0) : (JComponent) answers.getComponent(0);
            if (study!=null && study.level()==StudyPlan.Level.RECALL && !question.options().isEmpty()
                    && !responses.containsKey(question.id())) {
                var reveal=button("reveal","Recall first, then show choices");
                answers.setVisible(false);
                Availability.set(next,false,"Reveal the choices before continuing.");
                reveal.addActionListener(e -> {
                    answers.setVisible(true);
                    reveal.setVisible(false);
                    Availability.set(next,true,"");
                    answers.getComponent(0).requestFocusInWindow();
                    card.revalidate();
                    card.repaint();
                });
                card.add(reveal);
                focus=reveal;
            }
        }
        saveCurrent = save;
        previous.addActionListener(e -> {
            if (!SwingUtilities.isDescendingFrom(previous, this)) return;
            save.run();
            showQuestion(position - 1);
        });
        next.addActionListener(e -> {
            if (!SwingUtilities.isDescendingFrom(next, this)) return;
            save.run();
            int streak = 0;
            if (!reviewing) {
                var graded = service.evaluate(quiz, responses).reviews();
                for (int i = position; i >= 0 && graded.get(i).correct(); i--) streak++;
            }
            if (last) submit();
            else showQuestion(position + 1);
            if (streak > 0) celebrate.accept(streak == 1 ? "Correct! Well done." : "Correct! " + streak + " in a row");
        });
        display(header, card, actions, focus);
    }

    private Supplier<List<String>> editor(Question question, JPanel answers, JButton next) {
        var saved = responses.getOrDefault(question.id(), List.of());
        if (question.options().isEmpty()) {
            JTextField field = new JTextField(saved.isEmpty() ? "" : saved.getFirst(), 16);
            field.setName("quiz.answer");
            field.getAccessibleContext().setAccessibleName(question.prompt());
            field.setFont(new Font(Font.MONOSPACED, Font.PLAIN, fontSize));
            field.addActionListener(e -> next.doClick());
            answers.add(field);
            return () -> field.getText().isBlank() ? List.of() : List.of(field.getText().strip());
        }
        ButtonGroup group = new ButtonGroup();
        var buttons = new java.util.ArrayList<AbstractButton>();
        for (String option : question.options()) {
            AbstractButton choice;
            if (question.type() == QuestionType.MULTIPLE_SELECT) {
                choice = new JCheckBox(option);
            } else {
                choice = new JRadioButton(option);
                group.add(choice);
            }
            choice.setOpaque(false);
            choice.setActionCommand(option);
            if (option.length() > 48) {
                String escaped = option.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
                choice.setText("<html><div style='width: 360px'>" + escaped + "</div></html>");
                choice.getAccessibleContext().setAccessibleName(option);
            }
            choice.setName("quiz.option." + buttons.size());
            choice.setSelected(saved.contains(option));
            buttons.add(choice);
            if (question.id().equals(DecoderQuestion.ID)) {
                int units = DecoderQuestion.perThousand(buttons.size() - 1);
                var line = row(new BorderLayout(12, 0));
                var bar = new JProgressBar(0, 1000);
                bar.setValue(units);
                bar.setStringPainted(true);
                bar.setString(String.format(java.util.Locale.ROOT, "%.1f%%", units / 10.0));
                choice.getAccessibleContext().setAccessibleName(option + ", " + bar.getString());
                choice.setPreferredSize(new Dimension(fontSize * 6, choice.getPreferredSize().height));
                line.add(choice, BorderLayout.WEST);
                line.add(bar);
                answers.add(line);
            } else answers.add(choice);
        }
        return () -> buttons.stream().filter(AbstractButton::isSelected).map(AbstractButton::getActionCommand).toList();
    }

    private void submit() {
        if (result != null) return;
        result = service.evaluate(quiz, responses);
        String attemptId = study!=null ? "topic:"+study.id() : assessment != null ? assessment.id()
                : topicId == null ? quiz.courseId() : "topic:" + topicId;
        var missed=result.reviews().stream().filter(r -> !r.correct()).map(r -> r.question().id())
                .collect(java.util.stream.Collectors.toSet());
        var attempt=new QuizAttempt(UUID.randomUUID().toString(), attemptId, result.correct(),
                result.total(), System.currentTimeMillis(),missed);
        if (study==null) progress.record(attempt);
        else progress.recordStudyReview(attempt);
        changed.run();
        showResults();
    }

    public void updateAppearance(int size, com.devlearn.model.AppSettings.Appearance options) {
        appearance = options;
        fontSize = size;
        if (quiz == null) reset();
        else if (summary) showResults();
        else {
            saveCurrent.run();
            showQuestion(index);
        }
    }

    private void showResults() {
        summary = true;
        saveCurrent = () -> {};
        var header = row(new BorderLayout());
        header.add(heading(quiz.title() + " results", "title"));
        header.add(exitButton(), BorderLayout.EAST);
        var panel = card();
        panel.add(heading("Score: %d/%d  (%d%%)".formatted(result.correct(), result.total(),
                result.percent()), "score"), BorderLayout.NORTH);
        panel.add(new JLabel("%d correct    ·    %d incorrect    ·    %d total".formatted(
                result.correct(), result.total() - result.correct(), result.total())));
        String advice = result.percent() == 100 ? "All correct. Try a practice lab without hints."
                : "Review the explanations, then retry the questions you missed.";
        if (topicId != null) advice = result.percent() >= com.devlearn.mastery.Mastery.PASS
                ? "Topic quiz passed! Return to finish any remaining lesson tasks."
                : "This attempt is below 80%. Review your answers and retry. Your best score is kept.";
        if (assessment != null) advice = (result.percent() >= assessment.pass() ? "Passed" : "Review and retry")
                + " · Target: " + assessment.pass() + "%. This assessment is optional.";
        if (study!=null) advice = (result.percent()>=com.devlearn.mastery.Mastery.PASS
                ? "Study goal met. Your next review is in Study plan." : "Review the explanations. Missed questions come first next time.")
                +" Practice only · no quiz credit or XP.";
        panel.add(text("feedback", advice, false), BorderLayout.SOUTH);
        var actions = row(new FlowLayout(FlowLayout.RIGHT));
        if (topicId != null && back != null) actions.add(button("back", "Back to lesson", () -> back.accept(topicId)));
        var review = button("review", "Review answers", () -> showQuestion(0));
        actions.add(review);
        if (study==null) actions.add(button("retry", "Retry", () -> start(quiz)));
        display(header, panel, actions, review);
    }

    private JPanel review(QuizEvaluator.Review review) {
        JPanel details = row(new ReadingPage.Stack(10));
        String response = review.response().isEmpty() ? "Unanswered" : String.join(", ", review.response());
        details.add(text("response", (review.correct() ? "Correct" : "Incorrect") + "   ·   Your answer: "
                + response, false));
        String separator = review.question().options().isEmpty() ? " or " : ", ";
        details.add(text("key", "Correct answer: " + String.join(separator, review.question().answers()), true));
        var explanation = new StringBuilder(review.question().explanation());
        for (var source : service.sources(review.question())) {
            explanation.append("\n\n").append(source.title()).append(" · ").append(source.section())
                    .append("\n").append(source.excerpt());
        }
        details.add(text("explanation", explanation.toString(), false));
        return details;
    }

    private void display(JComponent header, JPanel content, JPanel actions, JComponent focus) {
        if (getRootPane() != null) getRootPane().repaint();
        removeAll();
        var canvas = new ReadingPage();
        if (quiz != null) {
            canvas.add(new CourseBanner(quiz.courseId(), service.quiz(quiz.courseId()).title(),
                    study!=null ? "Practice only · "+study.level() : assessment != null ? "Assessment" : topicId == null ? "Foundation quiz" : "Topic quiz", appearance));
        }
        canvas.add(header);
        canvas.add(content);
        if (actions != null) add(actions, BorderLayout.SOUTH);
        JScrollPane scroll = new JScrollPane(canvas);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(fontSize * 2);
        add(scroll);
        revalidate();
        repaint();
        if (focus != null) SwingUtilities.invokeLater(focus::requestFocusInWindow);
    }

    private JLabel heading(String title, String name) {
        JLabel label = new JLabel(title);
        label.setName("quiz." + name);
        label.setFont(label.getFont().deriveFont(Font.BOLD, fontSize + 4f));
        return label;
    }

    private JTextArea text(String name, String value, boolean bold) {
        JTextArea text = new JTextArea(value);
        text.setName("quiz." + name);
        text.setEditable(false);
        text.setFocusable(false);
        text.setOpaque(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(UIManager.getFont("Label.font").deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) fontSize));
        text.setForeground(UIManager.getColor("Label.foreground"));
        // Give wrapped text a width before BorderLayout asks for its initial height.
        text.setSize(Math.max(240, getWidth() - 64), Short.MAX_VALUE);
        return text;
    }

    private JButton button(String name, String title, Runnable action) {
        JButton button = button(name, title);
        button.addActionListener(e -> action.run());
        return button;
    }

    private JButton button(String name, String title) {
        JButton button = new JButton(title);
        button.setName("quiz." + name);
        return button;
    }

    private static CardPanel card() {
        CardPanel card = new CardPanel(new BorderLayout(12, 12));
        card.setBorder(new EmptyBorder(18, 20, 18, 20));
        return card;
    }

    private static JPanel row(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }
}
