package com.duatimber.io;

// Thrown when one line of a manifest cannot be turned into a consignment.
// The message says why, and it is what ends up in the "could not be read" part of the report.
public class ManifestException extends Exception {

    public ManifestException(String reason) {
        super(reason);
    }
}