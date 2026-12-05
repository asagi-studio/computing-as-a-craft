package com.asagistudio.caac.menu;

/**
 * Where the slots of the device screens sit, shared by the menus (server and client) and the screens. Kept apart from
 * the menus so the layout can be checked without the game's registries.
 */
public final class SlotLayout {
    private SlotLayout() {}

    /** The width of every device and application screen (and of the route table and diagnostics). */
    public static final int SCREEN_WIDTH = 248;
    /** The player's inventory, centred: its first slot's item sits here (the frame starts one pixel left). */
    public static final int INVENTORY_X = (SCREEN_WIDTH - 9 * 18) / 2 + 1;
    /** The cards stand in rows on the left of their well, "Port n" and the application beside each, 23 pixels apart. */
    public static final int CARD_X = 12;

    public static int cardY(int cardSlots, int port) { return cardSlots == 1 ? 83 : 82 + port * 23; }
    /** Where the player's inventory starts: below the cards of a PC (one card) or High-Spec PC (three), or the terminal's destination. Routers have none. */
    public static int inventoryY(int cardSlots, int routerKind) {
        if (routerKind > 0) return 120;
        return cardSlots == 0 ? 142 : cardSlots == 1 ? 124 : 168;
    }
}
