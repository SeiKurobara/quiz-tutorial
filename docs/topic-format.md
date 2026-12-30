# DevLearn topic packs

For a **standalone subject**, use `topics/subjects.json` as demonstrated by
`llm`. Provide a unique `id`, `title`, `description`, ordered `modules` with
`title`, `level` and `file`, and `activities` (possibly `[]`). Each file
points to a topic array in `topics/`. The first module supplies foundation
lessons and its short checks form the foundation review. Every topic generates
two exercises and three quiz items when using the layout below. Activity
IDs must be globally unique. The decoder activity uses a UI completion event,
not a typed command. No other indexes need updates for this format.

For an existing subject with separately authored base lessons and quizzes,
use the original layout below.

All paths below are relative to `src/main/resources`. To add a subject:

1. Add its stable lowercase slug to `courses/index.json`, a base course
   in `courses/<slug>.json` and a foundation quiz in `quizzes/quizzes.json`.
   Follow the existing course, module, lesson and quiz schemas.
2. Add an entry in `topics/foundations.json` for each base lesson, using
   its existing ID and examples, with one transfer lab. Supply the primary
   lab in `exercises/<slug>.json` using the exercise schema in `exercises/labs.json`.
   Use `engine: "challenge"` with accepted `answers` and nonempty `output`
   for new subjects without a specialized Java simulator.
3. Add ordered `{course,file,level,title}` entries to `topics/index.json`.
   Each file is a slug without extension. The pack generates lessons,
   reference cards, labs and topic quizzes. Keep lesson IDs globally unique
   and never reorder published labs: IDs use `<lesson>-lab-<number>`.
4. Optional: add a `project-` ID in `topics/projects.json` linked by `lessonId`.
   A project uses ordered, distinct `answers`, one feedback line per step in
   `output`, and a `goal` describing the first input. Later feedback introduces
   the next step. The project engine tracks a cursor, not a shell.
5. Run `./mvnw clean verify` with a graphical display. Check the answer keys
   against their sources and test negative cases before publishing. New
   stateful behaviors implement `PracticeEngine` and register in `PracticeService`.
   Ordinary topic additions need no Java or UI changes.

Each `src/main/resources/topics/<pack>.json` is an array of topics in lesson
order. Each topic has these fields (example only):

```json
{
  "id":"linux-cat",
  "name":"cat",
  "title":"Join two notes",
  "meaning":"Concatenate files and print them on standard output.",
  "story":"Trivia: with no file operands, cat reads standard input.",
  "source":"https://man7.org/linux/man-pages/man1/cat.1.html",
  "intro":"An incident log was split at midnight. You can read the two halves as one stream without changing either file. Assume a and b each end in a newline.",
  "examples":[
    ["cat a","Print the first note."],
    ["cat a b","Print a followed by b."],
    ["cat b a","Reverse the order of the files, not their lines."],
    ["cat -n a","Number all lines, including blank lines."],
    ["cat -b b","Number only nonempty lines."]
  ],
  "mistake":"cat does not insert a newline between files.",
  "tip":"Check the order of the operands before joining notes.",
  "labs":[
    ["Read a followed by b with cat.","cat a b","The contents of a appear before b.","Put both names after cat."],
    ["Use cat and a short flag to number only nonempty lines of b.","cat -b b","Nonempty lines are numbered.","Think of nonblank lines."]
  ],
  "check":["Which short cat flag numbers every line?","-n","The -n option includes empty lines too."]
}
```

Examples are `[input, explanation]`; labs are `[goal, exact input, simulated
observation, hint]`; check is `[question, short exact answer, rationale]`.
Use five distinct examples, two distinct labs whose inputs occur in examples,
and a short unambiguous check. The two labs also become command recall
questions. Use plain strings, no HTML. Keep each lab goal self-contained,
under 115 characters, and specify syntax when multiple answers are possible.
Use `Trivia:` for documented behavior, `History:` only with evidence about
origins, `Memory aid:` for a mnemonic. Do not invent origins or quotes.
