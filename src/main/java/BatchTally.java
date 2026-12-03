import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import com.duatimber.io.ManifestFiles;

// Dua Timber Exporters: daily manifest tally.
// Reads the port's manifest files, one per vessel, totals the weight loaded on each
// vessel, and flags every container over its legal limit before the ship sails.
// Domestic and export consignments have different limits. It works in a quiet week.
// Run "stress" to see the trouble the clerks keep hitting.
public class BatchTally {

    static final int FILES = 150;
    static final int RECORDS_PER_FILE = 60;

    // Shared tallies. Each one is a thread-safe type, so many workers can update them at once.
    final Map<String, Long> totals = new ConcurrentHashMap<>();   // kilograms loaded per vessel
    final AtomicLong overweightContainers = new AtomicLong();     // containers over their legal limit
    final Set<String> warnings = ConcurrentHashMap.newKeySet();   // one flag per overweight container
    final Queue<String> rejectedLines = new ConcurrentLinkedQueue<>();   // lines that could not be counted

    public static void main(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "run";
        switch (cmd) {
            case "generate" -> generate();
            case "stress" -> stress(args.length > 1 ? Integer.parseInt(args[1]) : 200,
                    args.length > 2 ? Integer.parseInt(args[2]) : 16);
            default -> new BatchTally().runOnce();
        }
    }

    // Read one log file and add its records to the shared tallies.
    // A line that cannot be counted is recorded, never silently dropped.
    void processFile(Path f) {
        try (BufferedReader r = ManifestFiles.openLog(f)) {
            String line;
            int lineNo = 0;
            while ((line = r.readLine()) != null) {
                lineNo++;
                String problem = processLine(line);
                if (problem != null) {
                    rejectedLines.add(f.getFileName() + " line " + lineNo + ": " + problem + " [" + line + "]");
                }
            }
        } catch (IOException e) {
            System.out.println("could not read " + f + ": " + e.getMessage());
        }
    }

    // Handles one line. Returns null if it was counted, or the reason it was rejected.
    String processLine(String line) {
        String[] p = line.split(",");
        if (p.length < 4) return "expected 4 fields but found " + p.length;
        String key = p[0];
        String id = p[1];
        String type = p[2];
        long value;
        try {
            value = Long.parseLong(p[3]);
        } catch (NumberFormatException e) {
            return "weight is not a whole number";
        }
        if (type.equals("DOMESTIC")) {
            totals.merge(key, value, Long::sum);
            if (value > 28000) {
                overweightContainers.incrementAndGet();
                addWarning("Overweight: " + id + " on " + key + ", " + value + " kg (domestic limit 28000)");
            }
        } else if (type.equals("EXPORT")) {
            totals.merge(key, value, Long::sum);
            if (value > 26000) {
                overweightContainers.incrementAndGet();
                addWarning("Overweight: " + id + " on " + key + ", " + value + " kg (export limit 26000)");
            }
        } else {
            return "unknown consignment type " + type;
        }
        return null;
    }

    void addWarning(String msg) {
        warnings.add(msg);      // a set ignores a message it already holds, in one atomic step
    }

    long tally(int threads) throws Exception {
        totals.clear(); overweightContainers.set(0); warnings.clear(); rejectedLines.clear();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        for (Path f : ManifestFiles.listData()) pool.execute(() -> processFile(f));
        pool.shutdown();
        pool.awaitTermination(1, TimeUnit.MINUTES);
        long grand = 0;
        for (long v : totals.values()) grand += v;
        return grand;
    }

    void runOnce() throws Exception {
        long grand = tally(8);
        System.out.println(totals.size() + " vessels loaded, " + grand + " kg in total.");
        System.out.println(overweightContainers.get() + " containers over their legal limit, for example:");
        warnings.stream().limit(5).forEach(w -> System.out.println("  " + w));
        if (!rejectedLines.isEmpty()) {
            System.out.println(rejectedLines.size() + " lines could not be read and were NOT counted, for example:");
            rejectedLines.stream().limit(5).forEach(l -> System.out.println("  " + l));
        }
    }

