# Design decisions

## 1. Fixing the concurrency bugs with the right tool for each
| Problem | Fix | Why this and not something else |
|---|---|---|
| Per-vessel totals lost when the shared `HashMap` was changed by several threads | `ConcurrentHashMap` with `merge(vessel, kg, Long::sum)` | `merge` does the read, add and write as one step per key, and different vessels do not block each other. Locking the whole method would have made the workers run one at a time. |
| Overweight counter lost increments | `AtomicLong.incrementAndGet()` | One shared number needs one atomic step, not a lock. |
| Warnings list lost entries and crashed workers with `ConcurrentModificationException` | `ConcurrentHashMap.newKeySet()` | Several threads can add at once and nothing loops over the list while others change it. The original duplicate check also became unnecessary. |
| File readers never closed | try-with-resources in `processFile` | The reader is closed even when the loop ends in an error, which a `close()` after the loop would not guarantee. |
| A bad line killed a worker and the rest of its file was lost | `ManifestParser` throws `ManifestException`, and `processFile` records the line in a rejected-lines queue | Bad data is reported and the rest of the file is still counted. |

I did not use `synchronized` on `processFile`. That would be correct but would make 8 workers behave like 1.

## 2. Structure
`domain` (rules, no dependencies) <- `io` <- `tally` <- `report`, `tools` <- `cli`. Each package depends only on the ones below it. `TallyResult` is a read-only record, so the report and the stress harness cannot change the totals.

## 3. Adding transhipment safely
`Consignment` is a sealed interface. When I tested adding a third kind (`Transhipment`), the program stopped compiling in `WeightRules.limitKg` and `WeightRules.limitDescription`, because those `switch` expressions no longer covered every kind:

```
WeightRules.java:12: error: the switch expression does not cover all possible input values
WeightRules.java:20: error: the switch expression does not cover all possible input values
```

So the rules cannot be forgotten. The one place the compiler cannot check is the text `switch` in `ManifestParser`. Until a `case "TRANSHIPMENT"` is added, those lines are rejected and listed in the report, never silently counted or dropped.

## 4. Improvement beyond the brief: bad lines are reported, not lost

**What the original did.** `processFile` only caught `IOException`. A line with too few fields or a weight that was not a number threw an error that nobody caught, so the worker thread died and the rest of that vessel's file was never read. The program still printed a normal-looking report. A line with an unknown consignment type, such as TRANSHIPMENT, was skipped with no error and no message: it was not counted, not checked against any limit, and the report looked normal. I confirmed all of this by running the original code (commit `fba083f`) on a copy of one manifest. A line with too few fields killed the worker with `ArrayIndexOutOfBoundsException`, and a valid line after it was never counted (1273381 kg). A TRANSHIPMENT line was silently skipped, and the valid line after it was counted (1293381 kg).

**What it does now.** `ManifestParser` checks each line and throws a `ManifestException` with the reason. `processFile` catches it, records the file name, the line number, the reason and the line itself, and carries on with the next line. The report ends with a section such as "3 lines could not be read and were NOT counted", with examples.

**Why it matters.**
- *For the business:* a container on a bad line can never be missed without anyone knowing. The report says how many lines were left out, so a clerk knows to check them. Before, an overweight container could disappear and the report looked fine.
- *For the next engineer:* when transhipment arrives, a transhipment line is rejected and listed until the parser handles it. It is not silently counted wrongly or dropped. The report points to the exact file and line to look at.

**How I checked it.** I added three bad lines (too few fields, a non-numeric weight, an unknown type) and one valid line to a copy of one manifest. The program counted the valid line, rejected the three bad ones with their reasons, and carried on (1293381 kg, 3 lines listed).

## 5. Choices I left as they are
- **Reader counters in `ManifestFiles`:** they exist so the stress harness can prove readers are closed. That check is the evidence the leak is fixed, so I kept it.
- **Parsing rules:** I did not make parsing stricter (exact field count, trimming spaces). That would change which lines are accepted, and the brief says to report exactly what the original reports. It is a decision for the business.
- **Thread counts:** a normal run uses 8 workers, as in the original. The stress test uses 16 to put the tally under more pressure.
- **One tally per run:** each run creates a new `ManifestTally`, so the shared tallies are never reused.