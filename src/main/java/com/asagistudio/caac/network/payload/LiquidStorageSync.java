package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.application.LiquidStorage;
import com.asagistudio.caac.menu.LiquidStorageMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** What a Simple Liquid Storage holds, liquid by liquid, sent to the terminal screen open on it whenever it changes. */
public record LiquidStorageSync(int menu, List<FluidStack> slots) implements CustomPacketPayload {
    static final Type<LiquidStorageSync> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "liquid_storage"));
    static final StreamCodec<RegistryFriendlyByteBuf, LiquidStorageSync> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeVarInt(value.slots.size());
        for (var stack : value.slots) FluidStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
    }, buf -> {
        int menu = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > LiquidStorage.KINDS) throw new io.netty.handler.codec.DecoderException("Too many kinds: " + count);
        var slots = new ArrayList<FluidStack>();
        for (int i = 0; i < count; i++) slots.add(FluidStack.OPTIONAL_STREAM_CODEC.decode(buf));
        return new LiquidStorageSync(menu, slots);
    });
    @Override public Type<LiquidStorageSync> type() { return TYPE; }

    public static void send(ServerPlayer player, int menu, List<FluidStack> slots) {
        if (player.connection != null) PacketDistributor.sendToPlayer(player, new LiquidStorageSync(menu, slots));
    }

    /** On the client: hands the liquids to the liquid storage screen still open as {@link #menu}. */
    public void apply(Player player) {
        if (player.containerMenu instanceof LiquidStorageMenu open && open.containerId == menu) open.synced(slots);
    }
}
