package com.asagistudio.caac.block;

import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.*;
import com.asagistudio.caac.menu.DeviceMenu;
import net.minecraft.world.Container;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.nic.AddressAssignment;
import com.asagistudio.caac.network.topology.CableKind;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

public abstract class NetworkDeviceEntity extends BlockEntity {
    /** A host's one address, whatever face its cables touch. */
    private Ipv4Address address;

    protected NetworkDeviceEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }
    /**
     * Simple devices hold one address whatever face their cables touch, and every cabled face joins one LAN.
     * Only a device with more than one NIC (the Basic Router: one for LAN cable, one for fiber) answers false.
     */
    public boolean singleAddress() { return true; }
    /**
     * Whether power may move to or from this device now: it is still the block entity at its place, and its chunk is
     * loaded. A chunk waiting to unload may keep the entity a little longer, but nothing marks it for saving any more,
     * so power moved then would be lost on one side or made on the other.
     */
    public boolean live() {
        return !isRemoved() && level != null && level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition) == this;
    }
    /**
     * The face that stands for the NIC reached through {@code face}: the first cabled face of the same NIC, so every
     * face of one NIC names it the same way. A single-address device has one NIC on every face; a Basic Router has
     * one per cable kind. A face without a cable answers itself.
     */
    public Direction nic(Direction face) {
        if (!connected(face)) {
            if (!singleAddress()) return face;
            for (Direction side : Direction.values()) if (connected(side)) return side;
            return face;
        }
        var kind = cableKind(face);
        for (Direction side : Direction.values()) if (connected(side) && (singleAddress() || cableKind(side) == kind)) return side;
        return face;
    }
    /** The first face cabled with {@code kind}, or empty when that NIC has no cable. */
    public Optional<Direction> cabledFace(CableKind kind) {
        for (Direction side : Direction.values()) if (connected(side) && cableKind(side) == kind) return Optional.of(side);
        return Optional.empty();
    }
    /** Whether any face has a cable. */
    public boolean cabled() {
        for (Direction side : Direction.values()) if (connected(side)) return true;
        return false;
    }
    public Optional<Ipv4Address> address(Direction face) { return Optional.ofNullable(address); }
    /**
     * The address this device holds on {@code lan}, which it is attached to through {@code face}. Most devices hold
     * their address on every LAN they touch; a generator only on the LAN whose router subnet takes it.
     */
    public Optional<Ipv4Address> addressOn(Direction face, CableNetwork lan) { return address(face); }
    /** The face whose LAN the settings screen describes. */
    public Direction summaryFace() { return Direction.NORTH; }
    /** What the device's settings screen is: 0 a host, 1 a Simple Router, 2 a Basic Router, 3 a generator. */
    public int menuKind() { return 0; }

    /** Whether the device is a host on its LANs: everything but a Simple Battery, which only passes power. */
    public boolean networkHost() { return true; }

    /** What the device draws from its LAN's router each tick, in FE. Routers and generators draw nothing here. */
    public int powerUse() { return 0; }
    /** Each device looks at its LAN once every {@link PowerSettings#WINDOW} ticks, spread over the window by position. */
    protected boolean onPowerBeat() {
        return level.getGameTime() % PowerSettings.WINDOW == Math.floorMod(getBlockPos().hashCode(), PowerSettings.WINDOW);
    }
    /**
     * The running routers that power this device, by position, with when each last said so. A router tells every
     * device on its LAN once a {@link PowerSettings#WINDOW} from the scan it makes anyway, so a device never scans
     * its LAN itself. A router that stops says so at once and is dropped then; one that falls silent (broken, or its
     * cable cut) is dropped after {@link #POWER_GRACE}.
     */
    private final Map<BlockPos, Long> poweredBy = new HashMap<>();
    /** Until when a device that was saved lit stays lit without a word from a router: what the save showed. */
    private long loadedUntil = Long.MIN_VALUE / 2;
    private boolean heard;
    /** How long a router's word lasts: two windows, so one late notice is no flicker. */
    static final int POWER_GRACE = PowerSettings.WINDOW * 2 + 1;

    /** The router at {@code router} on this device's LAN tells whether it runs. Any running router powers it. */
    public void powerNotice(BlockPos router, boolean running) {
        if (level == null || powerUse() <= 0) return;
        // A router may speak before the device's first tick (its chunk just loaded): the save still counts until then.
        noteLoaded();
        if (running) poweredBy.put(router.immutable(), level.getGameTime());
        else if (poweredBy.remove(router) != null) {
            // A router it knew has stopped: from now on only the routers it has heard from count, not the save.
            loadedUntil = Long.MIN_VALUE / 2;
        }
        setLit(powered());
    }
    private boolean powered() {
        long now = level.getGameTime();
        poweredBy.values().removeIf(at -> now - at > POWER_GRACE);
        return !poweredBy.isEmpty() || now <= loadedUntil;
    }
    /** Runs on the server every tick. A device that uses power lights up while a router on its LAN says it runs. */
    public void serverTick() {
        if (!sidesChecked) {
            sidesChecked = true;
            checkCableSides();
        }
        if (powerUse() <= 0) return;
        noteLoaded();
        if (onPowerBeat()) setLit(powered());
    }
    /** Just loaded: keep what the save shows until the routers have had a window to speak. Once, at the first tick or word. */
    private void noteLoaded() {
        if (heard) return;
        heard = true;
        if (getBlockState().hasProperty(NetworkDeviceBlock.LIT) && getBlockState().getValue(NetworkDeviceBlock.LIT))
            loadedUntil = level.getGameTime() + POWER_GRACE;
    }
    private boolean sidesChecked;
    /**
     * Once after loading: a small device draws the cables beside it again, as it does when placed, since a block saved
     * before it kept its cable faces (or whose neighbours changed while unloaded) does not get a neighbour update.
     */
    public void checkCableSides() {
        var state = getBlockState();
        var checked = CableSides.loaded(state, level, getBlockPos());
        if (checked != state) level.setBlock(getBlockPos(), checked, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }
    /** Shows the device on (lamps lit, a faint glow) or off. */
    public void setLit(boolean on) {
        var state = getBlockState();
        if (level == null || !state.hasProperty(NetworkDeviceBlock.LIT) || state.getValue(NetworkDeviceBlock.LIT) == on) return;
        level.setBlock(getBlockPos(), state.setValue(NetworkDeviceBlock.LIT, on), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }
    /** Whether a cable this device plugs into touches {@code face}: a LAN cable, or fiber for a Basic Router. */
    public boolean connected(Direction face) {
        BlockPos adjacent = getBlockPos().relative(face);
        if (!level.hasChunkAt(adjacent)) return false;
        var state = level.getBlockState(adjacent);
        return state.is(ModBlocks.CABLE.get()) || acceptsFiber() && state.is(ModBlocks.FIBER_CABLE.get());
    }
    /** Whether fiber optic cable plugs into this device. Only Basic Routers take it. */
    public boolean acceptsFiber() { return false; }
    /** The kind of cable at {@code face}; a face without fiber counts as LAN. */
    public CableKind cableKind(Direction face) {
        BlockPos adjacent = getBlockPos().relative(face);
        return level != null && level.hasChunkAt(adjacent) && level.getBlockState(adjacent).is(ModBlocks.FIBER_CABLE.get())
                ? CableKind.FIBER : CableKind.LAN;
    }
    /**
     * The fixed face that names the NIC reached through {@code face}, for reports and settings: {@code DOWN} for a
     * single-address device, and the cable kind's {@link CableKind#key()} for a Basic Router.
     */
    public Direction nicKey(Direction face) { return Direction.DOWN; }
    Direction preferredFace(Direction initial) {
        if (connected(initial)) return initial;
        for (Direction face : Direction.values()) if (connected(face)) return face;
        return initial;
    }
    /**
     * What takes items sent to this device at {@code port}, for a device that keeps items of its own but runs no
     * applications (a generator's fuel). Devices with application ports answer through their applications instead.
     */
    public Optional<com.asagistudio.caac.network.transfer.DataReceiver> dataReceiver(int port) { return Optional.empty(); }
    /**
     * Whether the device only sends requests (an Item Importer pushes items on): a load balancer does not count it among
     * the destinations it shares items out to, even though it takes items into its buffer.
     */
    public boolean requester() { return false; }
    public Optional<Container> applicationCards() { return Optional.empty(); }
    public int savedApplicationPort() { return 0; }
    public String savedTarget() { return ""; }

    public void open(ServerPlayer player, Direction face) {
        openSettings(player, face);
    }

    protected final void openSettings(ServerPlayer player, Direction face) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new DeviceMenu(id, inv, this),
                getBlockState().getBlock().getName()), buf -> {
            buf.writeVarInt(applicationCards().map(Container::getContainerSize).orElse(0));
            buf.writeVarInt(menuKind());
            buf.writeEnum(face);
            buf.writeUtf(savedTarget());
            buf.writeVarInt(savedApplicationPort());
            buf.writeBlockPos(getBlockPos());
        });
    }

    /** Sets the device's address from a typed address, or from the LAN's DHCP server when none is given. */
    public AddressAssignment.Result assign(ServerPlayer player, Direction face, Optional<Ipv4Address> requested) {
        return applyAddress(player, AddressAssignment.decide(this, face, requested));
    }
    /** Takes the address {@code result} decided, or tells the player why not. */
    protected AddressAssignment.Result applyAddress(ServerPlayer player, AddressAssignment.Result result) {
        if (result.error() != null) {
            message(player, result.error());
            return result;
        }
        address = result.address();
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
        if (address != null) out.putString("ip", address.toString());
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        address = Ipv4Address.parse(in.getStringOr("ip", "")).orElse(null);
        // Older saves kept an address per face. The first one, in face order, becomes the device's address.
        for (Direction side : Direction.values()) {
            if (address != null) break;
            address = Ipv4Address.parse(in.getStringOr(side.getSerializedName(), "")).orElse(null);
        }
    }
}
