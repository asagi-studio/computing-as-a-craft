package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.KindOrder;
import com.asagistudio.caac.menu.StorageLayout;
import com.asagistudio.caac.network.payload.StorageClick;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * What the Simple Storage and Simple Liquid Storage screens share: a search field and Sort on the row under the title,
 * how full it is ("5,513 / 6,912") right-aligned at the grid's edge, a bar as wide as the grid, then the 9 x 6 grid of
 * kinds with how much of each in half-size digits at the bottom right, and the player's inventory. Search keeps the
 * kinds whose name holds what is typed, any case. Sort switches between most first and by name; the button says only
 * what it does, and hovering it tells the order now and the order a click gives (the tip stands above the button so
 * it hides neither the figures nor the bar). Hovering the bar tells the exact figures and the kinds.
 */
abstract class KindGridScreen<M extends AppMenu> extends AppScreen<M> {
    /** Whether the kinds are shown by name rather than most first; kept while the game runs. */
    private static boolean byName;
    private EditBox search;
    private String typed = "";
    /** What each grid slot showed when it was last drawn, as a click names it: a click goes to the kind the player saw
     *  there, even if the kinds came again from the server between the drawing and the click. */
    private final List<ItemStack> drawnItems = new ArrayList<>();
    private final List<FluidStack> drawnLiquids = new ArrayList<>();

    KindGridScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title, StorageLayout.HEIGHT);
        inventoryLabelX = StorageLayout.SEARCH_X;
        inventoryLabelY = StorageLayout.INVENTORY_LABEL_Y;
    }

    /** How many kinds are held. */
    abstract int kinds();
    /** The kind's name, as it is shown and searched. */
    abstract String name(int kind);
    /** How much of the kind is held, for sorting most first. */
    abstract long amount(int kind);
    /** How full it is, from 0 to 1. */
    abstract double fullness();
    /** Whether nothing more goes in. */
    abstract boolean full();
    /** "5,513 / 6,912", right-aligned at the grid's edge. */
    abstract String capacityText();
    /** What hovering the bar tells: the exact figures, and the kinds held out of the most. */
    abstract List<Component> barTooltip();
    /** Draws the kind's slot contents at item position {@code x, y} (label coordinates). */
    abstract void drawKind(GuiGraphicsExtractor g, int kind, int x, int y);
    /** The half-size figure at the slot's bottom right, or empty for none. */
    abstract String countText(int kind);
    /** What hovering the kind tells: its name and exactly how much. */
    abstract List<Component> kindTooltip(int kind);
    /** What hovering the grid with something in the cursor tells, or nothing: why it does not go in. */
    List<Component> carriedNote() { return List.of(); }
    /** The kind a click names, as {@link StorageClick} sends it. */
    abstract ItemStack clickItem(int kind);
    abstract FluidStack clickLiquid(int kind);

    @Override protected void init() {
        super.init();
        search = new EditBox(font, leftPos + StorageLayout.SEARCH_X, topPos + StorageLayout.SEARCH_Y,
                StorageLayout.SEARCH_W, StorageLayout.SEARCH_H, Component.translatable("caac.storage.search"));
        search.setHint(Component.translatable("caac.storage.search"));
        search.setMaxLength(50);
        search.setValue(typed);
        search.setResponder(value -> typed = value);
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.translatable("caac.storage.sort"), button -> byName = !byName)
                .bounds(leftPos + StorageLayout.SORT_X, topPos + StorageLayout.SORT_Y, StorageLayout.SORT_W, StorageLayout.SORT_H).build());
    }

    /** The kinds to show, in order: those whose name holds the search, most first or by name. */
    List<Integer> shown() {
        var names = new ArrayList<String>(kinds());
        var amounts = new ArrayList<Long>(kinds());
        for (int kind = 0; kind < kinds(); kind++) {
            names.add(name(kind));
            amounts.add(amount(kind));
        }
        return KindOrder.shown(names, amounts, typed, byName);
    }

    @Override void decorate(GuiGraphicsExtractor g) {
        for (int slot = 0; slot < StorageLayout.COLUMNS * StorageLayout.ROWS; slot++)
            CaacGui.slot(g, leftPos + StorageLayout.GRID_X + slot % StorageLayout.COLUMNS * 18, topPos + StorageLayout.GRID_Y + slot / StorageLayout.COLUMNS * 18);
        int x0 = leftPos + StorageLayout.BAR_X0, x1 = leftPos + StorageLayout.BAR_X1, y0 = topPos + StorageLayout.BAR_Y0, y1 = topPos + StorageLayout.BAR_Y1;
        g.fill(x0, y0, x1, y1, CaacGui.SLOT_DARK);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, CaacGui.LIST);
        int filled = (int) Math.round((x1 - x0 - 2) * Math.min(1, Math.max(0, fullness())));
        if (filled > 0) g.fill(x0 + 1, y0 + 1, x0 + 1 + filled, y1 - 1, full() ? CaacGui.LAMP_OFF : CaacGui.LAMP_ON);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        var mouse = mouse(x, y);
        heading(g, mouse);
        var capacity = Component.literal(capacityText());
        g.text(font, capacity, StorageLayout.GRID_RIGHT - font.width(capacity), StorageLayout.CAPACITY_Y,
                full() ? CaacGui.LAMP_OFF_TEXT : CaacGui.MUTED, false);
        var shown = shown();
        drawnItems.clear();
        drawnLiquids.clear();
        for (int slot = 0; slot < shown.size() && slot < StorageLayout.COLUMNS * StorageLayout.ROWS; slot++) {
            int kind = shown.get(slot);
            drawnItems.add(clickItem(kind));
            drawnLiquids.add(clickLiquid(kind));
            int sx = StorageLayout.GRID_X + slot % StorageLayout.COLUMNS * 18, sy = StorageLayout.GRID_Y + slot / StorageLayout.COLUMNS * 18;
            drawKind(g, kind, sx, sy);
            var count = countText(kind);
            if (!count.isEmpty()) {
                // Half-size digits, as AE2 draws them, so "3000" fits in the slot; the hover tells the exact figure.
                g.pose().pushMatrix();
                g.pose().translate(sx + 16, sy + 16);
                g.pose().scale(0.5f, 0.5f);
                g.text(font, Component.literal(count), -font.width(count), -8, 0xFFFFFFFF, true);
                g.pose().popMatrix();
            }
        }
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);

        int slot = StorageLayout.slotAt(x - leftPos, y - topPos);
        if (slot >= 0) {
            int sx = StorageLayout.GRID_X + slot % StorageLayout.COLUMNS * 18, sy = StorageLayout.GRID_Y + slot / StorageLayout.COLUMNS * 18;
            g.fill(sx, sy, sx + 16, sy + 16, 0x80FFFFFF);
            int kind = slot < shown.size() ? shown.get(slot) : -1;
            var note = menu.getCarried().isEmpty() ? List.<Component>of() : carriedNote();
            if (!note.isEmpty()) {
                g.setComponentTooltipForNextFrame(font, note, x, y);
            } else if (kind >= 0) {
                g.setComponentTooltipForNextFrame(font, kindTooltip(kind), x, y);
            }
        } else if (mouse.over(StorageLayout.BAR_X0, StorageLayout.BAR_Y0 - 1, StorageLayout.BAR_X1 - StorageLayout.BAR_X0, StorageLayout.BAR_Y1 - StorageLayout.BAR_Y0 + 2)
                || mouse.over(StorageLayout.GRID_RIGHT - font.width(capacity), StorageLayout.CAPACITY_Y - 1, font.width(capacity), 10)) {
            g.setComponentTooltipForNextFrame(font, barTooltip(), x, y);
        } else if (mouse.over(StorageLayout.SORT_X, StorageLayout.SORT_Y, StorageLayout.SORT_W, StorageLayout.SORT_H)) {
            var now = Component.translatable(byName ? "caac.storage.sort.by_name" : "caac.storage.sort.most");
            var next = Component.translatable(byName ? "caac.storage.sort.most" : "caac.storage.sort.by_name");
            List<Component> tip = List.of(Component.translatable("caac.storage.sort.now", now),
                    Component.translatable("caac.storage.sort.click", next).withStyle(ChatFormatting.GRAY));
            // Above the button: a tooltip is drawn 12 to the right of and 12 above where it is asked for, and two
            // lines stand about 24 tall with their frame. When the screen is too low for that (a GUI 240 tall puts
            // the panel at the top edge, and a tooltip is not pushed back down), it stands to the left of the
            // button, over the search field, so it still hides neither the figures nor the bar.
            int tipX = leftPos + StorageLayout.SORT_X - 12, tipY = topPos + StorageLayout.SORT_Y - 28;
            if (tipY < 2) {
                int width = 0;
                for (var line : tip) width = Math.max(width, font.width(line));
                tipX = Math.max(0, leftPos + StorageLayout.SORT_X - 6 - width - 12);
                tipY = topPos + StorageLayout.SORT_Y + 2;
            }
            g.setComponentTooltipForNextFrame(font, tip, tipX, tipY + 12);
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int slot = StorageLayout.slotAt(event.x() - leftPos, event.y() - topPos);
        if (slot >= 0 && (event.button() == 0 || event.button() == 1)) {
            boolean onKind = slot < drawnItems.size();
            var cursor = menu.getCarried();
            if (onKind || !cursor.isEmpty()) {
                ClientPacketDistributor.sendToServer(new StorageClick(menu.containerId, event.button(), event.hasShiftDown(), cursor.copy(),
                        onKind ? drawnItems.get(slot) : ItemStack.EMPTY, onKind ? drawnLiquids.get(slot) : FluidStack.EMPTY));
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return CaacGui.typing(getFocused(), event) || super.keyPressed(event);
    }
}
