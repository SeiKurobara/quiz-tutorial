package com.devlearn.ui;

import com.devlearn.repository.local.ExperimentHistory;
import com.devlearn.visual.LocalExperiment;
import com.devlearn.visual.Retrieval;
import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** All model calls and profile access require an explicit action and run outside the EDT. */
final class ExperimentPanel extends JPanel {
    private final LocalExperiment client;
    private final ExperimentHistory history;
    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel status = new JLabel("Offline · Try Retrieval or find installed models.");
    private final JButton discover = button("discover", "Find local models"), run = button("run", "Run locally");
    private final JButton rank = button("rank", "Rank sources"), use = button("use", "Use in Compare");
    private final JButton save = button("save", "Save run"), load = button("load", "View saved"), clear = button("clear", "Clear history");
    private final JComboBox<String> first = picker("first"), second = picker("second"), embedding = picker("embedding");
    private final JSpinner temperature = new JSpinner(new SpinnerNumberModel(.7, 0., 2., .1));
    private final JSpinner topK = new JSpinner(new SpinnerNumberModel(40, 1, 100, 1));
    private final JSpinner topP = new JSpinner(new SpinnerNumberModel(.9, .01, 1., .01));
    private final JTextArea prompt = area("prompt", "Explain a token in one sentence.", true);
    private final JTextArea left = area("left", "Select a local model to generate up to 128 tokens.", false);
    private final JTextArea right = area("right", "Optional: select a second model for the same prompt and sampling settings. Runs are sequential.", false);
    private final JTextArea resources = area("resources", "Find local models to refresh system RAM, installed sizes and loaded model allocations.", false);
    private final JTextArea saved = area("history", "Save run stores the last comparison, including its prompt and responses, in plain text in your profile. Only the last 20 saves are kept.", false);
    private final JTextField query = new JTextField("How do I create a Git branch?");
    private final JTextArea passages = area("passages",
            "Use git switch -c topic to create a branch and switch to it.\nDocker images package files for containers.\ngit branch lists local branches.", true);
    private final JTextArea ranking = area("ranking", "Enter one passage per line. Rank by cosine similarity, then send the two best positive matches to Compare for generation.", false);
    private String grounded = "", snapshot = "";
    private boolean busy, generating;
    private volatile boolean closed;

