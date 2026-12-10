package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.StorageMenu;
import com.asagistudio.caac.network.payload.StorageSync;
import com.asagistudio.caac.network.transfer.StorageCount;
import com.asagistudio.caac.network.transfer.TransferSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * A Simple Storage, opened from a terminal: every kind it holds in one slot with how many of it, found by search and
 * sorted most first or by name; "5,513 / 6,912" and a bar for how full it is (orange when full); and the player's
 * inventory.
 */
final class TerminalStorageScreen extends KindGridScreen<StorageMenu> {
    TerminalStorageScreen(StorageMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    private StorageSync.Entry entry(int kind) { return menu.shown().get(kind); }
    static String number(long n) { return String.format(Locale.US, "%,d", n); }

    @Override int kinds() { return menu.shown().size(); }
    @Override String name(int kind) { return entry(kind).kind().getHoverName().getString(); }
    @Override long amount(int kind) { return entry(kind).count(); }
    @Override double fullness() { return menu.total() / (double) TransferSettings.STORAGE_CAPACITY; }
    @Override boolean full() { return menu.total() >= TransferSettings.STORAGE_CAPACITY; }
    @Override String capacityText() { return number(menu.total()) + " / " + number(TransferSettings.STORAGE_CAPACITY); }
    @Override List<Component> barTooltip() {
        return List.of(Component.translatable("caac.storage.items", number(menu.total()), number(TransferSettings.STORAGE_CAPACITY)),
                Component.translatable("caac.storage.kinds", Integer.toString(kinds()), Integer.toString(TransferSettings.STORAGE_KINDS))
                        .withStyle(kinds() >= TransferSettings.STORAGE_KINDS ? ChatFormatting.GOLD : ChatFormatting.GRAY));
    }
    @Override void drawKind(GuiGraphicsExtractor g, int kind, int x, int y) {
        var stack = entry(kind).kind();
        g.item(stack, x, y);
        // The stack is one item: this draws a durability bar, never a count.
        g.itemDecorations(font, stack, x, y);
    }
    @Override String countText(int kind) {
        int count = entry(kind).count();
        return count > 1 ? StorageCount.items(count) : "";
    }
    @Override List<Component> kindTooltip(int kind) {
        var lines = new ArrayList<>(getTooltipFromContainerItem(entry(kind).kind()));
        lines.add(Component.translatable("caac.storage.count", number(entry(kind).count())).withStyle(ChatFormatting.GRAY));
        return lines;
    }
    @Override List<Component> carriedNote() {
        if (full()) return List.of(Component.translatable("caac.storage.full", number(menu.total()), number(TransferSettings.STORAGE_CAPACITY))
                .withStyle(ChatFormatting.GOLD), Component.translatable("caac.storage.nothing_in").withStyle(ChatFormatting.GRAY));
        var carried = menu.getCarried();
        boolean held = menu.shown().stream().anyMatch(entry -> ItemStack.isSameItemSameComponents(entry.kind(), carried));
        if (!held && kinds() >= TransferSettings.STORAGE_KINDS)
            return List.of(Component.translatable("caac.storage.kinds_full", Integer.toString(kinds()), Integer.toString(TransferSettings.STORAGE_KINDS))
                    .withStyle(ChatFormatting.GOLD), Component.translatable("caac.storage.held_kinds_only").withStyle(ChatFormatting.GRAY));
        return List.of();
    }
    @Override ItemStack clickItem(int kind) { return entry(kind).kind(); }
    @Override FluidStack clickLiquid(int kind) { return FluidStack.EMPTY; }
}
