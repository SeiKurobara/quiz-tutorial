# Phase 7 · Fraction ordering

Trial `6fb82b6d074b317f3d3e32d077a4aacaf33bde44` froze the interfaces,
policy choices, Java templates and four JUnit tests before inference.
The planner orders dependencies: StripFraction → compare → ascending.
Each task receives the declared interface, choices and goal, never a
previous draft. The renderer accepts only the exact reviewed policy set.

| Gemma 12B assignment | Decision |
| --- | --- |
| StripFraction | Reject: nonzero instead of positive denominator; reduction would discard entered terms. |
| compare | Reject: decimal instead of exact cross products. |
| ascending | Accept: empty list, stable ties and immutable result. |

Three local calls, seeds 900–902, no retries or fallback. Request time
10.187 s, including 5.956 s reported loading. Minimum sampled free memory
13.85 GiB; maximum sampled resident VRAM 7.07 GiB. All interfaces matched;
only 1/3 complete policies matched. Raw proposals could not deliver the
feature. Replacing both rejected sets produced exactly the host-only
source, which needs zero calls. The model added no demonstrated benefit
here. This is one feature with fixed implementations, not a reliability
estimate for independent Java authorship. Prefer the host alone for
fully specified operations like these.

Offline replay with the original local receipts and a clean checkout:

```powershell
python -B tools/team.py structured-results --id 6fb82b6d074b317f3d3e32d077a4aacaf33bde44 --reviewed e96b79828b4169fd38b4cd2771320ee311c77f416b1bc6dec18f58067dffe201
```

The reviewed check compares both installed files with the templates and
the test blob with its frozen predecessor. A disposable offline Maven
project checks a deliberately defective variant, the reviewed Java and
the same defective variant again. The negative control was added after
inference. All four assertions must fail on both defective runs and pass
on the reviewed implementation. The grid oracle checks 8,100 ordered pairs
using a common denominator of 27,720. Other checks cover integer limits,
invalid counts, empty input, ties and immutable snapshots. Local receipts
bind the revision, review, test blob, source and Surefire report hashes.
