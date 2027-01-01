package com.devlearn.ui;

import com.devlearn.curriculum.EnglishResearch.Skill;
import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/** Optional practice for english-count. No microphone, grades or profile writes. */
final class EnglishAudioDialog extends JDialog {
    record NumberWord(int digit, String word, String cue) {
        String resource(int voice) {
            return "/audio/english/" + digit + (voice == 0 ? "_jackson" : "_nicolas") + "_0.wav";
        }
        boolean matches(String answer) {
            return word.equalsIgnoreCase(answer.strip()) || Integer.toString(digit).equals(answer.strip());
        }
        String order() {
            return Character.toUpperCase(word.charAt(0)) + word.substring(1)
                    + (digit == 1 ? " ticket" : " tickets") + ", please.";
        }
    }

    static final List<NumberWord> WORDS = List.of(
            new NumberWord(1, "one", "Round your lips for the opening w sound. Can you hear the n at the end?"),
            new NumberWord(2, "two", "Start with t and round your lips for the long oo sound. The w is silent."),
            new NumberWord(3, "three", "Rest your tongue tip lightly between your teeth. Let air out for th, then move into r."),
            new NumberWord(4, "four", "Touch your lower lip lightly with your top teeth. Let air pass for f, then open into the vowel."),
            new NumberWord(5, "five", "Start with quiet air for f. Finish with v: feel for a gentle buzz at your lower lip."));

    static final class Session {
        private final List<NumberWord> deck = new ArrayList<>(WORDS);
        private int position;
        private int voice;
        private Skill mode = Skill.Listening;
        private String answer = "";

        Session() { Collections.shuffle(deck); }
        NumberWord current() { return deck.get(position); }
        void next() {
            answer = "";
            if (++position == deck.size()) {
                position = 0;
                Collections.shuffle(deck);
            }
        }
    }

    @FunctionalInterface
    interface Player { void play(String resource) throws Exception; }

    static void playClip(String resource) throws Exception {
        var url = EnglishAudioDialog.class.getResource(resource);
        if (url == null) throw new java.io.FileNotFoundException(resource);
        try (var input = AudioSystem.getAudioInputStream(url); var clip = AudioSystem.getClip()) {
            var finished = new CountDownLatch(1);
            clip.addLineListener(event -> {
                if (event.getType() == LineEvent.Type.STOP) finished.countDown();
            });
            clip.open(input);
            if (Thread.currentThread().isInterrupted()) return;
            clip.start();
            if (!finished.await(4, TimeUnit.SECONDS)) throw new LineUnavailableException();
        }
    }

    private final Session session;
    private final Player player;
    private final JTextField input = new JTextField();
    private final JTextArea text = new JTextArea();
    private final JLabel status = new JLabel(" ");
    private final JButton play = button("play", "Play", this::play);
    private final JButton review = button("review", "Check", this::review);
    private SwingWorker<Void, Void> playback;

    EnglishAudioDialog(Window owner, Session session, int size, Player player) {
        super(owner, "English · Audio practice", ModalityType.APPLICATION_MODAL);
        this.session = session;
        this.player = player;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        Availability.install(getRootPane());
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        var modes = new JComboBox<>(new Skill[]{Skill.Listening, Skill.Speaking, Skill.Pronunciation});
        modes.setSelectedItem(session.mode);
        modes.setName("audio.mode");
        modes.getAccessibleContext().setAccessibleName("Practice skill");
        modes.addActionListener(e -> {
            session.mode = (Skill)modes.getSelectedItem();
            prompt();
        });
        var voices = new JComboBox<>(new String[]{"Voice 1 · Jackson", "Voice 2 · Nicolas"});
        voices.setSelectedIndex(session.voice);
        voices.setName("audio.voice");
        voices.getAccessibleContext().setAccessibleName("Speaker");
        voices.addActionListener(e -> {
            stop();
            session.voice = voices.getSelectedIndex();
        });
        var selectors = new JPanel(new GridLayout(1, 2, 6, 0));
        selectors.add(modes);
        selectors.add(voices);
        text.setName("audio.prompt");
        text.getAccessibleContext().setAccessibleName("Instructions and feedback");
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setMargin(new Insets(8, 8, 8, 8));
        input.setName("audio.answer");
        input.getAccessibleContext().setAccessibleName("Number heard, digit or word");
        input.setText(session.answer);
        input.addActionListener(e -> review());
        status.setName("audio.status");
        var actions = new JPanel(new GridLayout(3, 2, 6, 6));
        actions.add(play);
        actions.add(review);
        actions.add(button("transcript", "Transcript", () -> showText("Recording: " + transcript())));
        actions.add(button("next", "Next number", () -> {
            session.next();
            input.setText("");
            prompt();
        }));
        actions.add(button("credits", "Sources", () -> showText(
                "Free Spoken Digit Dataset v1.0.9 · Zohar Jackson and contributors. "
                + "Unmodified recordings 1–5, speakers jackson and nicolas, take 0.\n"
                + "https://github.com/Jakobovski/free-spoken-digit-dataset/tree/v1.0.9\n"
                + "CC BY-SA 4.0 · https://creativecommons.org/licenses/by-sa/4.0/\n\n"
                + "Multiple voices and feedback: Logan, Lively & Pisoni (1991), a study of English r/l perception. "
                + "https://doi.org/10.1121/1.1894649")));
        actions.add(button("close", "Close", this::dispose));
        var font = UIManager.getFont("Label.font").deriveFont((float)size);
        for (var control : actions.getComponents()) control.setFont(font);
        for (var control : new JComponent[]{modes, voices, input, text, status}) control.setFont(font);
        var footer = new JPanel(new BorderLayout(6, 6));
        footer.add(input, BorderLayout.NORTH);
        footer.add(status);
        footer.add(actions, BorderLayout.SOUTH);
        var main = new JPanel(new BorderLayout(8, 8));
        main.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        main.add(selectors, BorderLayout.NORTH);
        main.add(new JScrollPane(text));
        main.add(footer, BorderLayout.SOUTH);
        setContentPane(main);
        setSize(Math.min(760, owner.getWidth()-30), Math.min(600, owner.getHeight()-30));
        setLocationRelativeTo(owner);
        prompt();
    }

