package com.asagistudio.caac.network.routing;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;

/** Sends traffic for {@code destination} to the router at {@code nextHop}. */
public record StaticRoute(Ipv4Subnet destination, Ipv4Address nextHop) {}
