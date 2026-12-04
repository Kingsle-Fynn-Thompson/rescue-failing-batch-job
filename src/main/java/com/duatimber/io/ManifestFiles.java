package com.duatimber.io;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// Finds and opens the manifest files, and counts how many readers were opened and closed.
public class ManifestFiles {

    public static final Path DATA = Paths.get("data");

    // Counts every log reader opened and closed. The stress mode reports them.
    public static final AtomicInteger READERS_OPENED = new AtomicInteger();
    public static final AtomicInteger READERS_CLOSED = new AtomicInteger();

    public static BufferedReader openManifest(Path f) throws IOException {
        READERS_OPENED.incrementAndGet();
        return new BufferedReader(new FileReader(f.toFile())) {
            @Override public void close() throws IOException {
                READERS_CLOSED.incrementAndGet();
                super.close();
            }
        };
    }

    public static List<Path> listData() throws IOException {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(DATA, "*.log")) {
            for (Path p : ds) out.add(p);
        }
        out.sort(Comparator.naturalOrder());
        return out;
    }
}