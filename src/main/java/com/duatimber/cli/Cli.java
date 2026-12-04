package com.duatimber.cli;

import com.duatimber.report.ReportPrinter;
import com.duatimber.tally.ManifestTally;
import com.duatimber.tools.DataGenerator;
import com.duatimber.tools.StressHarness;

// Reads the command typed on the command line and runs the matching part of the program.
//   (nothing) or "run"   run the tally once and print the report
//   stress [runs] [threads]   run it many times and compare each result with the known answer
//   generate   rewrite the sample data and the expected answer
public final class Cli {

    private static final int DEFAULT_THREADS = 8;

    private Cli() {}

    public static void main(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "run";
        switch (cmd) {
            case "generate" -> DataGenerator.generate();
            case "stress" -> StressHarness.run(args.length > 1 ? Integer.parseInt(args[1]) : 200,
                    args.length > 2 ? Integer.parseInt(args[2]) : 16);
            default -> ReportPrinter.print(new ManifestTally().run(DEFAULT_THREADS), System.out);
        }
    }
}