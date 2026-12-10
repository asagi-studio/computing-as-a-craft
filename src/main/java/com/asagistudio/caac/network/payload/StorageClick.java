package com.asagistudio.caac.network.payload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * A click on the grid of a Simple Storage or a Simple Liquid Storage screen. The grid's slots are not the menu's: the
 * screen sorts and filters what it shows, so the click names the kind it was on ({@code item} or {@code liquid}, empty
 * off a kind), and the server decides what it does. {@code button} is 0 for a left click, 1 for a right click.
 */
public record StorageClick(int menu, int button, boolean shift, ItemStack item, FluidStack liquid) implements CustomPacketPayload {
    static final Type<StorageClick> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "storage_click"));
    static final StreamCodec<RegistryFriendlyByteBuf, StorageClick> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeVarInt(value.button);
        buf.writeBoolean(value.shift);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, value.item);
        FluidStack.OPTIONAL_STREAM_CODEC.encode(buf, value.liquid);
    }, buf -> new StorageClick(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
            ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), FluidStack.OPTIONAL_STREAM_CODEC.decode(buf)));
    @Override public Type<StorageClick> type() { return TYPE; }

    /** A menu whose screen sends these clicks. */
    public interface Target {
        /** On the server: {@code player} clicked the grid on {@code item} or {@code liquid} (both empty off a kind). */
        void storageClick(ServerPlayer player, int button, boolean shift, ItemStack item, FluidStack liquid);
    }

    public void apply(ServerPlayer player) {
        if (!player.isSpectator() && player.containerMenu instanceof Target target && player.containerMenu.containerId == menu
                && player.containerMenu.stillValid(player) && (button == 0 || button == 1)) {
            target.storageClick(player, button, shift, item, liquid);
            ((AbstractContainerMenu) target).broadcastChanges();
        }
    }
}
