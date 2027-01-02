# Mathematics · RC.14.4

The fourteen lessons use one sequential path. Each checkpoint requires
the lesson, two exercises and at least 80% on four questions (4/4).
The first four lessons supply the foundation quiz. Cumulative assessments
reuse lesson evidence; optional exploration never writes a score.

The [count activities](count-activities.md) let learners vary one quantity
while holding the other fixed. The first slider spans 1–24 and the second
1–12. Division deals whole cards and reports any remainder. Ratios and
rates keep exact fractions instead of truncating or rounding. Each activity
starts fresh when the lesson opens.

## Lesson map and sources

Reviewed 2027-01-01. The examples and explanations are original. Each
lesson includes its source URL for later reading; no connection is needed.

| Lesson | What to check | OpenStax, Prealgebra 2e |
| --- | --- | --- |
| Place value | Keep the zero in an empty position | [1.1](https://openstax.org/books/prealgebra-2e/pages/1-1-introduction-to-whole-numbers) |
| Addition and subtraction | Undo a change to check the result | [1.2](https://openstax.org/books/prealgebra-2e/pages/1-2-add-whole-numbers), [1.3](https://openstax.org/books/prealgebra-2e/pages/1-3-subtract-whole-numbers) |
| Multiplication | Separate group count from group size | [1.4](https://openstax.org/books/prealgebra-2e/pages/1-4-multiply-whole-numbers) |
| Division | Verify equal shares by multiplying | [1.5](https://openstax.org/books/prealgebra-2e/pages/1-5-divide-whole-numbers) |
| Fraction size | Count intervals rather than marks | [4.1](https://openstax.org/books/prealgebra-2e/pages/4-1-visualize-fractions) |
| Equivalent fractions | Scale both counts together | [4.2](https://openstax.org/books/prealgebra-2e/pages/4-2-multiply-and-divide-fractions) |
| Decimals | Distinguish tenths from hundredths | [5.1](https://openstax.org/books/prealgebra-2e/pages/5-1-decimals) |
| Percent | Identify the whole and interpret the percent sign | [6.1](https://openstax.org/books/prealgebra-2e/pages/6-1-understand-percent) |
| Comparing fractions | Count equal steps on one whole | [4.1](https://openstax.org/books/prealgebra-2e/pages/4-1-visualize-fractions) |
| Ordering fractions | Find the middle value and recognize ties | [4.1](https://openstax.org/books/prealgebra-2e/pages/4-1-visualize-fractions) |
| Signed integers | Separate position, opposite and distance | [3.1](https://openstax.org/books/prealgebra-2e/pages/3-1-introduction-to-integers) |
| Adding integers | Count intervals in the direction of a change | [3.2](https://openstax.org/books/prealgebra-2e/pages/3-2-add-integers) |
| Ratios | Name the two groups in order, then simplify | [5.6](https://openstax.org/books/prealgebra-2e/pages/5-6-ratios-and-rate) |
| Unit rates | Find pages per minute and multiply back to check | [5.6](https://openstax.org/books/prealgebra-2e/pages/5-6-ratios-and-rate) |

The last six lessons were reviewed 2027-01-02. The fraction comparisons use the same unit
interval for all markers. The text result preserves the original labels
even for equivalent fractions. Denominators range from 1 to 12; decreasing
one below its numerator moves that point to 1.

## Why this sequence?

The tile and reading examples start with equal groups and sharing before
formal proportion algorithms, following [WWC recommendation 4](https://ies.ed.gov/ncee/wwc/PracticeGuide/15).
[Heller et al. (1989)](https://eric.ed.gov/?id=EJ391133) investigated rate
type and problem setting in seventh graders' proportional reasoning. We
keep the setting fixed while reversing the tile counts, then explicitly
name both units when switching to reading rates. This design has not been
tested for learning gains. See the [draft review](curriculum-lab.md).

[Young and Booth](https://doi.org/10.1037/edu0000371) studied 154 eighth
graders. Negative magnitude knowledge measured on a bidirectional line
predicted algebra improvement ([ERIC abstract](https://eric.ed.gov/?id=EJ1240942)).
This association motivates showing both sides of zero. It does not
establish that this explorer improves learning. The first slider reflects
positions from -6 to 6. In addition, both controls span -6 to 6 and the
result line spans -12 to 12. Text reports the result independently of color.

[Siegler et al. (2012)](https://doi.org/10.1177/0956797612440101)
found that earlier division and fraction knowledge predicted later
mathematics achievement in two longitudinal samples. That association
motivates attention to both topics; it does not prove this sequence works.

The What Works Clearinghouse guides recommend [representations and number
lines](https://ies.ed.gov/ncee/wwc/PracticeGuide/26) and [treating fractions
as numbers](https://ies.ed.gov/ncee/wwc/PracticeGuide/15).
[Yu et al.](https://doi.org/10.1016/j.jecp.2024.105918) randomly assigned
109 fourth and fifth graders to training conditions. Aligning integer and
fraction number lines improved magnitude estimation on novel problems two
weeks later. The explorer aligns a count of shaded parts with a position
between zero and one. This adaptation has not undergone a learner study.

## Extension rules

Add a `math-` topic to a module in `topics/subjects.json`, map its check
to a worked example in `quizzes/check-sources.json`, and keep five
numerically distinct examples. The check and two exercises use three keys;
the remaining examples supply distinct matching questions. Practice and
typed quiz items compare exact ratios by cross multiplication. Numeric
literals are limited to 64 characters. Fractions use integer numerators
and positive integer denominators. Expressions are never evaluated.

Future branches can use the existing roadmap graph: extend arithmetic
with proportions, then algebra and functions before calculus;
use systems of equations before linear algebra and ratios before probability.
Give each branch its own starting lesson and require only the mathematics
it uses. Symbolic answers and proofs need separate assessment designs.
