package com.devlearn.ui;

import com.devlearn.config.ThemeConfig;
import com.devlearn.app.ApplicationContext;
import com.devlearn.service.LearningSummary;
import com.devlearn.controller.NavigationController;
import com.devlearn.controller.Page;
import com.devlearn.model.AppSettings;
import com.devlearn.mastery.LearningPath;
import com.devlearn.mastery.Mastery;
import com.devlearn.mastery.StudyPlan;
import com.devlearn.service.SettingsService;
import com.devlearn.ui.components.CardPanel;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.InputEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.EnumMap;
import java.util.Locale;

import static com.devlearn.controller.Page.*;

public final class MainFrame extends JFrame {
    private final NavigationController controller;
    private final SettingsService settings;
    private final ApplicationContext context;
    private final CoursesPanel courses;
    private final RoadmapPanel roadmap;
    private final PracticePanel practice;
    private final QuizzesPanel quizzes;
    private final JPanel progressView = panel(new BorderLayout());
    private final JPanel mastery = panel(new BorderLayout());
    private LearningPath path;
    private Mastery achievements;
    private StudyPlan studyPlan;
    private final GitLab gitLab;
    private final LinuxLab linuxLab;
    private final DockerLab dockerLab;
    private final JLabel levelLabel = new JLabel("", SwingConstants.CENTER);
    private final JProgressBar levelProgress = new JProgressBar(0, Mastery.LEVEL_XP);
    private final Celebration celebration = new Celebration();
    private final JCheckBox animate = new JCheckBox("Reward animations");
    private final JCheckBox sound = new JCheckBox("Reward sound");
    private final JCheckBox themes = new JCheckBox("Course themes");
    private final JCheckBox backgrounds = new JCheckBox("Background designs");
    private final JCheckBox motion = new JCheckBox("Animated backgrounds");
    private final JCheckBox reduce = new JCheckBox("Reduce motion");
    private final JCheckBox contrast = new JCheckBox("High contrast");
    private final JSlider intensity = new JSlider(0, 100);
    private final JLabel strength = new JLabel();
    private String reward;
    private final java.util.Map<String, java.util.List<String>> labIds;
    private final JLabel warning = new JLabel();
    private final JPanel dashboard = panel(new BorderLayout());
    private final JPanel rail = new JPanel(new BorderLayout(0, 38));
    private final JLabel saveStatus = new JLabel();
    private int fontSize;
    private long revision;
    private final EnumMap<Page, JButton> navigation = new EnumMap<>(Page.class);
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards) {
        @Override protected void paintChildren(Graphics graphics) {
            super.paintChildren(graphics);
            if (fade > 0) {
                var g = (Graphics2D) graphics.create();
                g.setComposite(AlphaComposite.SrcOver.derive(fade));
                g.setColor(UIManager.getColor("Panel.background"));
                g.fillRect(0, 0, getWidth(), getHeight());
                g.dispose();
            }
        }
    };
    private float fade;
    private final Timer transition = new Timer(16, e -> {
        fade = Math.max(0f, fade - .06f);
        if (fade == 0) ((Timer) e.getSource()).stop();
        pages.repaint();
    });
    private final JLabel title = label("", 23, true);
    private final JTextField search = new JTextField(13);
    private final JButton theme = new JButton();
    private final JButton preference = new JButton();
    private final JLabel mode = label("", 15, false);

    public MainFrame(NavigationController controller, ApplicationContext context) {
        super("DevLearn");
        this.controller = controller;
        this.context = context;
        this.settings = context.settings();
        fontSize = settings.initial().fontSize();
        setGlassPane(celebration);
        animate.setSelected(settings.initial().animate());
        sound.setSelected(settings.initial().sound());
        var style = settings.initial().appearance();
        themes.setSelected(style.themes());
        backgrounds.setSelected(style.backgrounds());
        motion.setSelected(style.motion());
        reduce.setSelected(style.reducedMotion());
        contrast.setSelected(style.contrast());
        intensity.setValue(style.intensity());
        Availability.install(getRootPane());
        pages.setOpaque(false);
        labIds = new java.util.LinkedHashMap<>();
        if (context.practice() != null) {
            for (var lab : context.practice().exercises()) {
                labIds.computeIfAbsent(lab.lessonId(), key -> new java.util.ArrayList<>()).add(lab.id());
            }
        }
        path = learningPath();
        roadmap = context.roadmap() == null || context.courses().isEmpty() ? null :
                new RoadmapPanel(context.courses(), context.quizzes() == null ? java.util.List.of() :
                        context.quizzes().assessments(), this::openLesson, this::openAssessment);
        quizzes = context.quizzes() == null ? null :
                new QuizzesPanel(context.quizzes(), context.progress(), this::refreshSummary, fontSize,
                        context.curriculum().reviews());
        practice = context.practice() == null ? null :
                new PracticePanel(context.practice(), context.progress(), this::refreshSummary, fontSize, context.history());
        courses = context.courses().isEmpty() ? null :
                new CoursesPanel(context.courses(), context.progress(), this::startExercise,
                        this::startQuiz, this::refreshSummary, fontSize, context.curriculum().reference(), labIds,
                         this::reviewTopic, path);
        if (courses != null && roadmap != null) courses.connectRoadmap(this::openRoadmap);
        if (courses != null) context.curriculum().english().ifPresent(courses::connectEnglish);
        gitLab = new GitLab(context.progress(),this::refreshGitSkills);
        linuxLab = new LinuxLab(context.progress(),this::refreshLinuxSkills);
        dockerLab = new DockerLab(context.progress(),this::refreshDockerSkills);
        if (courses != null) courses.connectDocker(dockerLab);
        if (courses != null) courses.connectLinux(linuxLab);
        if (courses != null) courses.connectGit(gitLab);
        if (practice != null) {
            practice.setCourses(context.courses());
            practice.connect(this::returnToLesson, this::celebrate, gitLab, linuxLab, dockerLab);
        }
        if (quizzes != null) quizzes.connect(id -> path.topicReady(id), id -> path.foundationReady(id),
                id -> path.unlocked(id) && path.cleared(id), id -> path.foundationHelp(id), this::celebrate, this::returnToLesson);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) {
                transition.stop();
                settings.close();
                context.progress().close();
            }
        });
        setMinimumSize(new Dimension(960, 640));
        setSize(1280, 800);
        setLocationRelativeTo(null);

        JPanel workspace = new JPanel(new BorderLayout(0, 22)) {
            private final EmptyBorder regular = new EmptyBorder(28, 32, 32, 32);
            private final EmptyBorder compact = new EmptyBorder(10, 16, 10, 16);

            @Override public void doLayout() {
                boolean shortWindow = com.devlearn.ui.learning.LearningLayout.shortWindow(this);
                var padding = shortWindow ? compact : regular;
                if (getBorder() != padding) setBorder(padding);
                ((BorderLayout) getLayout()).setVgap(shortWindow ? 8 : 22);
                super.doLayout();
            }

            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                String subject = switch (controller.current()) {
                    case COURSES -> courses == null ? null : courses.subject();
                    case PRACTICE -> practice == null ? null : practice.subject();
                    case QUIZZES -> quizzes == null ? null : quizzes.subject();
                    default -> null;
                };
                CourseBanner.backdrop(g, getWidth(), getHeight(), subject, appearance());
            }
        };
        workspace.add(header(), BorderLayout.NORTH);
        workspace.add(pages);
        workspace.add(warning, BorderLayout.SOUTH);
        showWarning(context.progress().warning());
        context.progress().setWarningListener(text -> SwingUtilities.invokeLater(() -> showWarning(text)));
        add(sidebar(), BorderLayout.WEST);
        add(workspace);

        for (Page page : Page.values()) {
            JPanel view = switch (page) {
                case DASHBOARD -> dashboard;
                case COURSES -> courses == null ? unavailable(page) : courses;
                case PRACTICE -> practice == null ? unavailable(page) : practice;
                case QUIZZES -> quizzes == null ? unavailable(page) : quizzes;
                case PROGRESS -> progressView;
                case SETTINGS -> settings();
                case REFERENCE -> new ReferencePanel(context.curriculum(), this::openLesson);
                case MASTERY -> mastery;
                case ROADMAP -> roadmap == null ? unavailable(page) : roadmap;
            };
            view.setName("page." + page.name());
            pages.add(view, page.name());
        }
        controller.setOnChange(page -> {
            if (SwingUtilities.isEventDispatchThread()) showPage(page);
            else SwingUtilities.invokeLater(() -> showPage(page));
        });
        stylePages();
        updateTheme();
        showPage(controller.current());
        if (!context.courses().isEmpty() && context.curriculum().reference().isEmpty()) {
            showWarning("Topic packs unavailable. Only the original lessons are installed.");
        }
    }

    private void reviewTopic(String lessonId) {
        if (quizzes != null) quizzes.openReview(lessonId);
        controller.navigate(QUIZZES);
    }

    private void openRoadmap(String id) {
        if (roadmap != null) roadmap.showSubject(id);
        controller.navigate(ROADMAP);
    }

    private void openAssessment(com.devlearn.curriculum.Assessment assessment) {
        if (quizzes != null && assessment.required().stream().allMatch(id -> path.unlocked(id) && path.cleared(id))) {
            quizzes.openAssessment(assessment);
            controller.navigate(QUIZZES);
        }
    }

    private LearningPath learningPath() {
        var graph = context.roadmap() != null ? context.roadmap()
                : new com.devlearn.service.roadmap.Roadmap(context.courses(), java.util.List.of());
        return new LearningPath(context.courses(), context.progress().current(), labIds,
                context.curriculum().reviews().keySet(), context.curriculum().foundations(), graph);
    }

    private void returnToLesson(String id) {
        if (courses != null) courses.backTo(id);
        controller.navigate(COURSES);
    }

    private void celebrate(String message) {
        if (reward == null) celebration.showReward(message, animate.isSelected() && !reduce.isSelected(), sound.isSelected());
    }

    private void showWarning(String message) {
        warning.setText(message);
        warning.setVisible(message != null && !message.isBlank());
    }

    private void startExercise(String lessonId) {
        if (practice != null && context.practice().exercises().stream().noneMatch(e -> e.id().equals(lessonId))) {
            JOptionPane.showMessageDialog(this, "No exercise is installed for this lesson.");
            return;
        }
        if (practice != null) practice.openExercise(lessonId);
        controller.navigate(PRACTICE);
    }

    private void startQuiz(String courseId) {
        if (quizzes != null && context.quizzes().quizzes().stream().noneMatch(q -> q.courseId().equals(courseId))) {
            JOptionPane.showMessageDialog(this, "No quiz is installed for this course.");
            return;
        }
        if (quizzes != null) quizzes.openQuiz(courseId);
        controller.navigate(QUIZZES);
    }

    private void openLesson(String lessonId) {
        if (courses == null) return;
        if (lessonId.isEmpty()) courses.library();
        else courses.openLesson(lessonId);
        controller.navigate(COURSES);
    }

    private void openCourse(String courseId) {
        if (courses != null) courses.openCourse(courseId);
        controller.navigate(COURSES);
    }

    private void refreshSummary() {
        path = learningPath();
        if (roadmap != null) roadmap.refresh(path, context.progress().current(), fontSize, appearance());
        if (courses != null) courses.updatePath(path);
        if (practice != null) practice.updatePath(path);
        if (quizzes != null) quizzes.refreshChoices();
        var summary = new LearningSummary(context.courses(), context.progress().current(),
                labIds.values().stream().flatMap(java.util.List::stream).collect(java.util.stream.Collectors.toSet()), path);
        var before = achievements;
        achievements = Mastery.from(context.courses(), summary.progress(), labIds, context.curriculum().reviews().keySet(), path);
        levelLabel.setText("Level " + achievements.level() + "   ·   " + achievements.xp() + " XP");
        levelProgress.setValue(achievements.xp() % Mastery.LEVEL_XP);
        levelProgress.setToolTipText((Mastery.LEVEL_XP - levelProgress.getValue()) + " XP to the next level");
        if (before != null) {
            var badge = achievements.badges().stream().filter(Mastery.Badge::earned)
                    .filter(b -> !before.badges().contains(b)).findFirst();
            int gain = achievements.xp() - before.xp();
            if (gain > 0 || badge.isPresent()) {
                reward = "Well done!" + (gain > 0 ? "  +" + gain + " XP" : "")
                        + (achievements.level() > before.level() ? "  ·  Level " + achievements.level() : "")
                        + badge.map(b -> "  ·  " + b.title()).orElse("");
                celebration.showReward(reward, animate.isSelected() && !reduce.isSelected(), sound.isSelected());
                SwingUtilities.invokeLater(() -> reward = null);
            }
        }
        mastery.removeAll();
        var masteryPanel = new MasteryPanel(achievements, this::openLesson, fontSize);
        mastery.add(masteryPanel);
        if (context.courses().stream().anyMatch(c -> c.id().equals("git"))) refreshGitSkills();
        if (context.courses().stream().anyMatch(c -> c.id().equals("linux"))) refreshLinuxSkills();
        if (context.courses().stream().anyMatch(c -> c.id().equals("docker"))) refreshDockerSkills();
        dashboard.removeAll();
        dashboard.add(new DashboardPanel(controller, fontSize, summary, this::openLesson, this::openCourse, appearance(), this::openRoadmap));
        refreshStudyPlan();
        context.curriculum().english().ifPresent(registry ->
                masteryPanel.englishSkills(registry, context.progress().current()));
        progressView.removeAll();
        progressView.add(new ProgressPanel(summary, fontSize));
        pages.revalidate();
        pages.repaint();
    }

    private void refreshStudyPlan() {
        var progress=context.progress().current();
        studyPlan=StudyPlan.build(achievements,progress,path,java.time.Clock.systemDefaultZone());
        var panel=(MasteryPanel)mastery.getComponent(0);
        panel.studyPlan(new StudyPanel(studyPlan,progress.studyReviews(),fontSize,this::openLesson,
                this::startExercise,this::reviewTopic,this::adaptivePractice));
        ((DashboardPanel)dashboard.getComponent(0)).studyPlan(studyPlan.summary(),() -> {
            controller.navigate(MASTERY);
            panel.showStudyPlan();
        });
    }

    private void adaptivePractice(StudyPlan.Item item) {
        if (quizzes==null || !path.topicReady(item.id()) || !path.unlocked(item.id())) return;
        var dialog=new JDialog(this,"Adaptive practice · No checkpoint credit",Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        var session=new QuizzesPanel(context.quizzes(),context.progress(),this::refreshStudyPlan,fontSize,
                context.curriculum().reviews());
        dialog.setContentPane(session);
        var root=dialog.getRootPane();
        Availability.install(root);
        root.registerKeyboardAction(e -> dialog.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setSize(Math.min(getWidth()-32,980),Math.min(getHeight()-32,750));
        dialog.setLocationRelativeTo(this);
        session.openStudy(item,dialog::dispose,appearance());
        dialog.setVisible(true);
    }

    private void refreshDockerSkills() {
        var panel = (MasteryPanel)mastery.getComponent(0);
        panel.dockerSkills(context.progress().current().dockerSkills(),mode -> dockerLab.openSkill(panel,mode));
    }

    private void refreshLinuxSkills() {
        var panel = (MasteryPanel)mastery.getComponent(0);
        panel.linuxSkills(context.progress().current().linuxSkills(),mode -> linuxLab.openSkill(panel,mode));
    }

    private void refreshGitSkills() {
        var panel = (MasteryPanel)mastery.getComponent(0);
        panel.gitSkills(context.progress().current().gitSkills(),mode -> gitLab.openSkill(panel,mode));
    }

    private void showPage(Page page) {
        if ((page==DASHBOARD || page==MASTERY) && studyPlan!=null && !studyPlan.today().equals(java.time.LocalDate.now()))
            refreshStudyPlan();
        if (page == COURSES && courses != null) courses.refresh();
        title.setText(page.title());
        setTitle(page.title() + " · DevLearn");
        navigation.forEach((key, button) -> {
            boolean active = key == page;
            button.putClientProperty("JButton.buttonType", active ? null : "borderless");
            button.putClientProperty("FlatLaf.style", "arc: 16; margin: 6,12,6,12"
                    + (active ? "; background: #2563EB; foreground: #FFFFFF; focusedBackground: #1D4ED8; hoverBackground: #1D4ED8; pressedBackground: #1E40AF" : ""));
            button.setFont(button.getFont().deriveFont(active ? Font.BOLD : Font.PLAIN, fontSize + 1f));
        });
        cards.show(pages, page.name());
        transition.stop();
        fade = 0;
        if (isShowing() && motion.isEnabled() && motion.isSelected() && !reduce.isSelected()) {
            fade = .48f;
            transition.start();
        }
        repaint();
    }

    private JPanel sidebar() {
        rail.setPreferredSize(new Dimension(210, 0));
        rail.setBorder(new EmptyBorder(30, 16, 24, 16));
        JLabel brand = label("DevLearn", 22, true);
        brand.setIcon(new Glyph("code", 30));
        brand.setIconTextGap(10);
        brand.setBorder(new EmptyBorder(0, 12, 0, 0));
        rail.add(brand, BorderLayout.NORTH);

        JPanel links = panel(new GridLayout(0, 1, 0, 4));
        for (Page page : new Page[]{DASHBOARD, COURSES, ROADMAP, PRACTICE, QUIZZES, PROGRESS, REFERENCE, MASTERY, SETTINGS}) {
            JButton button = action(page.title(), page);
            button.setName("nav." + page.name());
            int number = page.ordinal() + 1;
            button.setToolTipText(page.title() + "  (Alt+" + number + ")");
            getRootPane().registerKeyboardAction(e -> controller.navigate(page),
                    KeyStroke.getKeyStroke(KeyEvent.VK_0 + number, InputEvent.ALT_DOWN_MASK),
                    JComponent.WHEN_IN_FOCUSED_WINDOW);
            button.setIcon(new Glyph(page.name(), 20));
            button.setIconTextGap(13);
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setPreferredSize(new Dimension(176, 40));
            navigation.put(page, button);
            if (page == SETTINGS) rail.add(button, BorderLayout.SOUTH);
            else links.add(button);
        }
        JPanel stack = panel(new BorderLayout());
        stack.add(links, BorderLayout.NORTH);
        JPanel level = panel(new BorderLayout(0, 5));
        levelLabel.setName("sidebar.level");
        levelLabel.setFont(levelLabel.getFont().deriveFont(Font.BOLD, 14f));
        levelProgress.getAccessibleContext().setAccessibleName("Progress to next level");
        levelProgress.setPreferredSize(new Dimension(144, 7));
        levelProgress.setForeground(new Color(0x3B82F6));
        level.add(levelLabel);
        level.add(levelProgress, BorderLayout.SOUTH);
        stack.add(level, BorderLayout.SOUTH);
        rail.add(stack);
        return rail;
    }

    private JPanel header() {
        JPanel bar = panel(new BorderLayout(12, 0));
        bar.add(title);
        JPanel tools = panel(new BorderLayout(12, 0));
        search.setName("searchField");
        search.putClientProperty("JTextField.placeholderText", "Search DevLearn");
        search.putClientProperty("JTextField.leadingIcon", new Glyph("search", 17));
        search.putClientProperty("JComponent.roundRect", true);
        search.setMargin(new Insets(9, 10, 9, 10));
        search.getAccessibleContext().setAccessibleName("Search pages, courses and lessons");
        search.setToolTipText("Search pages, courses and lessons (Ctrl+K or Cmd+K)");
        installSearch();
        tools.add(search);
        theme.setName("themeToggle");
        theme.setPreferredSize(new Dimension(42, 40));
        theme.putClientProperty("JComponent.roundRect", true);
        theme.addActionListener(e -> toggleTheme());
        JButton preferences = action("", SETTINGS);
        preferences.setName("openSettings");
        preferences.setToolTipText("Open settings");
        preferences.getAccessibleContext().setAccessibleName("Open settings");
        preferences.setIcon(new Glyph("SETTINGS", 20));
        preferences.putClientProperty("FlatLaf.style", "arc: 12; margin: 4,4,4,4");
        JPanel actions = panel(new GridLayout(1, 3, 8, 0));
        var why = new JButton("?");
        why.setName("availability.help");
        why.setToolTipText("Why is a button disabled? (F1)");
        why.getAccessibleContext().setAccessibleName(why.getToolTipText());
        why.addActionListener(e -> Availability.explain(getRootPane()));
        actions.add(why);
        actions.add(theme);
        actions.add(preferences);
        tools.add(actions, BorderLayout.EAST);
        bar.add(tools, BorderLayout.EAST);
        return bar;
    }

    private void installSearch() {
        JPopupMenu results = new JPopupMenu();
        results.setFocusable(false);
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refresh(); }
            public void removeUpdate(DocumentEvent e) { refresh(); }
            public void changedUpdate(DocumentEvent e) { refresh(); }

            private void refresh() {
                results.setVisible(false);
                results.removeAll();
                String query = search.getText().strip().toLowerCase(Locale.ROOT);
                if (query.isEmpty()) return;
                for (Page page : Page.values()) {
                    if (!page.title().toLowerCase(Locale.ROOT).contains(query)) continue;
                    JMenuItem item = new JMenuItem(page.title(), new Glyph(page.name(), 17));
                    item.addActionListener(e -> {
                        search.setText("");
                        controller.navigate(page);
                    });
                    results.add(item);
                }
                context.curriculum().reference().values().stream()
                        .filter(t -> t.name().equalsIgnoreCase(query))
                        .forEach(t -> addResult(t.title(), () -> openLesson(t.id())));
                for (var course : context.courses()) {
                    if (course.title().toLowerCase(Locale.ROOT).contains(query)) {
                        addResult(course.title(), () -> openCourse(course.id()));
                    }
                    for (var lesson : course.lessons()) {
                        var topic = context.curriculum().reference().get(lesson.id());
                        if (topic != null && topic.name().equalsIgnoreCase(query)) continue;
                        if (lesson.title().toLowerCase(Locale.ROOT).contains(query)
                                || (topic != null && topic.name().toLowerCase(Locale.ROOT).contains(query))
                                || lesson.examples().stream().anyMatch(example ->
                                example.command().toLowerCase(Locale.ROOT).contains(query))) {
                            addResult(lesson.title(), () -> openLesson(lesson.id()));
                        }
                    }
                }
                if (results.getComponentCount() == 0) {
                    Availability.set(results.add("No matching pages"), false, "Try a course name or a shorter search.");
                }
                results.setPreferredSize(null);
                results.setPopupSize(Math.max(search.getWidth(), results.getPreferredSize().width), results.getPreferredSize().height);
                if (search.isShowing() && search.hasFocus()) results.show(search, 0, search.getHeight());
            }

            private void addResult(String label, Runnable select) {
                if (results.getComponentCount() >= 10) return;
                var item = new JMenuItem(label, new Glyph("COURSES", 17));
                item.addActionListener(e -> {
                    search.setText("");
                    select.run();
                });
                results.add(item);
            }
        });
        search.addActionListener(e -> {
            if (results.getComponentCount() > 0) ((JMenuItem) results.getComponent(0)).doClick(0);
        });
        search.registerKeyboardAction(e -> search.setText(""), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_FOCUSED);
        getRootPane().registerKeyboardAction(e -> {
            search.requestFocusInWindow();
            search.selectAll();
        }, KeyStroke.getKeyStroke(KeyEvent.VK_K, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private JPanel unavailable(Page page) {
        JPanel message = panel(new GridLayout(0, 1, 0, 10));
        message.add(new JLabel(new Glyph(page.name(), 36)));
        message.add(center(label(page.title() + " unavailable", 22, true)));
        message.add(center(label("Content is missing or invalid. Restore the application JAR.", 14, false)));
        message.add(center(action("View Dashboard", DASHBOARD)));
        JPanel view = new CardPanel(new GridBagLayout());
        view.add(message);
        return view;
    }

    private JPanel settings() {
        JPanel card = new CardPanel(new BorderLayout(20, 12));
        card.setBorder(new EmptyBorder(24, 24, 24, 24));
        card.add(label("Appearance", 18, true), BorderLayout.NORTH);
        JPanel controls = panel(new GridLayout(0, 2, 12, 10));
        controls.add(mode);
        preference.setName("settings.theme");
        preference.addActionListener(e -> toggleTheme());
        controls.add(preference);
        JComboBox<Integer> sizes = new JComboBox<>(new Integer[]{14, 16, 18});
        sizes.setSelectedItem(fontSize);
        sizes.setName("fontSize");
        JLabel sizeLabel = new JLabel("Text size (pt)");
        sizeLabel.setLabelFor(sizes);
        controls.add(sizeLabel);
        controls.add(sizes);
        for (var option : new JCheckBox[]{animate, sound}) {
            controls.add(option);
            option.addActionListener(e -> saveAppearance(FlatLaf.isLafDark(), fontSize));
        }
        themes.setName("settings.themes");
        backgrounds.setName("settings.backgrounds");
        motion.setName("settings.motion");
        reduce.setName("settings.reduce");
        contrast.setName("settings.contrast");
        for (var option : new JCheckBox[]{themes, backgrounds, motion, reduce, contrast}) {
            controls.add(option);
            option.addActionListener(e -> {
                updateOptions();
                if (e.getSource() == contrast) applyAppearance(FlatLaf.isLafDark(), fontSize);
                else restyle();
            });
        }
        controls.add(new JLabel("F1 explains unavailable actions"));
        intensity.setName("settings.intensity");
        strength.setLabelFor(intensity);
        controls.add(strength);
        controls.add(intensity);
        intensity.addChangeListener(e -> {
            updateOptions();
            if (!intensity.getValueIsAdjusting()) restyle();
        });
        updateOptions();
        sizes.addActionListener(e -> {
            int selected = (Integer) sizes.getSelectedItem();
            if (selected != fontSize) applyAppearance(FlatLaf.isLafDark(), selected);
        });
        card.add(controls);
        saveStatus.setName("saveStatus");
        saveStatus.setText(settings.loadFailed() ? "Could not read settings. Using defaults." : "Settings are saved on this device.");
        card.add(saveStatus, BorderLayout.SOUTH);
        JPanel content = panel(new BorderLayout(0, 20));
        content.add(card, BorderLayout.NORTH);
        JPanel about = new CardPanel(new GridLayout(0, 1, 0, 8));
        about.setBorder(new EmptyBorder(24, 24, 24, 24));
        about.add(label("DevLearn", 18, true));
        about.add(new JLabel("Offline desktop edition  ·  Java " + Runtime.version().feature()));
        about.add(new JLabel("Alt+1 to Alt+9: switch pages   ·   Ctrl/Cmd+K: search"));
        content.add(about);
        var reset = new JButton("Reset learning progress…");
        reset.setName("resetProgress");
        reset.addActionListener(e -> {
            int result = JOptionPane.showConfirmDialog(this,
                    "Clear lesson and exercise completions, lab skills, recent lessons, quiz attempts,\n"
                            + "study reviews, English diagnostic results, skill practice and all writing drafts?",
                    "Reset learning progress", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (result != JOptionPane.YES_OPTION) return;
            context.progress().reset();
            gitLab.resetProgress();
            linuxLab.resetProgress();
            dockerLab.resetProgress();
            if (courses != null) {
                courses.resetDraft();
                courses.library();
            }
            if (practice != null) practice.reset();
            if (quizzes != null) quizzes.reset();
            refreshSummary();
        });
        content.add(reset, BorderLayout.SOUTH);
        var canvas = new com.devlearn.ui.learning.ReadingPage();
        canvas.add(content);
        var scroll = new JScrollPane(canvas);
        scroll.getViewport().setOpaque(false);
        scroll.setOpaque(false);
        scroll.setBorder(null);
        var view = panel(new BorderLayout());
        view.add(scroll);
        return view;
    }

    private void toggleTheme() {
        applyAppearance(!FlatLaf.isLafDark(), fontSize);
    }

    private void applyAppearance(boolean dark, int size) {
        fontSize = size;
        ThemeConfig.apply(dark, size, contrast.isSelected());
        restyle();
    }

    private AppSettings.Appearance appearance() {
        return new AppSettings.Appearance(themes.isSelected(), backgrounds.isSelected(), intensity.getValue(),
                motion.isSelected(), reduce.isSelected(), contrast.isSelected());
    }

    private void updateOptions() {
        var style = appearance();
        strength.setText("Background intensity   " + style.intensity() + "%");
        Availability.set(backgrounds, style.themes() && !style.contrast(),
                style.contrast() ? "Turn off high contrast to show artwork." : "Enable course themes first.");
        boolean artwork = backgrounds.isEnabled() && style.backgrounds();
        Availability.set(intensity, artwork, "Enable course themes and background designs with high contrast off.");
        Availability.set(motion, artwork && !style.reducedMotion() && style.intensity() > 0,
                style.reducedMotion() ? "Turn off Reduce motion to animate artwork." : "Enable backgrounds and raise intensity above zero.");
        Availability.set(animate, !style.reducedMotion(), "Turn off Reduce motion to animate rewards.");
    }

    private void stylePages() {
        var style = appearance();
        if (courses != null) courses.updateAppearance(fontSize, style);
        if (practice != null) practice.updateAppearance(fontSize, style);
        if (quizzes != null) quizzes.updateAppearance(fontSize, style);
    }

    private void restyle() {
        stylePages();
        updateTheme();
        showPage(controller.current());
        saveAppearance(FlatLaf.isLafDark(), fontSize);
    }

    private void saveAppearance(boolean dark, int size) {
        long change = ++revision;
        saveStatus.setText("Saving settings…");
        settings.save(new AppSettings(dark, size, animate.isSelected(), sound.isSelected(), appearance())).whenCompleteAsync((ignored, error) -> {
            if (change == revision && isDisplayable()) {
                saveStatus.setText(error == null ? "Settings saved." : "Could not save settings. Check folder permissions.");
            }
        }, SwingUtilities::invokeLater);
    }

    private void updateTheme() {
        boolean dark = FlatLaf.isLafDark();
        rail.setBackground(dark ? new Color(0x1F2937) : Color.WHITE);
        String hint = dark ? "Switch to light mode" : "Switch to dark mode";
        theme.setIcon(new Glyph(dark ? "sun" : "moon", 20));
        theme.setToolTipText(hint);
        theme.getAccessibleContext().setAccessibleName(hint);
        mode.setText(dark ? "Dark mode" : "Light mode");
        preference.setText(hint);
        refreshSummary();
        title.setFont(title.getFont().deriveFont(Font.BOLD, fontSize + 9f));
        mode.setFont(mode.getFont().deriveFont((float) fontSize));
        repaint();
    }

    private JButton action(String text, Page page) {
        JButton button = new JButton(text);
        button.putClientProperty("FlatLaf.style", "arc: 16; margin: 8,14,8,14");
        button.addActionListener(e -> controller.navigate(page));
        return button;
    }

    private static JLabel label(String text, int size, boolean bold) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) size));
        return label;
    }

    private static JPanel panel(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    private static JPanel center(Component component) {
        JPanel panel = panel(new GridBagLayout());
        panel.add(component);
        return panel;
    }

}
