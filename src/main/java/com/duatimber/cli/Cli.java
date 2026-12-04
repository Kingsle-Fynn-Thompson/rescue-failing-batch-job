package com.duatimber.cli;

import com.duatimber.report.ReportPrinter;
import com.duatimber.tally.ManifestTally;
import com.duatimber.tools.DataGenerator;
import com.duatimber.tools.StressHarness;

// Reads the command typed on the command line and runs the matching part of the program.
//   (nothing) or "run"        run the tally once and print the report
//   stress [runs] [threads]   run it many times and compare each result with the known answer
//   generate                  rewrite the sample data and the expected answer
public final class Cli {

    private static final int DEFAULT_THREADS = 8;           // one normal run
    private static final int DEFAULT_STRESS_RUNS = 200;
    private static final int DEFAULT_STRESS_THREADS = 16;   // more workers than a normal run, to put the tally under pressure

    private Cli() {}

    public static void main(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "run";
        switch (cmd) {
            case "generate" -> DataGenerator.generate();
            case "stress" -> stress(args);
            default -> ReportPrinter.print(new ManifestTally().run(DEFAULT_THREADS), System.out);
        }
    }

    private static void stress(String[] args) throws Exception {
        int runs;
        int threads;
        try {
            runs = args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_STRESS_RUNS;
            threads = args.length > 2 ? Integer.parseInt(args[2]) : DEFAULT_STRESS_THREADS;
        } catch (NumberFormatException e) {
            printStressUsage();
            return;
        }
        if (runs < 1 || threads < 1) {
            printStressUsage();
            return;
        }
        StressHarness.run(runs, threads);
    }

    private static void printStressUsage() {
        System.err.println("Usage: stress [runs] [threads]   (both must be whole numbers of 1 or more)");
    }
}