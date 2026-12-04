package com.duatimber.tally;

import com.duatimber.domain.Consignment;
import com.duatimber.domain.WeightRules;
import com.duatimber.io.ManifestException;
import com.duatimber.io.ManifestFiles;
import com.duatimber.io.ManifestParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

// Reads every manifest with a pool of worker threads and totals the results.
public class ManifestTally {

    // Shared tallies. Each one is a thread-safe type, so many workers can update them at once.
    private final Map<String, Long> totals = new ConcurrentHashMap<>();   // kilograms loaded per vessel
    private final AtomicLong overweightContainers = new AtomicLong();     // containers over their legal limit
    private final Set<String> warnings = ConcurrentHashMap.newKeySet();   // one flag per overweight container
    private final Queue<String> rejectedLines = new ConcurrentLinkedQueue<>();   // lines that could not be counted

    public TallyResult run(int threads) throws Exception {
        totals.clear(); overweightContainers.set(0); warnings.clear(); rejectedLines.clear();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        for (Path f : ManifestFiles.listData()) pool.execute(() -> processFile(f));
        pool.shutdown();
        if (!pool.awaitTermination(1, TimeUnit.MINUTES)) {
            pool.shutdownNow();
            throw new IllegalStateException("Tally did not finish in time, so the totals would be incomplete");
        }
        long grand = 0;
        for (long v : totals.values()) grand += v;
        return new TallyResult(grand, totals.size(), overweightContainers.get(),
                List.copyOf(warnings), List.copyOf(rejectedLines));
    }

    // Read one log file and add its records to the shared tallies.
    // A line that cannot be counted is recorded, never silently dropped.
    private void processFile(Path f) {
        try (BufferedReader r = ManifestFiles.openManifest(f)) {
            String line;
            int lineNo = 0;
            while ((line = r.readLine()) != null) {
                lineNo++;
                try {
                    record(ManifestParser.parse(line));
                } catch (ManifestException e) {
                    rejectedLines.add(f.getFileName() + " line " + lineNo + ": " + e.getMessage() + " [" + line + "]");
                }
            }
        } catch (IOException e) {
            rejectedLines.add(f.getFileName() + ": file could not be read: " + e.getMessage());
        } catch (RuntimeException e) {
            rejectedLines.add(f.getFileName() + ": stopped early by an unexpected error: " + e);
        }
    }

    // Adds one consignment to the shared tallies.
    private void record(Consignment c) {
        totals.merge(c.vessel(), c.kg(), Long::sum);
        if (WeightRules.isOverweight(c)) {
            overweightContainers.incrementAndGet();
            warnings.add(WeightRules.overweightMessage(c));   // a set ignores a message it already holds
        }
    }
}