    private void prompt() {
        stop();
        input.setVisible(session.mode == Skill.Listening);
        review.setText(session.mode == Skill.Listening ? "Check" : "Self-check");
        showText("");
    }

    private String transcript() {
        var word = session.current();
        return word.digit() + " · " + word.word();
    }

    private void showText(String feedback) {
        var word = session.current();
        String task = switch (session.mode) {
            case Listening -> "Play the recording. Which number did you hear? Type a digit (1–5) or its word "
                    + "(one, two, three, four, five) and press Enter. Switch voices to hear the same number.";
            case Speaking -> "At the ticket desk, ask for " + word.digit() + (word.digit() == 1 ? " ticket." : " tickets.")
                    + " Play the number, then say the whole request aloud. Finish with “please”.";
            case Pronunciation -> transcript() + "\nPlay both voices in turn. Repeat the word slowly, then at normal speed.\n"
                    + word.cue();
            default -> throw new IllegalStateException();
        };
        text.setText(session.mode + " · " + (session.position + 1) + "/" + WORDS.size() + "\n\n" + task
                + (feedback.isEmpty() ? "" : "\n\n" + feedback)
                + "\n\nOffline practice only. No microphone, recording or grades. Transcript shows the answer.");
        text.setCaretPosition(0);
    }

    private void review() {
        var word = session.current();
        switch (session.mode) {
            case Listening -> {
                showText(input.getText().isBlank() ? "Enter a number or choose Transcript."
                        : word.matches(input.getText()) ? "Correct. " + transcript()
                        : "Try again. Replay with the other voice or choose Transcript.");
                input.selectAll();
                input.requestFocusInWindow();
            }
            case Speaking -> showText("Example: “" + word.order() + "” Did you say the quantity clearly? "
                    + "Use ticket for one and tickets for more than one. Try again without looking.");
            case Pronunciation -> showText("Replay and compare. Can you pick out the same beginning and ending "
                    + "in your own voice? Try once more, aiming for clarity rather than copying an accent.");
            default -> throw new IllegalStateException();
        }
    }

    private void play() {
        String resource = session.current().resource(session.voice);
        Availability.set(play, false, "Wait for the number to finish playing.");
        status.setText("Playing…");
        playback = new SwingWorker<>() {
            @Override protected Void doInBackground() throws Exception {
                player.play(resource);
                return null;
            }
            @Override protected void done() {
                if (playback != this) return;
                stop();
                try {
                    get();
                    status.setText("Ready to replay.");
                } catch (ExecutionException | InterruptedException ex) {
                    status.setText("Audio unavailable. Try Transcript.");
                }
            }
        };
        playback.execute();
    }

    private void stop() {
        var previous = playback;
        playback = null;
        if (previous != null && !previous.isDone()) previous.cancel(true);
        Availability.set(play, true, "");
        status.setText(" ");
    }

    @Override public void dispose() {
        stop();
        session.answer = input.getText();
        super.dispose();
    }

    private static JButton button(String id, String label, Runnable action) {
        var button = new JButton(label);
        button.setName("audio." + id);
        button.addActionListener(e -> action.run());
        return button;
    }
}
