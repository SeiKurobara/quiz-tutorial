# LLM pilot review

The pilot contains 16 lessons across 14 modules, 80 examples, 32 short
exercises, six simulated projects and one graded visual checkpoint. The
70-lesson target is a future expansion. Projects rehearse design decisions;
they do not deploy services or train a model.

Local research and implementation drafts were checked before integration:

- [Tokenization summary](https://huggingface.co/docs/transformers/tokenizer_summary):
  token boundaries depend on the tokenizer. Only the teaching fixture uses
  whitespace. [Context length](https://docs.ollama.com/context-length) is in
  tokens, not words. Overflow behavior depends on the application.
- [Attention Is All You Need](https://arxiv.org/abs/1706.03762), sections 3.2
  and 3.2.3: later queries can attend to earlier keys, not vice versa. The
  lab uses identity projections, one causal head and a fixed output mapping,
  without learned positional encodings, residual stacks or training.
- [Generation parameters](https://huggingface.co/docs/transformers/main_classes/text_generation):
  temperature below one sharpens unequal scores relative to one. In this
  lab zero is greedy. Tied logits retain vocabulary order. Tests check
  normalization, overflow resistance and exact cutoffs in the chosen order.
- [QLoRA](https://arxiv.org/abs/2305.14314): low-precision base weights
  and trainable adapters are different quantities. Counting packed bytes
  does not establish arithmetic accuracy or total device memory usage.
- [Ollama usage](https://docs.ollama.com/api/usage): divide generated
  tokens by generation seconds. A short local smoke run checks integration,
  not comparative model performance.

Next curriculum work includes deeper model architectures, distillation,
multimodal inputs, training visualizations and more independent projects.
