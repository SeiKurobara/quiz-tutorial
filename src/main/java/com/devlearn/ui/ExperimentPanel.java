package com.devlearn.ui;

import com.devlearn.visual.LocalExperiment;
import javax.swing.*;
import java.awt.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class ExperimentPanel extends JPanel {
    private final LocalExperiment client = new LocalExperiment();
    private final JComboBox<String> models = new JComboBox<>();
    private final JButton discover = new JButton("Find local models");
    private final JButton run = new JButton("Run locally");
    private final JTextArea output = new JTextArea();

    ExperimentPanel() {
        super(new BorderLayout(10, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        var top = new JPanel(new BorderLayout(8, 8));
        top.add(new JLabel("Optional · Ollama on 127.0.0.1:11434 · No quiz credit"), BorderLayout.NORTH);
        models.getAccessibleContext().setAccessibleName("Installed model");
        top.add(models);
        top.add(discover, BorderLayout.EAST);
        var prompt = new JTextField("Explain a token in one sentence.");
        prompt.getAccessibleContext().setAccessibleName("Prompt sent only when you choose Run locally");
        top.add(prompt, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        output.setEditable(false);
        output.setLineWrap(true);
        output.setWrapStyleWord(true);
        output.setText("Find models to contact your local Ollama service. Compare the same prompt across models. "
                + "The reply is generated text, not a verified lesson answer. Output is capped at 128 tokens.");
        add(new JScrollPane(output));
        add(run, BorderLayout.SOUTH);
        Availability.set(run, false, "Choose Find local models, then select an installed model.");
        discover.addActionListener(e -> {
            models.removeAllItems();
            submit(client::installed, names -> {
                names.forEach(models::addItem);
                output.setText(names.isEmpty() ? "No eligible installed models found." : "Choose a model and run your prompt.");
            });
        });
        run.addActionListener(e -> {
            String model = (String) models.getSelectedItem(), text = prompt.getText();
            if (text.isBlank() || text.length() > 1000) {
                output.setText("Enter a prompt of 1–1000 characters.");
                return;
            }
            submit(() -> client.run(model, text), result -> {
                output.setText(model + " · " + result);
                output.setCaretPosition(0);
            });
        });
    }

    private <T> void submit(Callable<T> task, Consumer<T> show) {
        for (var control : new JComponent[]{discover, models, run})
            Availability.set(control, false, "Wait for the current Ollama request to finish.");
        output.setText("Waiting for Ollama… You can continue using the offline decoder.");
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return task.call(); }
            @Override protected void done() {
                try {
                    show.accept(get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException ex) {
                    output.setText("Could not complete the local request. Check that Ollama is running and the model fits in memory.");
                } finally {
                    Availability.set(discover, true, "");
                    Availability.set(models, true, "");
                    Availability.set(run, models.getItemCount() > 0, "Choose Find local models, then select an installed model.");
                }
            }
        }.execute();
    }
}