    ExperimentPanel(LocalExperiment client, ExperimentHistory history) {
        super(new BorderLayout(8, 6));
        this.client = client;
        this.history = history;
        setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        setPreferredSize(new Dimension(756, 460));
        var header = new JPanel(new BorderLayout());
        header.add(new JLabel("Optional · 127.0.0.1:11434 · Ungraded output"));
        header.add(discover, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);
        tabs.setName("lab.tabs");
        tabs.addTab("Compare", compare());
        tabs.addTab("Retrieval", retrieval());
        tabs.addTab("Resources", new JScrollPane(resources));
        var archive = new JPanel(new BorderLayout(6, 6));
        archive.add(row(load, clear), BorderLayout.NORTH);
        archive.add(new JScrollPane(saved));
        tabs.addTab("History", archive);
        add(tabs);
        status.setName("lab.status");
        add(status, BorderLayout.SOUTH);
        second.addItem("No second model");
        embedding.addItem("Offline · word counts");
        discover.addActionListener(e -> submit(client::discover, inventory -> {
            first.removeAllItems();
            second.removeAllItems();
            second.addItem("No second model");
            inventory.generators().forEach(name -> { first.addItem(name); second.addItem(name); });
            while (embedding.getItemCount() > 1) embedding.removeItemAt(1);
            inventory.embeddings().forEach(embedding::addItem);
            show(resources, inventory.resources());
            message(inventory.generators().size() + " generators · " + inventory.embeddings().size() + " embedding candidates · See Resources.");
        }));
        save.setToolTipText("Save the last run, including prompt and output, as plain text in this profile.");
        save.addActionListener(e -> {
            String entry = snapshot;
            submit(() -> { history.save(entry); return history.load(); }, entries -> {
                snapshot = "";
                displayHistory(entries);
                message("Saved locally. Select History to review.");
            });
        });
        load.addActionListener(e -> submit(history::load, this::displayHistory));
        clear.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this, "Delete saved experiments and their backup?", "Clear history",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
                submit(() -> { history.clear(); return List.<String>of(); }, this::displayHistory);
        });
        controls();
    }

    private JPanel compare() {
        temperature.setToolTipText("Lower values favor the most likely tokens. Zero requests greedy decoding.");
        topK.setToolTipText("Keep at most this many likely tokens before sampling.");
        topP.setToolTipText("Keep a high-probability prefix covering this fraction of the probability mass.");
        var panel = new JPanel(new BorderLayout(6, 6));
        var top = new JPanel(new BorderLayout(4, 4));
        top.add(row(labeled("A", first), labeled("B", second)), BorderLayout.NORTH);
        prompt.setRows(2);
        top.add(new JScrollPane(prompt));
        top.add(row(labeled("Temperature", temperature), labeled("Top-k", topK), labeled("Top-p", topP)), BorderLayout.SOUTH);
        panel.add(top, BorderLayout.NORTH);
        panel.add(row(new JScrollPane(left), new JScrollPane(right)));
        panel.add(row(run, save), BorderLayout.SOUTH);
        run.addActionListener(e -> generate());
        return panel;
    }

    private void generate() {
        String a = (String) first.getSelectedItem(), b = second.getSelectedIndex() > 0 ? (String) second.getSelectedItem() : null;
        String text = prompt.getText().strip();
        if (text.isEmpty() || text.length() > 1000) { message("Enter a prompt of 1–1000 characters."); return; }
        try {
            for (var spinner : List.of(temperature, topK, topP)) spinner.commitEdit();
        } catch (java.text.ParseException invalid) { message("Check the sampling values."); return; }
        var options = new LocalExperiment.Sampling((Double) temperature.getValue(), (Integer) topK.getValue(), (Double) topP.getValue());
        show(left, a + " · Generating…");
        show(right, b == null ? "Single model run." : b + " · Waiting for A…");
        snapshot = "";
        generating = true;
        submit(() -> {
            String one = a + "\n" + client.run(a, text, options);
            String two = "";
            if (b != null && !closed) {
                try { two = b + "\n" + client.run(b, text, options); }
                catch (IOException failure) { two = b + " · Generation failed. Check local model availability."; }
            }
            return List.of(one, two);
        }, pair -> {
            show(left, pair.getFirst());
            show(right, b == null ? "Single model run." : pair.getLast());
            snapshot = LocalDateTime.now().withNano(0) + " · Temperature " + options.temperature()
                    + " · Top-k " + options.topK() + " · Top-p " + options.topP()
                    + "\n" + text + "\n\n" + String.join("\n\n", pair);
            message("Generated text may be incorrect. Save run stores prompt and replies locally.");
        });
    }

    private JPanel retrieval() {
        var panel = new JPanel(new BorderLayout(6, 6));
        var top = new JPanel(new BorderLayout(4, 4));
        query.setName("lab.query");
        top.add(labeled("Question", query), BorderLayout.NORTH);
        passages.setRows(3);
        top.add(new JScrollPane(passages));
        top.add(row(embedding, rank, use), BorderLayout.SOUTH);
        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(ranking));
        rank.addActionListener(e -> {
            String model = embedding.getSelectedIndex() > 0 ? (String) embedding.getSelectedItem() : null;
            String question = query.getText(), sources = passages.getText();
            grounded = "";
            submit(() -> Retrieval.rank(client, model, question, sources), result -> {
                grounded = result.prompt();
                show(ranking, result.ranking() + (grounded.isEmpty() ? "\nNo positive matches. Try different terms." : "\nPrompt preview\n" + grounded));
            });
        });
        use.addActionListener(e -> {
            show(prompt, grounded);
            tabs.setSelectedIndex(0);
            message("Review the retrieved prompt, then choose Run locally.");
        });
        var edits = new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { invalidatePrompt(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { invalidatePrompt(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { invalidatePrompt(); }
        };
        query.getDocument().addDocumentListener(edits);
        passages.getDocument().addDocumentListener(edits);
        embedding.addActionListener(e -> invalidatePrompt());
        return panel;
    }

    private void invalidatePrompt() {
        grounded = "";
        show(ranking, "Rank again to refresh the prompt. One passage per line, up to eight.");
        controls();
    }

    private void controls() {
        String wait = "Wait for the current operation.";
        for (JComponent c : List.of(first, second, discover, prompt, temperature, topK, topP, query, passages, embedding, rank, load, clear))
            Availability.set(c, !busy, wait);
        Availability.set(run, !busy && first.getSelectedIndex() >= 0, busy ? wait : "Find a local generation model first.");
        Availability.set(use, !busy && !grounded.isEmpty(), busy ? wait : "Rank sources with a positive match first.");
        Availability.set(save, !busy && !snapshot.isEmpty(), busy ? wait : "Run a new comparison first.");
    }

    private void displayHistory(List<String> entries) {
        show(saved, entries.isEmpty() ? "No saved experiments." : String.join("\n\n────────────\n\n", entries));
    }

    private void message(String text) { status.setText(text); status.setToolTipText(text); }

    private <T> void submit(Callable<T> task, Consumer<T> doneAction) {
        busy = true;
        controls();
        message("Working… You can still use the offline decoder.");
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return task.call(); }
            @Override protected void done() {
                try {
                    message("Ready.");
                    doneAction.accept(get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    String error = ex.getCause() instanceof java.net.SocketException ? "Check that Ollama is running." : ex.getCause().getMessage();
                    message("Could not finish: " + error);
                    if (generating) { show(left, status.getText()); show(right, ""); }
                } finally {
                    generating = false;
                    busy = false;
                    controls();
                }
            }
        }.execute();
    }

    @Override public void removeNotify() { closed = true; super.removeNotify(); }
    @Override public void addNotify() { super.addNotify(); closed = false; }

    private static JPanel row(JComponent... children) {
        var panel = new JPanel(new GridLayout(1, children.length, 8, 0));
        for (var c : children) panel.add(c);
        return panel;
    }

    private static JPanel labeled(String text, JComponent component) {
        var panel = new JPanel(new BorderLayout(6, 0));
        var label = new JLabel(text);
        label.setLabelFor(component);
        panel.add(label, BorderLayout.WEST);
        panel.add(component);
        return panel;
    }

    private static JComboBox<String> picker(String name) {
        var box = new JComboBox<String>();
        box.setName("lab." + name);
        box.getAccessibleContext().setAccessibleName(name + " model");
        return box;
    }

    private static JButton button(String id, String text) {
        var button = new JButton(text);
        button.setName("lab." + id);
        return button;
    }

    private static JTextArea area(String name, String text, boolean editable) {
        var area = new JTextArea(text);
        area.setName("lab." + name);
        area.getAccessibleContext().setAccessibleName(name);
        area.setEditable(editable);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(BorderFactory.createEmptyBorder(5, 7, 5, 7));
        return area;
    }

    private static void show(JTextArea area, String text) { area.setText(text); area.setCaretPosition(0); }
}
