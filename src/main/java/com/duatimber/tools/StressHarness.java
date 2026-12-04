package com.duatimber.tools;

import com.duatimber.io.ManifestFiles;
import com.duatimber.tally.ManifestTally;
import com.duatimber.tally.TallyResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

// Runs the tally many times and compares every result with the known correct answer.
// It also counts crashed worker threads and the log readers opened and closed.
public final class StressHarness {

    private StressHarness() {}

    public static void run(int runs, int threads) throws Exception {
        Path expectedFile = ManifestFiles.DATA.resolve("EXPECTED.txt");
        if (!Files.exists(expectedFile)) {
            System.err.println("Cannot find " + expectedFile + ". Create it first with: java -cp target/classes BatchTally generate");
            return;
        }
        String[] e = Files.readString(expectedFile).trim().split(",");
        long expGrand = Long.parseLong(e[0]), expOverweight = Long.parseLong(e[1]);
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
            boolean bad = grand != expGrand || result.overweightContainers() != expOverweight || result.warnings().size() != expWarnings;
            if (crashed) crashedRuns++;
            if (bad) wrong++;
            if ((crashed || bad) && shown++ < 10) {
                System.out.println("run " + i + ": grand " + grand + " (expected " + expGrand + "), overweight containers "
                        + result.overweightContainers() + " (expected " + expOverweight + "), overweight flags " + result.warnings().size()
                        + " (expected " + expWarnings + ")" + (crashed ? ", a worker thread crashed" : ""));
            }
        }
        System.out.println("--- " + runs + " runs on " + threads + " threads: " + wrong + " wrong, "
                + crashedRuns + " with a crashed worker, " + (runs - wrong) + " correct");
        System.out.println("--- log readers opened: " + ManifestFiles.READERS_OPENED.get()
                + ", closed: " + ManifestFiles.READERS_CLOSED.get());
    }
}