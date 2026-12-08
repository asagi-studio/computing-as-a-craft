package com.asagistudio.caac.network.transfer;

/**
 * What an item mover is doing, as its screen shows it ({@code caac.transfer.status.<name>}). Importers, exporters,
 * transporters and consumers share these words, so a player reads the same reason everywhere.
 */
public enum TransferStatus {
    /** No destination (or source) has been set. */
    NO_TARGET(false),
    /** The mover itself has no power: its LAN's router is stopped or missing. */
    NO_POWER(false),
    /** Nothing to move right now. */
    IDLE(true),
    /** Items are on their way. */
    SENDING(true),
    /** The receiver keeps data and has no room: the items stay where they are. */
    FULL(false),
    /** No route to the destination: the items stay. */
    UNREACHABLE(false),
    /** The destination's network has no power: the items stay. */
    NETWORK_DOWN(false),
    /** No application card on the destination port. */
    NO_APP(false),
    /** The application at the destination does not take items (DHCP, a transporter...). */
    NOT_RECEIVER(false),
    /** The source of a transporter is not a Simple Storage. */
    NOT_STORAGE(false),
    /** The source of a consumer is not a Simple CraftMQ. */
    NOT_QUEUE(false),
    /** Another consumer already reads that CraftMQ. */
    CLAIMED(false),
    /** A transporter set to send only its filter's items, with an empty filter: nothing moves. */
    FILTER_EMPTY(false),
    /** A transporter set to 0 items a second. */
    STOPPED(false),
    /** An exporter has no block to put items into on its back. */
    NO_BLOCK(false),
    /** The block an exporter puts into is full. */
    BLOCKED(false),
    /** The destination is a name that the LAN's DHCP server does not know: the items stay. */
    NAME_NOT_FOUND(false),
    /** The destination is a name, and the LAN cannot look names up (no DHCP server, two of them...): the items stay. */
    NAME_UNRESOLVED(false),
    /** A load balancer reaches itself again through the balancers behind it: that row is passed over. */
    LOOP(false),
    /** Load balancers stand behind one another deeper than {@link com.asagistudio.caac.network.balance.Trail#MAX_DEPTH}. */
    TOO_DEEP(false),
    /** The receiver takes no items (a Simple Liquid Storage, a Liquid Exporter): the items stay with the sender. */
    NO_ITEMS(false),
    /** The receiver takes no liquid (a Simple Storage, an Item Exporter, a generator): the liquid stays with the sender. */
    NO_LIQUIDS(false);

    private final boolean fine;
    TransferStatus(boolean fine) { this.fine = fine; }
    /** Whether the lamp is green. */
    public boolean fine() { return fine; }

    public static TransferStatus byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : IDLE;
    }

    /** The status that stands for a {@code caac.*} error from finding a destination. */
    public static TransferStatus ofLocateError(String error) {
        return switch (error) {
            case "no_card", "invalid_port" -> NO_APP;
            case "router_stopped", "no_router_power" -> NETWORK_DOWN;
            case "not_receiver" -> NOT_RECEIVER;
            case "name.not_found" -> NAME_NOT_FOUND;
            case "no_target" -> NO_TARGET;
            default -> error.startsWith("name.") ? NAME_UNRESOLVED : UNREACHABLE;
        };
    }
}