    // ---------------------------------------------------------------- generate
    static void generate() throws IOException {
        Files.createDirectories(ManifestFiles.DATA);
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(ManifestFiles.DATA, "*.log")) {
            for (Path p : ds) Files.delete(p);
        }
        Random rnd = new Random(42);
        long expectedGrand = 0, expectedScalar = 0;
        Set<String> expectedWarnings = new HashSet<>();
        for (int i = 0; i < FILES; i++) {
            StringBuilder sb = new StringBuilder();
            String vessel = String.format("VESSEL_%03d", i + 1);
            for (int j = 0; j < RECORDS_PER_FILE; j++) {
                String container = String.format("DUA%03d-%02d", i + 1, j + 1);
                boolean export = rnd.nextBoolean();
                long kg = 16000 + rnd.nextInt(10600);
                long limit = export ? 26000 : 28000;
                sb.append(vessel).append(',').append(container).append(export ? ",EXPORT," : ",DOMESTIC,").append(kg).append('\n');
                expectedGrand += kg;
                if (kg > limit) {
                    expectedScalar++;
                    expectedWarnings.add("Overweight: " + container + " on " + vessel + ", " + kg + " kg ("
                            + (export ? "export limit 26000" : "domestic limit 28000") + ")");
                }
            }
            Files.writeString(ManifestFiles.DATA.resolve(vessel + "_manifest.log"), sb.toString());
        }
        Files.writeString(ManifestFiles.DATA.resolve("EXPECTED.txt"),
                expectedGrand + "," + expectedScalar + "," + expectedWarnings.size() + "\n");
        System.out.println("Generated " + FILES + " files. Expected: grand total " + expectedGrand
                + ", overweight containers " + expectedScalar + ", " + expectedWarnings.size() + " overweight flags.");
    }

    // ---------------------------------------------------------------- stress
    static void stress(int runs, int threads) throws Exception {
        String[] e = Files.readString(ManifestFiles.DATA.resolve("EXPECTED.txt")).trim().split(",");
        long expGrand = Long.parseLong(e[0]), expScalar = Long.parseLong(e[1]);
        int expWarnings = Integer.parseInt(e[2]);
        AtomicInteger crashedWorkers = new AtomicInteger();
        Thread.setDefaultUncaughtExceptionHandler((t, ex) -> crashedWorkers.incrementAndGet());
        ManifestFiles.READERS_OPENED.set(0);
        ManifestFiles.READERS_CLOSED.set(0);
        int wrong = 0, crashedRuns = 0, shown = 0;
        for (int i = 0; i < runs; i++) {
            int before = crashedWorkers.get();
            BatchTally job = new BatchTally();
            long grand = job.tally(threads);
            boolean crashed = crashedWorkers.get() > before;
            boolean bad = grand != expGrand || job.overweightContainers.get() != expScalar || job.warnings.size() != expWarnings;
            if (crashed) crashedRuns++;
            if (bad) wrong++;
            if ((crashed || bad) && shown++ < 10) {
                System.out.println("run " + i + ": grand " + grand + " (expected " + expGrand + "), overweight containers "
                        + job.overweightContainers.get() + " (expected " + expScalar + "), overweight flags " + job.warnings.size()
                        + " (expected " + expWarnings + ")" + (crashed ? ", a worker thread crashed" : ""));
            }
        }
        System.out.println("--- " + runs + " runs on " + threads + " threads: " + wrong + " wrong, "
                + crashedRuns + " with a crashed worker, " + (runs - wrong) + " correct");
        System.out.println("--- log readers opened: " + ManifestFiles.READERS_OPENED.get()
                + ", closed: " + ManifestFiles.READERS_CLOSED.get());
    }
}