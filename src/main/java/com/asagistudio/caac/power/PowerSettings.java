package com.asagistudio.caac.power;

/**
 * Every power figure in one place (FE is NeoForge's energy unit, per tick unless named otherwise). The values are
 * provisional and meant to be tuned.
 */
public final class PowerSettings {
    private PowerSettings() {}

    /** What a Simple Generator makes while it burns, and the most it hands to routers in one tick. */
    public static final int GENERATOR_RATE = 20;
    /** What one coal or charcoal makes in a Simple Generator. */
    public static final int FUEL_ENERGY = 32_000;
    /** How much a Simple Generator keeps; it stops burning while this is full. */
    public static final int GENERATOR_BUFFER = 10_000;

    public static final int SIMPLE_ROUTER_USE = 2;
    public static final int SIMPLE_ROUTER_BATTERY = 20_000;
    public static final int BASIC_ROUTER_USE = 4;
    public static final int BASIC_ROUTER_BATTERY = 50_000;
    public static final int PC_USE = 4;
    public static final int HIGH_SPEC_PC_USE = 8;
    public static final int TERMINAL_USE = 1;
    /** A Simple Item Importer or Exporter. */
    public static final int TRANSPORT_PLATE_USE = 1;

    /** What a Simple Battery holds. */
    public static final int BATTERY_CAPACITY = 400_000;
    /** The most a Simple Battery takes in, and the most it gives out, in one tick. */
    public static final int BATTERY_RATE = 40;

    /** A stopped router runs again once its battery holds this share of its capacity, in percent. */
    public static final int RESTART_PERCENT = 1;
    /** How many ticks a router averages what it receives over, and how often routers and devices look again at their LAN. */
    public static final int WINDOW = 20;
}
