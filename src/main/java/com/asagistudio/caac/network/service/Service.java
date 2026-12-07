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
    BALANCER
}
