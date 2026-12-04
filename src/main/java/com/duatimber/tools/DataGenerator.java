package com.duatimber.tools;

import com.duatimber.io.ManifestFiles;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

// Writes the sample manifests and the known-correct answer (data/EXPECTED.txt) that the stress harness checks against.
// The expected answer is worked out here on its own, with the limits written out again, and does not use
// WeightRules. That is deliberate: a check that shared the program's own rules could not catch a mistake in them.
public final class DataGenerator {

    public static final int FILES = 150;
    public static final int RECORDS_PER_FILE = 60;

    private DataGenerator() {}

    public static void generate() throws IOException {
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
}