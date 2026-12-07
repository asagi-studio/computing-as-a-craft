package com.asagistudio.caac.item.application;

import com.asagistudio.caac.network.service.Service;
import net.minecraft.world.item.Item;

/**
 * A Simple card whose application keeps its settings in the PC, per port: the Simple Data Transporter, the Simple
 * CraftMQ, the Simple Consumer and the Simple Load Balancer. The PC runs it; a terminal connected to its port opens its screen.
 */
public final class SimpleApplicationCard extends Item implements ApplicationCard {
    private final Service service;
    public SimpleApplicationCard(Properties properties, Service service) {
        super(properties);
        this.service = service;
    }
    @Override public Service service() { return service; }
}
