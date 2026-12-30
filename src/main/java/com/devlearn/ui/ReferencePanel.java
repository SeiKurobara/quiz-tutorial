package com.devlearn.ui;

import com.devlearn.curriculum.Curriculum;
import com.devlearn.curriculum.Topic;
import com.devlearn.ui.components.CardPanel;
import com.devlearn.ui.learning.ReadingPage;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.Consumer;

/** Search the installed reference without making a network request. */
final class ReferencePanel extends JPanel {
    private final DefaultListModel<Topic> matches = new DefaultListModel<>();
    private final JList<Topic> results = new JList<>(matches);
    private final ReadingPage page = new ReadingPage();
    private final JScrollPane details = new JScrollPane(page);
    private final Consumer<String> openLesson;

    ReferencePanel(Curriculum curriculum, Consumer<String> openLesson) {
        super(new BorderLayout(12, 14));
        this.openLesson = openLesson;
        var search = new JTextField();
        search.setName("reference.search");
        search.getAccessibleContext().setAccessibleName("Search the command dictionary");
        search.putClientProperty("JTextField.placeholderText", "Filter by name, meaning or trivia");
        add(search, BorderLayout.NORTH);
        results.setName("reference.matches");
        results.getAccessibleContext().setAccessibleName("Matching topics");
        results.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        results.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                     boolean selected, boolean focus) {
                var label = (JLabel) super.getListCellRendererComponent(list, ((Topic) value).name(),
                        index, selected, focus);
                label.setBorder(BorderFactory.createEmptyBorder(7, 9, 7, 9));
                return label;
            }
        });
        var list = new JScrollPane(results);
        list.setPreferredSize(new Dimension(214, 0));
        add(list, BorderLayout.WEST);
        details.setBorder(BorderFactory.createEmptyBorder());
        add(details);
        results.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) showTopic(results.getSelectedValue());
        });
        var topics = curriculum.reference().values().stream()
                .sorted(Comparator.comparing(Topic::name, String.CASE_INSENSITIVE_ORDER)).toList();
        Runnable filter = () -> {
            var term = search.getText().strip().toLowerCase(Locale.ROOT);
            matches.clear();
            topics.stream().filter(t -> (t.name() + " " + t.meaning() + " " + t.story())
                    .toLowerCase(Locale.ROOT).contains(term))
                    .sorted(Comparator.comparing(t -> !t.name().equalsIgnoreCase(term)))
                    .forEach(matches::addElement);
            if (matches.isEmpty()) showTopic(null);
            else {
                results.setSelectedIndex(0);
                results.ensureIndexIsVisible(0);
            }
        };
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filter.run(); }
            public void removeUpdate(DocumentEvent e) { filter.run(); }
            public void changedUpdate(DocumentEvent e) { filter.run(); }
        });
        search.addActionListener(e -> results.requestFocusInWindow());
        filter.run();
    }

    private void showTopic(Topic topic) {
        page.removeAll();
        if (topic == null) page.add(new JLabel("No matching commands."));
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
