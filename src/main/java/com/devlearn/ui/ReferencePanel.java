package com.devlearn.ui;

import com.devlearn.curriculum.Curriculum;
import com.devlearn.curriculum.Topic;
import com.devlearn.model.Course;
import com.devlearn.model.Lesson;
import com.devlearn.ui.components.CardPanel;
import com.devlearn.ui.learning.ReadingPage;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Search the installed reference without making a network request. */
final class ReferencePanel extends JPanel {
    private final DefaultListModel<Topic> matches = new DefaultListModel<>();
    private final JList<Topic> results = new JList<>(matches) {
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
    };
    private final ReadingPage page = new ReadingPage();
    private final JScrollPane details = new JScrollPane(page);
    private final Consumer<String> openLesson;
    private record Group(String title, List<Lesson> lessons) {
        @Override public String toString() { return title; }
    }
    private final JComboBox<String> courseFilter = new JComboBox<>();
    private final JComboBox<Group> moduleFilter = new JComboBox<>();
    private final JTextField search = new JTextField();
    private final Curriculum curriculum;

    ReferencePanel(Curriculum curriculum, Consumer<String> openLesson) {
        super(new BorderLayout(12, 14));
        this.openLesson = openLesson;
        this.curriculum = curriculum;
        courseFilter.setName("reference.course");
        courseFilter.getAccessibleContext().setAccessibleName("Subject");
        courseFilter.addItem("All subjects");
        curriculum.courses().forEach(course -> courseFilter.addItem(course.title()));
        moduleFilter.setName("reference.module");
        moduleFilter.getAccessibleContext().setAccessibleName("Topic group");
        var filters = new JPanel(new BorderLayout(10, 0));
        filters.add(courseFilter, BorderLayout.WEST);
        filters.add(moduleFilter);
        var topPanel = new JPanel(new BorderLayout(0, 8));
        topPanel.add(filters, BorderLayout.NORTH);
        search.setName("reference.search");
        search.getAccessibleContext().setAccessibleName("Search the topic dictionary");
        search.putClientProperty("JTextField.placeholderText", "Filter by name, meaning or trivia");
        topPanel.add(search);
        add(topPanel, BorderLayout.NORTH);

        results.setName("reference.matches");
        results.getAccessibleContext().setAccessibleName("Matching topics");
        results.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        results.setCellRenderer(new TopicCell());
        var list = new JScrollPane(results) {
            @Override public Dimension getPreferredSize() {
                return new Dimension(Math.clamp(ReferencePanel.this.getWidth() / 3, 190, 340), 0);
            }
        };
        list.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        var viewport = list.getViewport();
        viewport.addChangeListener(e -> {
            // Changing fixedCellWidth invalidates the list UI's cached variable row heights.
            var insets = results.getInsets();
            int width = viewport.getExtentSize().width - insets.left - insets.right;
            if (width > 0 && width != results.getFixedCellWidth()) results.setFixedCellWidth(width);
        });
        add(list, BorderLayout.WEST);
        details.setBorder(BorderFactory.createEmptyBorder());
        add(details);
        results.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) showTopic(results.getSelectedValue());
        });
        courseFilter.addActionListener(e -> updateModuleFilter());
        moduleFilter.addActionListener(e -> filter());
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filter(); }
            public void removeUpdate(DocumentEvent e) { filter(); }
            public void changedUpdate(DocumentEvent e) { filter(); }
        });
        search.addActionListener(e -> results.requestFocusInWindow());
        updateModuleFilter();
    }

    private void updateModuleFilter() {
        int index = courseFilter.getSelectedIndex();
        List<Course> courses = index == 0 ? curriculum.courses() : List.of(curriculum.courses().get(index - 1));
        var model = new DefaultComboBoxModel<Group>();
        model.addElement(new Group("All topics", courses.stream().flatMap(c -> c.lessons().stream()).toList()));
        for (var course : courses) {
            String prefix = index == 0 ? course.title() + " · " : "";
            for (var module : course.modules()) {
                model.addElement(new Group(prefix + module.title(), module.lessons()));
            }
        }
        moduleFilter.setModel(model);
        filter();
    }

    private void filter() {
        var group = (Group) moduleFilter.getSelectedItem();
        var term = search.getText().strip().toLowerCase(Locale.ROOT);
        matches.clear();
        matches.addAll(group.lessons().stream().map(l -> curriculum.reference().get(l.id()))
                .filter(java.util.Objects::nonNull)
                .filter(t -> (t.name() + " " + t.meaning() + " " + t.story()).toLowerCase(Locale.ROOT).contains(term))
                .sorted(Comparator.comparing((Topic t) -> !t.name().equalsIgnoreCase(term))
                        .thenComparing(Topic::name, String.CASE_INSENSITIVE_ORDER))
                .toList());
        if (matches.isEmpty()) showTopic(null);
        else {
            results.setSelectedIndex(0);
            results.ensureIndexIsVisible(0);
        }
    }

    private void showTopic(Topic topic) {
        page.removeAll();
        if (topic == null) page.add(new JLabel("No matching topics."));
        else {
            var card = new CardPanel(new ReadingPage.Stack(12));
            card.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
            card.add(text(topic.name(), true));
            card.add(text(topic.meaning(), false));
            card.add(text(topic.story(), false));
            JButton open = new JButton("Open lesson");
            open.setName("reference.open");
            open.addActionListener(e -> openLesson.accept(topic.id()));
            card.add(open);
            card.add(text("Source · " + topic.source(), false));
            page.add(card);
            for (var example : topic.examples()) {
                page.add(text(example.getFirst(), true));
                page.add(text(example.getLast(), false));
            }
        }
        details.getViewport().setViewPosition(new Point());
        page.revalidate();
        page.repaint();
    }

    private static final class TopicCell extends JTextArea implements ListCellRenderer<Topic> {
        private final javax.swing.border.Border padding = BorderFactory.createEmptyBorder(7, 9, 7, 9);

        TopicCell() {
            ((javax.swing.text.DefaultCaret) getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
            setEditable(false);
            setLineWrap(true);
            setWrapStyleWord(true);
            setOpaque(true);
        }

        @Override public Component getListCellRendererComponent(JList<? extends Topic> list, Topic topic,
                                                                 int index, boolean selected, boolean focus) {
            setFont(list.getFont());
            setForeground(selected ? list.getSelectionForeground() : list.getForeground());
            setBackground(selected ? list.getSelectionBackground() : list.getBackground());
            setBorder(focus ? BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(getForeground()),
                    BorderFactory.createEmptyBorder(6, 8, 6, 8)) : padding);
            setText(topic.name());
            getAccessibleContext().setAccessibleName(topic.name());
            int width = list.getFixedCellWidth();
            setSize(width > 0 ? width : 190, Short.MAX_VALUE);
            return this;
        }
    }

    private static JTextArea text(String value, boolean bold) {
        var area = new JTextArea();
        ((javax.swing.text.DefaultCaret) area.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        area.setText(value);
        area.setEditable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        if (bold) area.setFont(area.getFont().deriveFont(Font.BOLD));
        return area;
    }
}
