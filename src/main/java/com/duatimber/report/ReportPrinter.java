package com.duatimber.report;

import com.duatimber.tally.TallyResult;

import java.io.PrintStream;

// Turns the answer from one tally run into the text the clerks read.
// It only prints. It never counts anything, so changing the report cannot change the totals.
public final class ReportPrinter {

    private ReportPrinter() {}

    public static void print(TallyResult result, PrintStream out) {
        out.println(result.vesselCount() + " vessels loaded, " + result.grandTotalKg() + " kg in total.");
        out.println(result.overweightContainers() + " containers over their legal limit, for example:");
        result.warnings().stream().limit(5).forEach(w -> out.println("  " + w));
        if (!result.rejectedLines().isEmpty()) {
            out.println(result.rejectedLines().size() + " lines could not be read and were NOT counted, for example:");
            result.rejectedLines().stream().limit(5).forEach(l -> out.println("  " + l));
        }
    }
}