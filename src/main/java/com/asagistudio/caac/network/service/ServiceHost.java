package com.asagistudio.caac.network.service;

import com.asagistudio.caac.network.transfer.DataReceiver;
import java.util.Optional;

/** A device whose application ports each run at most one {@link Service}. */
public interface ServiceHost {
    int servicePorts();

    Optional<Service> service(int port);

    default boolean runs(Service service) {
        for (int port = 0; port < servicePorts(); port++) {
            if (service(port).orElse(null) == service) return true;
        }
        return false;
    }

    /** What takes items sent to {@code port}, when the application there takes items at all. */
    default Optional<DataReceiver> receiver(int port) { return Optional.empty(); }

    /** The load balancer on {@code port}, when one runs there. */
    default Optional<com.asagistudio.caac.network.balance.Balancer> balancer(int port) { return Optional.empty(); }
}
