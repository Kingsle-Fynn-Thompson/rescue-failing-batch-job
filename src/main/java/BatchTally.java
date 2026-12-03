import com.duatimber.io.ManifestFiles;
import com.duatimber.tally.ManifestTally;
import com.duatimber.tally.TallyResult;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

// Dua Timber Exporters: daily manifest tally.
// Reads the port's manifest files, one per vessel, totals the weight loaded on each
// vessel, and flags every container over its legal limit before the ship sails.
// Domestic and export consignments have different limits.
// Run "stress" to check the tally stays correct when the workers are busy.
public class BatchTally {

    static final int FILES = 150;
    static final int RECORDS_PER_FILE = 60;

    public static void main(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "run";
        switch (cmd) {
            case "generate" -> generate();
            case "stress" -> stress(args.length > 1 ? Integer.parseInt(args[1]) : 200,
                    args.length > 2 ? Integer.parseInt(args[2]) : 16);
            default -> runOnce();
        }
    }

    static void runOnce() throws Exception {
        TallyResult result = new ManifestTally().run(8);
        System.out.println(result.vesselCount() + " vessels loaded, " + result.grandTotalKg() + " kg in total.");
        System.out.println(result.overweightContainers() + " containers over their legal limit, for example:");
        result.warnings().stream().limit(5).forEach(w -> System.out.println("  " + w));
        if (!result.rejectedLines().isEmpty()) {
            System.out.println(result.rejectedLines().size() + " lines could not be read and were NOT counted, for example:");
            result.rejectedLines().stream().limit(5).forEach(l -> System.out.println("  " + l));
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
            TallyResult result = new ManifestTally().run(threads);
            long grand = result.grandTotalKg();
            boolean crashed = crashedWorkers.get() > before;
            boolean bad = grand != expGrand || result.overweightContainers() != expScalar || result.warnings().size() != expWarnings;
            if (crashed) crashedRuns++;
            if (bad) wrong++;
            if ((crashed || bad) && shown++ < 10) {
                System.out.println("run " + i + ": grand " + grand + " (expected " + expGrand + "), overweight containers "
                        + result.overweightContainers() + " (expected " + expScalar + "), overweight flags " + result.warnings().size()
                        + " (expected " + expWarnings + ")" + (crashed ? ", a worker thread crashed" : ""));
            }
        }
        System.out.println("--- " + runs + " runs on " + threads + " threads: " + wrong + " wrong, "
                + crashedRuns + " with a crashed worker, " + (runs - wrong) + " correct");
        System.out.println("--- log readers opened: " + ManifestFiles.READERS_OPENED.get()
                + ", closed: " + ManifestFiles.READERS_CLOSED.get());
    }
}