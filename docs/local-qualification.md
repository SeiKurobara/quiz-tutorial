# Phase 2 · bounded repair and delivery, 2027-01-02

Run `76350faba687edb4b758495487f1e0575a024303` used the three pinned local
builds. The host compiled `BehaviorProbe.java` against the checksum-verified
RC.14.0 UAT JAR. It collected 1,578 input/output pairs across ten rules,
confirmed each seeded defect, then checked candidate parameters against
every input for that rule. The host owns the four formula families. No
generated code was executed. These tasks measure constrained rule repair,
not unsupervised Java development.

## Behavioral probes

Each model saw ten rules with both native calls and schema-constrained
JSON at 4K, 8K and 16K, using the same seed per rule. The scores below
were identical at each window. The largest reported prompt was 717 tokens;
this comparison does not measure long-context comprehension.

| Model | Native per window | JSON per window | Total |
|---|---:|---:|---:|
| Gemma 12B | 6/10 | 5/10 | 33/60 |
| Qwen 9B | 6/10 | 4/10 | 30/60 |
| Gemma E4B | 2/10 | 1/10 | 9/60 |

Native calls passed 42/90 versus 30/90 for JSON. The system prompt and
response mechanism changed together. Repeated windows are not independent
tasks. Across probes and workflows, 30 of 194 repair stages that received
a behavioral failure subsequently passed within that stage.

## Delivery

Each strategy used schema mode at 4K on ten rules × three seeds. A pass
required a correct repair, a regression example exposing the original fault
and a correct example for a specified documentation input. The host rendered
the example. Dependent stages stopped on failure.

| Strategy | Repaired | Passed QA | Delivered | Median service time per attempted workflow |
|---|---:|---:|---:|---:|
| Gemma 12B alone | 14 | 10 | 10/30 | 1.648 s |
| Gemma 12B, Qwen fallback on repair failure | 18 | 14 | 14/30 | 2.134 s |
| Qwen repair, Gemma 12B QA, E4B example | 15 | 12 | 12/30 | 1.243 s |

Fallback recovered 4 of 16 failed repairs. Strategies shared model residency
through batched stages. Service times include early exits and exclude queue
waits. This small comparison does not establish a general strategy winner.
Keep native calls, 4K, serialized supervised drafts and bounded local fallback.
Accept 72 probes and 36 deliveries for their measured criteria only. Reject
108 probes and 54 deliveries. No result qualifies for unattended integration.

## Hardware and recovery

The isolated loopback server held Gemma 12B and E4B fully on the GPU at
4K. The gate required at least 1 GiB free dedicated memory and 8 GiB free
RAM before each pair. Minimum sampled free RAM across the batch was 8.61 GiB.
The usual server remained configured for one model and one parallel request.

Windows locked the temporary working directory during shutdown after 34
saved probes. The run resumed from those receipts. Pair times were recovered
as the sum of serial or maximum of concurrent request times: 12.498 s
serial vs 10.391 s parallel for eight pairs each. These are estimates,
not wall-clock measurements. Formats alternated by rule between groups.
No production concurrency change is justified. The harness now saves each
pair before cleanup and tolerates delayed Windows directory release.

## Offline reproduction

On the originating checkout with the original common Git directory and JAR:

```powershell
python -B tools/team.py qualification-results --id 76350faba687edb4b758495487f1e0575a024303
```

The audit rebuilds the reference vectors, checks the matrix, verifies accepted
submission fingerprints and behavior, and traces the handoffs through all
369 phase receipts (733 model responses). Raw receipts remain local. It
does not regenerate failed responses or require a running Ollama server.
