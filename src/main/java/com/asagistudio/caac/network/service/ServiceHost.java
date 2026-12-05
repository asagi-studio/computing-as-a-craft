package com.asagistudio.caac.network.service;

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
}
