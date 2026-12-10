package com.asagistudio.caac.item.application;

import com.asagistudio.caac.network.service.Service;
import net.minecraft.world.item.Item;

/** Runs a Simple Storage (54 kinds, 6,912 items in all, counted by kind), kept by the PC, on its application port. */
public final class SimpleStorageCard extends Item implements ApplicationCard {
    public SimpleStorageCard(Properties properties) { super(properties); }
    @Override public Service service() { return Service.STORAGE; }
}
