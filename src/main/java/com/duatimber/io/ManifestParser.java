package com.duatimber.io;

import com.duatimber.domain.Consignment;

// Turns one line of a manifest, such as "VESSEL_001,DUA001-01,EXPORT,24363", into a Consignment.
// If the line cannot be understood it throws a ManifestException saying why.
public final class ManifestParser {

    private ManifestParser() {}

    public static Consignment parse(String line) throws ManifestException {
        String[] p = line.split(",");
        if (p.length < 4) {
            throw new ManifestException("expected 4 fields but found " + p.length);
        }
        long kg;
        try {
            kg = Long.parseLong(p[3]);
        } catch (NumberFormatException e) {
            throw new ManifestException("weight is not a whole number");
        }
        return switch (p[2]) {
            case "DOMESTIC" -> new Consignment.Domestic(p[0], p[1], kg);
            case "EXPORT" -> new Consignment.Export(p[0], p[1], kg);
            default -> throw new ManifestException("unknown consignment type " + p[2]);
        };
    }
}