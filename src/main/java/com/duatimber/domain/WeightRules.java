package com.duatimber.domain;

// The business rules about weight: each kind of consignment has its own legal limit.
public final class WeightRules {

    public static final long DOMESTIC_LIMIT_KG = 28000;
    public static final long EXPORT_LIMIT_KG = 26000;

    private WeightRules() {}   // nobody creates one of these: it is only a home for the rules

    public static long limitKg(Consignment c) {
        return switch (c) {
            case Consignment.Domestic d -> DOMESTIC_LIMIT_KG;
            case Consignment.Export e -> EXPORT_LIMIT_KG;
        };
    }

    // The text shown in a flag, for example "domestic limit 28000".
    public static String limitDescription(Consignment c) {
        return switch (c) {
            case Consignment.Domestic d -> "domestic limit " + DOMESTIC_LIMIT_KG;
            case Consignment.Export e -> "export limit " + EXPORT_LIMIT_KG;
        };
    }

    public static boolean isOverweight(Consignment c) {
        return c.kg() > limitKg(c);
    }

    public static String overweightMessage(Consignment c) {
        return "Overweight: " + c.containerId() + " on " + c.vessel() + ", " + c.kg()
                + " kg (" + limitDescription(c) + ")";
    }
}