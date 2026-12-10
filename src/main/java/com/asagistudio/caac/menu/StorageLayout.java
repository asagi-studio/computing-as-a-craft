package com.asagistudio.caac.menu;

/**
 * Where the parts of the Simple Storage and Simple Liquid Storage screens sit (both alike): the title row, then the
 * search field, Sort and how full it is, a bar as wide as the grid, the 9 x 6 grid, and the player's inventory.
 */
public final class StorageLayout {
    private StorageLayout() {}

    public static final int HEIGHT = 240;
    public static final int COLUMNS = 9, ROWS = 6;
    /** The grid's top left item position, above the player's inventory. */
    public static final int GRID_X = SlotLayout.INVENTORY_X, GRID_Y = 40;
    /** The right edge of the grid's slots, where the capacity figures end. */
    public static final int GRID_RIGHT = GRID_X + COLUMNS * 18 - 1;
    public static final int SEARCH_X = GRID_X - 1, SEARCH_Y = 18, SEARCH_W = 56, SEARCH_H = 12;
    public static final int SORT_X = SEARCH_X + 59, SORT_Y = 17, SORT_W = 30, SORT_H = 14;
    public static final int CAPACITY_Y = 20;
    /** The bar's frame: as wide as the grid's slots, between the row above and the grid. */
    public static final int BAR_X0 = GRID_X - 1, BAR_X1 = GRID_RIGHT, BAR_Y0 = 33, BAR_Y1 = 37;
    public static final int INVENTORY_LABEL_Y = 150, INVENTORY_Y = 161;

    /** The grid slot at {@code x, y} (screen-relative), or -1. */
    public static int slotAt(double x, double y) {
        double dx = x - GRID_X, dy = y - GRID_Y;
        if (dx < 0 || dy < 0) return -1;
        int column = (int) (dx / 18), row = (int) (dy / 18);
        if (column >= COLUMNS || row >= ROWS || dx - column * 18 >= 16 || dy - row * 18 >= 16) return -1;
        return row * COLUMNS + column;
    }
}
