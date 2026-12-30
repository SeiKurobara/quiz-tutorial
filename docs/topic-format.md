# DevLearn topic packs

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
