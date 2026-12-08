package com.asagistudio.caac.block.transport;

import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.transfer.Endpoint;
import net.minecraft.server.level.ServerPlayer;

/** A Simple Item or Liquid Importer: it sends what it takes in to one destination, an address or a name and a port. */
public interface Importer {
    /** Where the data goes. */
    Endpoint target();
    /** Sets where the data goes: an address, or a name looked up each time data moves. */
    void setTarget(ServerPlayer player, Destination destination, int port);
}
