# Dua Timber Exporters: Daily Manifest Tally

This program reads the port's manifest files, one per vessel, totals the weight loaded on
each vessel, and flags every container over its legal limit.

The original version gave wrong totals, crashed workers and leaked open files when it was
busy. Those problems are fixed. See `DIAGNOSIS.md` for what was wrong, `DESIGN.md` for the
design decisions, and `evidence/before` and `evidence/after` for the stress-test results.

## Running it

You need JDK 21. Sample data is in `data/`.

Compile on Windows (PowerShell):

```powershell
javac -d target/classes (Get-ChildItem -Recurse src\main\java -Filter *.java).FullName
```

Compile on Linux or macOS:

```bash
javac -d target/classes $(find src/main/java -name '*.java')
```

`mvn compile` also writes to `target/classes`, so the commands below work after either build.

```
# run the tally once and print the report
java -cp target/classes BatchTally

# stress test: runs the tally many times and checks every result (runs, then threads)
java -cp target/classes BatchTally stress 500 8

# regenerate the sample data (optional)
java -cp target/classes BatchTally generate
```

## Layout

| Package | Purpose |
|---|---|
| `domain` | Consignment kinds and the weight rules |
| `io` | Finding, opening and parsing manifest files |
| `tally` | The worker threads and the shared tallies |
| `report` | The text the clerks read |
| `tools` | Sample data generator and stress harness |
| `cli` | Command-line commands |