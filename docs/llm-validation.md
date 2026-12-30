# LLM review checkpoint — RC.6 baseline

Scope: the 16 lessons from `llm-predict` through `llm-throughput` at
`927d2df`, their 80 examples, 32 drills, checks, six project scripts and
the offline decoder. The local QA model reviewed the check keys and then
the full teaching text. Its second pass reported no discrepancies. Lead
review still found a prompt mismatch and missing intermediate explanations.

## Decisions

* Reject the earlier sampler draft: retaining by probability value rather
  than index can keep all five tied entries when K is three. Reject the QA
  array `[.2,.2,.2,0,0]`: after filtering, each survivor gets one third.
  Keep the index-based implementation and check it against the lesson.
* Reject the content draft's interchangeable word and token budgets,
  unprovided citation task and promised arithmetic accuracy after
  quantization. A result from one prompt cannot establish model accuracy.
* Reject the UI drafts' general word-to-token equivalence and Enter-to-focus
  instructions for disabled buttons. The installed lab uses an illustrative
  whitespace rule; the app provides F1 help.
* Keep the shipped keys. Align the suggested third prompt with `drink cup`;
  explicitly teach cosine arithmetic, schema requirements, accuracy and
  the direction of attention scaling. No changes to progress identifiers.

## Independent checks

* For equal visible scores the normalized weight is `1/n`. The three
  visibility rows are `100`, `110`, `111`. The sampling fixture reaches
  `.50`, `.80`, `.95`, `1`; `.75` needs two and `.92` needs three.
  The first two renormalize to `.625` and `.375`. At exactly `.80`
  the original sampler retained three due to rounding. Allow one unit
  in the last place at the cutoff; test both the boundary and a value
  just above it, keeping at least one candidate even at tiny thresholds.
* Context: `100-30-10=60`, `100-25-50=25`, `10-7=3`. Ideal packed GB:
  `14*4/8=7`, `8*16/8=16`. Adapter counts: `1*16=16`, `3*16=48`,
  `2*(10+6)=32`. Opposite vectors have cosine `-1`.
* Project traces: `POST → /api/generate → false`, `B → 1 → 0`,
  `D2 → 9am → unknown`, `add → [9,15] → 24`, `80 → 2 → hold`,
  `20 → 15 → A`. The retrieval answers use each prompt's own documents.
* Generation rates use decoding seconds: `60/2=30`, `45/3=15`,
  `100/4=25`. A well-formed answer may still be wrong.

Primary references supplementing the lesson links:
[generation](https://docs.ollama.com/api/generate),
[running models](https://docs.ollama.com/api/ps),
[timing units](https://docs.ollama.com/api/usage),
[MCP roles](https://modelcontextprotocol.io/docs/learn/architecture),
[Transformer §3.2](https://arxiv.org/abs/1706.03762),
[LoRA](https://arxiv.org/abs/2106.09685) and
[QLoRA](https://arxiv.org/abs/2305.14314).

For future batches, inspect the raw drafts, recompute answers, verify
sources, trace each quiz to visible instruction, and run the full build.
An independent model's favorable review is advisory only.

## First expansion batch: Attention by hand

Two GPT-OSS drafts required correction. The first reversed the causal
mask and compared scores across different queries. The second used two
queries for one row and attributed the resulting vector to the future
position. Follow [section 3.2.1, equation 1](https://arxiv.org/html/1706.03762v7):
hold B's query fixed, omit C before normalization and assign the output
to B. Scaling controls the typical score magnitude; it does not guarantee
stable training.

Independently recomputed drill pairs and checks: `(3,2;6)`,
`(0.75,0.25;0.4)`, `(2,4;7)`. In the project the raw products are
`(1,1,18)`, the visible scaled scores tie, weights are `(0.5,0.5,0)`
and the output is `(1,3)`. The three new checkpoints follow the old
last lesson to preserve the order of existing prerequisites.

## RC.9 — Transformer architecture and inference

Retained the 19 existing gates. The new core path and optional inference
path both follow `llm-values`. The project traces `5+3=8`, `8−2=6`, then
the separate readout `2×6=12`. All 20 drill keys and 10 check keys were
recomputed independently. The comparison tabs use illustrative fixtures.

Rejected fractional head widths, incorrect cosine signs, a misplaced
residual and invented speed ratios from the drafts. The QA review also
incorrectly proposed a common rotation rate, sample variance and moving the
second bias before ReLU. References:

* [Transformer §§3.2–3.5](https://arxiv.org/html/1706.03762v7): concatenate
  heads, add position signals, and keep the second bias after ReLU.
* [RoFormer](https://arxiv.org/html/2104.09864v5): rotation frequencies
  depend on pair index. The lesson uses a single illustrative pair.
* [LayerNorm](https://docs.pytorch.org/docs/stable/generated/torch.nn.LayerNorm.html)
  uses population variance. For (3,5,7) this is 8/3, not 4/3.
  [Pre-LN](https://arxiv.org/abs/2002.04745) normalizes inside the branch.
* [KV caching](https://huggingface.co/docs/transformers/cache_explanation)
  and [prefill](https://arxiv.org/abs/2401.09670): count both vectors for
  each processed position. Four prompt tokens and two feedback passes
  project 6 positions versus 15 with full recomputation. The first token
  selected after prefill is not yet stored. These counts do not measure speed.
