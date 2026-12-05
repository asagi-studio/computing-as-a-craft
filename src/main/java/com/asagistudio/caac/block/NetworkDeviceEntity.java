package com.asagistudio.caac.block;

import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import java.util.*;
import com.asagistudio.caac.menu.DeviceMenu;
import net.minecraft.world.Container;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.nic.AddressAssignment;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

public abstract class NetworkDeviceEntity extends BlockEntity {
    private final EnumMap<Direction, Ipv4Address> ports = new EnumMap<>(Direction.class);

    protected NetworkDeviceEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }
    public Optional<Ipv4Address> address(Direction face) { return Optional.ofNullable(ports.get(face)); }
    public boolean connected(Direction face) {
        BlockPos adjacent = getBlockPos().relative(face);
        return level.hasChunkAt(adjacent) && level.getBlockState(adjacent).is(ModBlocks.CABLE.get());
    }
    Direction preferredFace(Direction initial) {
        if (connected(initial)) return initial;
        for (Direction face : Direction.values()) if (connected(face)) return face;
        return initial;
    }
    public Optional<Container> applicationCards() { return Optional.empty(); }
    protected int savedApplicationPort() { return 0; }
    protected String savedTarget() { return ""; }

    public void open(ServerPlayer player, Direction face) {
        openSettings(player, face);
    }

    protected final void openSettings(ServerPlayer player, Direction face) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new DeviceMenu(id, inv, this),
                getBlockState().getBlock().getName()), buf -> {
            buf.writeVarInt(applicationCards().map(Container::getContainerSize).orElse(0));
            buf.writeVarInt(this instanceof BasicRouterBlockEntity ? 2 : this instanceof RouterBlockEntity ? 1 : 0);
            buf.writeEnum(face);
            buf.writeUtf(savedTarget());
            buf.writeVarInt(savedApplicationPort());
        });
    }

    /** Sets this face's address from a typed address, or from the LAN's DHCP server when none is given. */
    public AddressAssignment.Result assign(ServerPlayer player, Direction face, Optional<Ipv4Address> requested) {
        var result = AddressAssignment.decide(this, face, requested);
        if (result.error() != null) {
            message(player, result.error());
            return result;
        }
        ports.put(face, result.address());
        setChanged();
        if (result.dhcpServer() != null) {
            player.sendSystemMessage(Component.translatable("caac.dhcp_assigned",
                    result.address().toString(), result.dhcpServer().toString()));
        }
        return result;
    }
    public static void message(Player player, String key, Object... args) {
        var text = Arrays.stream(args).map(arg -> arg instanceof Component component ? component : String.valueOf(arg)).toArray();
        player.sendSystemMessage(Component.translatable("caac." + key, text));
    }
    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        ports.forEach((side, ip) -> out.putString(side.getSerializedName(), ip.toString()));
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        ports.clear();
        for (Direction side : Direction.values()) {
            Ipv4Address.parse(in.getStringOr(side.getSerializedName(), "")).ifPresent(ip -> ports.put(side, ip));
        }
    }
}
