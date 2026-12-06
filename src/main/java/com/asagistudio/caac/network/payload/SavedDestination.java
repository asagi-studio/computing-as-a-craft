package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.SavedField;
import com.asagistudio.caac.network.transfer.Endpoint;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * What the server saved for a destination field of an open screen ("from", "route0", "target"...), sent back after
 * a Set it accepted: the text as saved ("kiln1.local") and the port. The screen compares its fields with it.
 */
public record SavedDestination(int menu, String field, String text, int port) implements CustomPacketPayload {
    static final Type<SavedDestination> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "saved_destination"));
    private static final int MAX_FIELD = 8;
    static final StreamCodec<RegistryFriendlyByteBuf, SavedDestination> CODEC = StreamCodec.of(SavedDestination::write, SavedDestination::read);
    @Override public Type<SavedDestination> type() { return TYPE; }

    static void write(FriendlyByteBuf buf, SavedDestination value) {
        buf.writeVarInt(value.menu);
        buf.writeUtf(value.field, MAX_FIELD);
        buf.writeUtf(value.text, AppMenu.FIELD_MAX);
        buf.writeVarInt(value.port);
    }
    static SavedDestination read(FriendlyByteBuf buf) {
        return new SavedDestination(buf.readVarInt(), buf.readUtf(MAX_FIELD), buf.readUtf(AppMenu.FIELD_MAX), buf.readVarInt());
    }

    /** Tells {@code player}'s open screen {@code menu} what was saved for {@code field}. */
    public static void send(ServerPlayer player, int menu, String field, Endpoint saved) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new SavedDestination(menu, field, saved.text(), saved.port()));
    }

    /** On the client: hands the saved destination to the screen still open as {@link #menu}. */
    public void apply(Player player) {
        if (player.containerMenu.containerId == menu && player.containerMenu instanceof SavedField.Holder holder)
            holder.saved(field, Endpoint.parse(text, port));
    }
}
