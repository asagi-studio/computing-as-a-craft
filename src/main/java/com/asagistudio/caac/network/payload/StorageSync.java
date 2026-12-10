package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.menu.StorageMenu;
import com.asagistudio.caac.network.transfer.TransferSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** What a Simple Storage holds, kind by kind, sent to the terminal screen open on it whenever it changes. */
public record StorageSync(int menu, List<Entry> kinds) implements CustomPacketPayload {
    /** One kind (a stack of one) and how many of it are held. */
    public record Entry(ItemStack kind, int count) {}

    static final Type<StorageSync> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "storage"));
    static final StreamCodec<RegistryFriendlyByteBuf, StorageSync> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeVarInt(value.kinds.size());
        for (var entry : value.kinds) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, entry.kind);
            buf.writeVarInt(entry.count);
        }
    }, buf -> {
        int menu = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > TransferSettings.STORAGE_KINDS) throw new io.netty.handler.codec.DecoderException("Too many kinds: " + count);
        var kinds = new ArrayList<Entry>();
        for (int i = 0; i < count; i++) kinds.add(new Entry(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarInt()));
        return new StorageSync(menu, kinds);
    });
    @Override public Type<StorageSync> type() { return TYPE; }

    public static void send(ServerPlayer player, int menu, List<Entry> kinds) {
        if (player.connection != null) PacketDistributor.sendToPlayer(player, new StorageSync(menu, kinds));
    }

    /** On the client: hands the kinds to the storage screen still open as {@link #menu}. */
    public void apply(Player player) {
        if (player.containerMenu instanceof StorageMenu open && open.containerId == menu) open.synced(kinds);
    }
}
