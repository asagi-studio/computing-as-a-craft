package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.application.LiquidStorage;
import com.asagistudio.caac.menu.LiquidStorageMenu;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import com.asagistudio.caac.network.transfer.StorageCount;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * A Simple Liquid Storage, laid out like the Simple Storage: every liquid it holds in one slot filled with it and the
 * amount in B at the bottom right, found by search and sorted most first or by name; how full it is in B with a bar;
 * and the player's inventory. Clicking with a container pours in or draws out; hovering a liquid tells it in mB.
 */
final class LiquidStorageScreen extends KindGridScreen<LiquidStorageMenu> {
    LiquidStorageScreen(LiquidStorageMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    private FluidStack liquid(int kind) { return menu.shown().get(kind); }

    @Override int kinds() { return menu.shown().size(); }
    @Override String name(int kind) { return liquid(kind).getHoverName().getString(); }
    @Override long amount(int kind) { return liquid(kind).getAmount(); }
    @Override double fullness() { return menu.total() / (double) LiquidStorage.CAPACITY_MB; }
    @Override boolean full() { return menu.total() >= LiquidStorage.CAPACITY_MB; }
    @Override String capacityText() { return capacityText(menu.total()); }
    /** "349.9 / 3,456": see {@link LiquidUnits#storageTotal}; the bar's hover tells it in mB. */
    static String capacityText(long mB) { return LiquidUnits.storageTotal(mB, LiquidStorage.CAPACITY_MB); }
    @Override List<Component> barTooltip() {
        return List.of(Component.translatable("caac.liquid_storage.total_mb", LiquidUnits.milli(menu.total()), LiquidUnits.milli(LiquidStorage.CAPACITY_MB)),
                Component.translatable("caac.storage.kinds", Integer.toString(kinds()), Integer.toString(LiquidStorage.KINDS))
                        .withStyle(kinds() >= LiquidStorage.KINDS ? ChatFormatting.GOLD : ChatFormatting.GRAY));
    }
    @Override void drawKind(GuiGraphicsExtractor g, int kind, int x, int y) { LiquidRender.fill(g, liquid(kind).getFluid(), x, y, 16, 16); }
    @Override String countText(int kind) { return StorageCount.buckets(liquid(kind).getAmount()); }
    @Override List<Component> kindTooltip(int kind) {
        return List.of(liquid(kind).getHoverName(),
                Component.translatable("caac.liquid_storage.amount", LiquidUnits.milli(liquid(kind).getAmount())).withStyle(ChatFormatting.GRAY));
    }
    @Override List<Component> carriedNote() {
        // Only a container that would pour: an empty one still draws from a full storage, and its hover names the liquid.
        if (!full() || LiquidStorageMenu.held(menu.getCarried()).isEmpty()) return List.of();
        return List.of(Component.translatable("caac.liquid_storage.full", LiquidUnits.buckets(menu.total()), LiquidUnits.buckets(LiquidStorage.CAPACITY_MB))
                .withStyle(ChatFormatting.GOLD), Component.translatable("caac.storage.nothing_in").withStyle(ChatFormatting.GRAY));
    }
    @Override ItemStack clickItem(int kind) { return ItemStack.EMPTY; }
    @Override FluidStack clickLiquid(int kind) { return liquid(kind).copyWithAmount(1); }
}
