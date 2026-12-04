package com.duatimber.domain;

// One container on a manifest.
// The interface is "sealed": the list of consignment kinds below is closed, and no other
// kind can exist unless it is added in this file. That lets the compiler check, everywhere
// the program decides what to do with a consignment, that every kind has been handled.
public sealed interface Consignment {

    String vessel();
    String containerId();
    long kg();

    record Domestic(String vessel, String containerId, long kg) implements Consignment {}

    record Export(String vessel, String containerId, long kg) implements Consignment {}
}