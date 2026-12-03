package com.duatimber.tally;

import java.util.List;

// The answer from one tally run. It is read-only: once a run has finished, nothing can change it.
public record TallyResult(
        long grandTotalKg,            // all weight loaded, across every vessel
        int vesselCount,              // how many vessels had at least one counted container
        long overweightContainers,    // containers over their legal limit
        List<String> warnings,        // one flag per overweight container
        List<String> rejectedLines) { // lines that could not be counted, with the reason
}