# DevLearn

DevLearn is an offline-first desktop learning platform for Linux CLI, Docker,
and Git. The planned application uses Java 21, Swing, FlatLaf, and Maven.

## Development workflow

Start each task from `dev`. Use `feature/<topic>` for new functionality,
`bugfix/<topic>` for fixes, `enhancement/<topic>` for improvements, and
`docu/<topic>` for documentation.

Merge reviewed, tested work into `dev`. Promote release candidates to `uat`
for user acceptance testing, then promote accepted releases to `main`.

The initial application foundation is tracked on `feature/project-foundation`.
