# DIAGNOSIS: observations before any code change

Sections 1 to 5 were written and committed before I changed any code (commit `1f98667`). The raw output for them is saved in `evidence/before/`. Section 6 was added at the end, after the fixes.

## 1. What I ran
| Command | Result |
|---|---|
| `stress` (200 runs, 16 threads) | 200 wrong, 10 with a crashed worker, readers 30000 opened / 0 closed |
| `stress 500 8` (500 runs, 8 threads) | 499 wrong, 14 with a crashed worker, readers 75000 opened / 0 closed |
| `stress 50 1` (50 runs, 1 thread) | 0 wrong, 0 crashed, readers 7500 opened / 0 closed |
| Normal program run 150 times | Worker crashes of two kinds (see section 3) |

## 2. What I observed
| Failure | Category | Evidence |
|---|---|---|
| Grand total wrong, different each run | Only under load, depends on timing | Wrong in 699 of 700 multi-thread runs, correct in all 50 single-thread runs |
| Flag count below 251 | Only under load | Short in nearly every multi-thread run, even when the container count was right |
| Overweight container count sometimes low | Intermittent, only under load | Correct in some multi-thread runs, low in others |
| Worker crashes | Intermittent, only under load | 10 and 14 runs with a crash, none with 1 thread |
| File readers never closed | Always, with any number of threads | closed = 0 in every run, including 1 thread |

## 3. What the crashes are
I ran the normal program 150 times with the error output saved. Workers died with two kinds of error, both involving the `addWarning` method:
- `java.util.ConcurrentModificationException`, thrown at `BatchTally.java` line 69, where `addWarning` loops over the shared `warnings` list.
- `java.lang.NullPointerException` ("Cannot invoke String.equals"), which from reading the code is `w.equals(msg)` on line 70. It means the list contained an empty (null) entry, even though the program only ever adds real messages.

## 4. Limits of this evidence
- The single-thread run shows the crashes need several threads with this sample data. It does not show the code is safe against bad data, because the sample files may contain no malformed lines.
- I have not seen the open-file limit actually reached. I only know readers are never closed.

## 5. Suspicions (my current understanding, not yet fixed)
- **Totals:** I first thought two workers updating the same vessel's total were overwriting each other, but each manifest file contains exactly one vessel, so no two workers touch the same entry. My updated suspicion is that the shared `HashMap` itself is being damaged: it is not safe for several threads adding entries at once, especially while it resizes (150 vessels means several resizes), so entries can be lost and whole vessels disappear from the total. That fits the grand total being too low by roughly a dozen vessels' worth in some runs, and different each time because it depends on timing. A worker crashing partway through a file would also drop part of that vessel's weight. I have not confirmed which of these is responsible.
- **Overweight counter:** `overweightContainers = overweightContainers + 1` is read, add one, write back, and every worker shares the one variable, so two workers can read the same number and one increment is lost. That is a real risk even if I have not caught it happening. In my printed runs the count was exactly 251 whenever no worker crashed, and below 251 whenever one did. So I suspect the low counts are mostly caused by crashed workers abandoning the rest of their file, not by this race. I cannot tell the two causes apart yet, and I plan to confirm by finding what kills the workers.
- **Warnings list:** I think the flags come out short because several workers add to the same `ArrayList` at once, and `ArrayList` is not safe for that: two workers can pick the same slot and one flag overwrites the other. I can rule out the de-duplication check removing real flags, because every message contains a unique container ID (expected flags and expected containers are both 251). Evidence: in the second command's run 5, the container count was correct (251) and no worker crashed, yet there were only 197 flags, and flags were never above 251 in any printed run, which fits lost additions. I also suspect `addWarning` may be one cause of the worker crashes, because it loops over the list while other workers modify it, which can make Java throw an error. I have not confirmed that.
- **Crashes:** Workers only crashed with several threads, never with 1 thread, so the cause is threads colliding. A bad line in the data would have crashed even the single-thread run every time, so I conclude the sample data has no malformed lines, and the crashes are not a data problem. My suspects are the shared `ArrayList` (growing or being looped over in `addWarning` while another worker adds to it) and, less likely, the `HashMap`. I have not confirmed this because the stress harness only counts crashes and hides the error. Separately, `processFile` catches only `IOException`, so a malformed line (too few fields, or a non-numeric weight) would also kill a worker. That is a latent risk the sample data does not trigger. When a worker dies, the rest of its file is silently skipped, and the normal run still prints a report. Next step: run the normal program many times and read the exception names.
- **File readers:** `processFile` opens each manifest with `openLog` but never calls `close()`: closed stayed at 0 in every run, including with 1 thread (7,500 opened = 50 runs x 150 files). Because it does not depend on threads, it is a plain missing step, and so it is deterministic. A worker that crashes mid-file would also skip a `close()` placed after the loop. I did not see a failure to open files in my runs, probably because abandoned readers get cleaned up eventually, so I believe, but have not shown, that on a busy day with many manifests the system limit on open files is reached. If it is, `processFile` catches the resulting `IOException`, prints one line and carries on, so that vessel's containers would go unchecked while the report still prints.

- ## 6. Final diagnosis

| # | Defect | Root cause | Why intermittent / load-only | Business risk |
|---|---|---|---|---|
| 1 | Worker crashes (`ConcurrentModificationException`, `NullPointerException`) | `addWarning` looped over a shared `ArrayList` while other workers added to it, and concurrent adds could leave empty slots | Needs an add to land during another worker's loop. The loop grows with the list, so it is rare with few threads and none with 1 | A dead worker abandons the rest of its file. The program still prints a normal report, so containers go unchecked unnoticed |
| 2 | Flags lost | Several threads adding to one `ArrayList` overwrite each other's slot | Depends on exact timing of simultaneous adds. Flag count was short in nearly every multi-thread run | A flagged overweight container is missing from the report: fine or refused shipment |
| 3 | Vessel totals wrong | Shared `HashMap` damaged by simultaneous adds and resizes (each file has one vessel, so it is not two workers on one number) | Depends on timing. Wrong in 699 of 700 multi-thread runs, correct in all 50 single-thread runs | Weights reported wrongly |
| 4 | Overweight count sometimes low | `count = count + 1` is read, add, write on one shared variable. Low counts also came from crashed workers | Rare collisions, plus crashes | Under-reported overweight containers |
| 5 | File readers never closed | `processFile` never called `close()`. Not threaded, so closed = 0 even with 1 thread | Deterministic. Only fails when the open-file limit is reached | Eventually manifests cannot be opened and are skipped |
| 6 | Bad or unknown lines | Only `IOException` was caught. Short lines and non-numeric weights killed a worker. Unknown types (TRANSHIPMENT) were silently skipped | Depends on the data, not the load. Sample data has no bad lines | Latent. Hits when transhipment is added |

**Most dangerous: silent loss of containers (1, 2 and 6 together).** An overweight container that slips through means a fine or a refused shipment, and in all three cases the program still prints a normal-looking report, so nobody knows to check. A wrong total can be noticed. A missing flag cannot. Defect 5 is the least urgent because it is slow and gives an error message.