# Replacing local storage

`ApplicationContext.load(Path)` is the composition root. It currently builds
JSON adapters for `CourseRepository`, `QuizRepository`, `ProgressRepository`
and `SettingsRepository`. The first two read bundled resources. Progress
and preferences belong to the local OS user.

1. Implement new adapters against the existing interfaces. Map transport
   objects to domain records at the boundary. Preserve course, lesson,
   exercise, question and attempt IDs across releases. Never use a title
   or the current list position as a synchronization key.
2. Inject the new adapters in the composition root. Keep local preferences
   on the device. Leave quiz evaluation, navigation and views unchanged.
   `PracticeService` currently reads bundled fixtures directly; extract a
   separate exercise repository before enabling remote lab updates.
3. Keep authentication and refresh behind an authenticated transport.
   Scope cached progress and pending writes by account. Do not put secrets
   in lesson JSON, progress files or Swing components.
4. Load the local snapshot first. Fetch and validate remote catalogs off
   the event thread, with timeouts and an offline fallback. Apply new
   snapshots on the EDT between lessons, never mid-attempt.
5. Merge completed IDs as sets and quiz attempts by attempt ID, using
   idempotent writes. Introduce revisions and timestamps for recent activity
   and a reset generation before synchronization so stale devices cannot
   restore deleted progress. Current `reset()` is local only.
6. Test adapters against the same repository contracts, including missing
   resources, malformed payloads, timeouts, retries and conflict handling.

Spring Boot and a relational database could provide those endpoints later.
No backend components or credentials are needed in this release.
