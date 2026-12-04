package com.duatimber.io;

import com.duatimber.domain.Consignment;

// Turns one line of a manifest, such as "VESSEL_001,DUA001-01,EXPORT,24363", into a Consignment.
// If the line cannot be understood it throws a ManifestException saying why.
public final class ManifestParser {

    private ManifestParser() {}

    public static Consignment parse(String line) throws ManifestException {
        String[] fields = line.split(",");
        if (fields.length < 4) {
            throw new ManifestException("expected 4 fields but found " + fields.length);
        }
        long kg;
        try {
            kg = Long.parseLong(fields[3]);
        } catch (NumberFormatException e) {
            throw new ManifestException("weight is not a whole number");
        }
        return switch (fields[2]) {
            case "DOMESTIC" -> new Consignment.Domestic(fields[0], fields[1], kg);
            case "EXPORT" -> new Consignment.Export(fields[0], fields[1], kg);
            default -> throw new ManifestException("unknown consignment type " + fields[2]);
        };
    }
}