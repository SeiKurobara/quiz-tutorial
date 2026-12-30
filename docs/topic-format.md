# DevLearn topic packs

## Roadmap rules

`topics/roadmap.json` contains one definition per configured subject.
Unlisted subjects use catalog order. Lesson IDs refer to the existing
catalog. A module ID is `module:` followed by its first lesson ID, matching
the existing module assessment convention. Keep this anchor stable.

```json
{
  "subjectId": "demo",
  "mode": "HYBRID",
  "nodes": [
    {"id": "demo-extension", "optional": true, "required": ["demo-intro"]},
    {"id": "demo-next", "recommended": ["linux-1"]}
  ]
}
```

* `SEQUENTIAL`: all lessons are core, in catalog order.
* `HYBRID`: ordered core; individual optional branches specify their own
  parents. Lessons in an optional module follow one another.
* `GRAPH`: explicit mandatory `required` edges only. An omitted requirement
  means the node is an entry point. Multiple parents must all be clear.

Module rules apply to every member. Requiring a module requires its core
checkpoints (all members for an entirely optional module). Use individual
lesson IDs when a branch depends on only part of a module. Recommended
module links lead to the first lesson. Only recommendations may cross
subject boundaries. Reject duplicate rules, cycles, broken references and
mandatory paths through optional lessons. Do not change existing lesson IDs
or store unlock flags in profile data.

For a **standalone subject**, use `topics/subjects.json` as demonstrated by
`llm`. Provide a unique `id`, `title`, `description`, ordered `modules` with
`title`, `level` and `file`, and `activities` (possibly `[]`). Each file
points to a topic array in `topics/`. The first module supplies foundation
lessons and a distinct example per lesson for the foundation review. Each
standard topic generates two exercises and four quiz items. Activity
IDs must be globally unique. The decoder activity uses a UI completion event,
not a typed command.

## Quiz evidence rule (all subjects)

Use only visible lesson material and completed exercises. A hidden answer,
external link, future lesson or optional model response cannot serve as evidence.
For each topic put `"lesson-id":["reviewed key","section"]` in
`quizzes/check-sources.json`. Section is a one-based example number or
`objective`, `intro`, `tip`, `mistake` or `story`. For base courses, check
the actual `courses/` lesson, not just its Reference entry. A numerical
transfer question needs the method in the cited section and all inputs in
the prompt. For authored foundation questions add ordered
`"question-id":["lesson-id:section", ...]` entries in
`quizzes/foundation-sources.json`. The first source is the review destination.
Cover distractors and alternate answers as well as the preferred answer.

`QuizGuide` resolves these references offline. `ContentIT` checks scope,
unique prompts and coverage across the installed catalog. Verify meaning,
arithmetic, command case and plausible alternatives manually: a matching
string alone cannot prove a question is fair. Update the reviewed catalog
count when intentionally adding or removing items.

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
