# DevLearn

DevLearn is an offline-first desktop learning platform for Linux CLI, Docker,
and Git. The application shell uses Java 21, Swing, FlatLaf, and Maven.

## Build and run

Install a JDK 21 or newer. The included Maven Wrapper downloads Maven and
dependencies on first use. From the repository root on Windows:

```powershell
.\mvnw.cmd clean verify
java -jar target/devlearn.jar
```

On Linux or macOS use `./mvnw clean verify`. The packaged JAR includes
FlatLaf and runs offline with Java 21+ and a graphical desktop.

Use the sidebar or press Ctrl+K (Cmd+K on macOS) to search pages, then
Enter to open the first match. Alt+1 through Alt+6 select pages in sidebar
order. Switch themes in Settings or the top bar, and choose 14, 16 or 18 pt
text in Settings. Preferences are saved to `~/.devlearn/settings.json`.
On Windows, close the application before rebuilding to release the JAR.
The foundation includes navigation and appearance controls. Courses,
simulated practice, quizzes and saved learning history are planned next.

## Architecture and verification

`Application` starts on the Swing event dispatch thread. `ApplicationContext`
wires the window to a UI-independent `NavigationController`. `MainFrame`
uses `CardLayout` to keep one view per page. Future learning services will
consume repository interfaces backed by local JSON. `SettingsService`
already uses this pattern, queuing writes on a single background thread
and replacing the preferences file atomically via `JsonSettingsRepository`.

`./mvnw test` runs headless unit tests. `verify` also packages the executable
and runs Swing integration tests with Failsafe. Swing tests skip in headless
environments; CI provides a display via Xvfb. Reports are in
`target/surefire-reports`, `target/failsafe-reports`, and
`target/site/jacoco/index.html`. Verification checks 90% service and 85%
repository line coverage and captures dashboards in `target/screenshots/`.

## Development workflow

Start each task from `dev`. Use `feature/<topic>` for new functionality,
`bugfix/<topic>` for fixes, `enhancement/<topic>` for improvements, and
`docu/<topic>` for documentation.

Merge reviewed, tested work into `dev`. Promote release candidates to `uat`
for user acceptance testing, then promote accepted releases to `main`.
