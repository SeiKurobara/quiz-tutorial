# DevLearn

DevLearn is an offline-first desktop learning platform for Linux CLI, Docker,
and Git. The application uses Java 21, Swing, FlatLaf, Jackson and Maven.
All content is free. No account, server, Docker daemon or shell installation
is required.

## Try a lesson

Choose **Start learning**, copy the example `pwd`, and open practice.
Type the command or paste it into the simulated terminal and press Enter.
Return to Courses to mark the lesson complete. Next, experiment with `ls -a`
and `ls -A`: which one hides the current and parent directory entries?

- Three beginner courses, six modules, twelve lessons and twelve linked labs.
- Guided examples, common mistakes, tips, self-checks and resettable simulations.
- Three five-question quizzes with previous/next navigation, explanations,
  answer review and retries. Unanswered questions count as incorrect.
- Resume suggestions, recent lessons, completion bars and quiz history.
- Keyboard navigation, light and dark themes and adjustable text.

## Install

Download and extract the `devlearn-uat` artifact from a successful
[UAT workflow](https://github.com/SeiKurobara/quiz-tutorial/actions/workflows/ci.yml?query=branch%3Auat).
With Java 21+ installed, run `java -jar devlearn.jar` in the extracted
directory. Alternatively, clone the `uat` branch and build from source.

## Build and run

Install a JDK 21 or newer. The included Maven Wrapper downloads Maven and
dependencies on first use. From the repository root on Windows:

```powershell
.\mvnw.cmd clean verify
java -jar target/devlearn.jar
```

On Linux or macOS use `./mvnw clean verify`. The packaged JAR includes
FlatLaf and runs offline with Java 21+ and a graphical desktop.

Use the sidebar or press Ctrl+K (Cmd+K on macOS) to search pages, courses,
lesson titles and example commands, then
Enter to open the first match. Alt+1 through Alt+6 select pages in sidebar
order. Switch themes in Settings or the top bar, and choose 14, 16 or 18 pt
text in Settings. Preferences are saved to `~/.devlearn/settings.json`.
On Windows, close the application before rebuilding to release the JAR.

Progress lives in `~/.devlearn/progress.json`, with a recovery copy at
`~/.devlearn/progress.json.bak`. Use one application instance per profile.
Reset in Settings clears the learning history and recovery copy after
confirmation. Practice Reset restores only the simulated lab state.
Lesson completion is independent of exercises and quiz performance.

## Architecture and verification

`ApplicationContext` loads content and profile data before building the
Swing window on the event dispatch thread. `MainFrame` uses `CardLayout`
and a UI-independent `NavigationController`. Services handle scoring,
recommendations and persistence. JSON repositories implement the storage
contracts. Settings and progress writes run on ordered background queues.
The command parser updates only in-memory state; supported commands are a
small teaching subset. The terminal never runs input on your computer.

`./mvnw test` runs headless unit tests. `verify` also packages the executable
and runs Swing integration tests with Failsafe. Swing tests skip in headless
environments; CI provides a display via Xvfb. Reports are in
`target/surefire-reports`, `target/failsafe-reports`, and
`target/site/jacoco/index.html`. JaCoCo enforces 90% service, 85% repository,
95% practice and 95% quiz evaluation line coverage. Swing tests check
component state and rendered colors and capture `target/screenshots/`.
Tests use JUnit 5, AssertJ, Mockito and Swing's EDT APIs.

## Documentation and roadmap

- [UAT walkthrough and limitations](docs/uat.md)
- [Research and content review](docs/learning/README.md)
- [Future backend integration](docs/backend-integration.md)

Future work: more labs and review missions, downloadable content, then
optional account-based synchronization. The offline client remains usable
without any of these services.

## Development workflow

Start each task from `dev`. Use `feature/<topic>` for new functionality,
`bugfix/<topic>` for fixes, `enhancement/<topic>` for improvements, and
`docu/<topic>` for documentation.

Merge reviewed, tested work into `dev`. Promote release candidates to `uat`
for user acceptance testing, then promote accepted releases to `main`.
