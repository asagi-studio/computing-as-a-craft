package com.asagistudio.caac.network.service;

/**
 * An application that listens on one application port of a host. Keep the order: saves and reports send the
 * ordinal, so new applications go at the end.
 */
public enum Service {
    STORAGE,
    DHCP,
    TRANSPORTER,
    CRAFTMQ,
    CONSUMER,
    /** An Item Exporter's port 0, where items arrive. It has no terminal screen. */
    EXPORTER,
    /** A Simple Load Balancer: shares out the requests made to its address among the destinations it names. */
    BALANCER,
    /** A Simple Liquid Storage: 54 slots, each one kind of liquid up to 64,000 mB, kept by the PC. */
    LIQUID_STORAGE,
    /** A Simple Liquid Exporter's port 0, where liquid arrives. It has no terminal screen. */
    LIQUID_EXPORTER
}
