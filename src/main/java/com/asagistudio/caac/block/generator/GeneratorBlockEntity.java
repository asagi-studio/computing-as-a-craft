package com.asagistudio.caac.block.generator;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.battery.BatteryBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.nic.AddressAssignment;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.network.topology.CableTopology;
import com.asagistudio.caac.power.GeneratorCore;
import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.power.PowerFlow;
import com.asagistudio.caac.power.RateMeter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Simple Generator. It burns coal or charcoal (a hopper may feed it) into its buffer and hands the buffer out to
 * every router its LAN cables reach, sharing equally when there is not enough. It passes power along its cables but
 * no data: each cabled face is a LAN of its own, and the generator does not join them.
 *
 * <p>It may have one address, which it holds on the LAN whose router subnet takes it, so that ping and the network
 * tester find it there. When two of its LANs share that subnet it cannot tell which is meant and holds it on neither.
 * It powers its routers whether or not it has an address.
 */
public final class GeneratorBlockEntity extends NetworkDeviceEntity implements WorldlyContainer {
    private static final int[] SLOTS = {0};
    private final NonNullList<ItemStack> fuel = NonNullList.withSize(1, ItemStack.EMPTY);
    private final GeneratorCore core = new GeneratorCore();
    private final List<RouterBlockEntity> routers = new ArrayList<>();
    private final List<BatteryBlockEntity> batteries = new ArrayList<>();
    /** What it put into batteries, per tick, averaged. */
    private final RateMeter charging = new RateMeter();
    private boolean routersCounted;
    /** The cabling's change count at the last count: when it moves, the generator counts again before handing out. */
    private long countedAt = -1;

    public GeneratorBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.GENERATOR_ENTITY.get(), pos, state); }
    @Override public int menuKind() { return 3; }

    public static boolean isFuel(ItemStack stack) { return stack.is(Items.COAL) || stack.is(Items.CHARCOAL); }
    public GeneratorCore core() { return core; }
    public GeneratorCore.State state() { return core.state(!fuel.getFirst().isEmpty()); }
    /** The routers its cables reach, as last counted. */
    public List<RouterBlockEntity> routers() {
        if (!routersCounted || countedAt != CableTopology.changes()) countRouters();
        return List.copyOf(routers);
    }

    /** The Simple Batteries its cables reach, as last counted: they get what the routers have no room for. */
    public List<BatteryBlockEntity> batteries() {
        if (!routersCounted || countedAt != CableTopology.changes()) countRouters();
        return List.copyOf(batteries);
    }
    /** What it charged its batteries with lately, per tick. */
    public int chargeRate() { return charging.rate(); }

    // ---- Each face is a LAN of its own ----

    /** A generator does not join its cables: every face is its own NIC. */
    @Override public Direction nic(Direction face) { return face; }
    @Override public Optional<Ipv4Address> addressOn(Direction face, CableNetwork lan) {
        return home().filter(home -> home == face).flatMap(home -> address(face));
    }
    @Override public Direction summaryFace() {
        return home().orElseGet(() -> {
            for (Direction face : Direction.values()) if (connected(face)) return face;
            return Direction.NORTH;
        });
    }

    /** The cabled faces in face order, one per LAN: a cable that loops round to another face is the same LAN. */
    private record Lan(Direction face, CableNetwork routers) {}
    private List<Lan> lans() {
        var lans = new ArrayList<Lan>();
        var seen = new ArrayList<List<RouterBlockEntity>>();
        for (Direction face : Direction.values()) {
            if (!connected(face)) continue;
            var lan = CableNetwork.routersAt(level, getBlockPos().relative(face));
            var routersHere = lan.ports().stream().map(CableNetwork.Port::device)
                    .filter(RouterBlockEntity.class::isInstance).map(RouterBlockEntity.class::cast).toList();
            if (!routersHere.isEmpty() && seen.contains(routersHere)) continue;
            seen.add(routersHere);
            lans.add(new Lan(face, lan));
        }
        return lans;
    }
    /** The faces whose LAN's router subnet takes the address. */
    private List<Lan> claimants() {
        var ip = address(Direction.NORTH);
        if (ip.isEmpty() || level == null) return List.of();
        return lans().stream().filter(lan -> lan.routers().subnet().filter(subnet -> subnet.allowsHost(ip.get())).isPresent()).toList();
    }
    /** The face whose LAN holds the address: the one LAN whose subnet takes it. */
    public Optional<Direction> home() {
        var claimants = claimants();
        return claimants.size() == 1 ? Optional.of(claimants.getFirst().face()) : Optional.empty();
    }
    /** The subnet two of its LANs share, when its address falls in it, so that it is held on neither. */
    public Optional<Ipv4Subnet> sharedSubnet() {
        var claimants = claimants();
        return claimants.size() > 1 ? claimants.getFirst().routers().subnet() : Optional.empty();
    }

    /**
     * A typed address is checked on the LAN it would belong to: its subnet's, where it must not be taken. An address
     * no LAN takes is kept as typed. Auto IP asks the one LAN with a DHCP server; with more than one, the player types it.
     */
    @Override public AddressAssignment.Result assign(ServerPlayer player, Direction face, Optional<Ipv4Address> requested) {
        if (!cabled()) return refuse(player, "disconnected");
        Direction ask = null;
        if (requested.isPresent()) {
            for (var lan : lans()) {
                if (lan.routers().subnet().filter(subnet -> subnet.contains(requested.get())).isPresent()) { ask = lan.face(); break; }
            }
            if (ask == null) return applyAddress(player, new AddressAssignment.Result(requested.get(), null, null));
        } else {
            var servers = new ArrayList<Direction>();
            for (var lan : lans()) {
                var scanned = CableNetwork.scan(this, lan.face());
                if (scanned.ports().stream().anyMatch(port -> port.device() instanceof ServiceHost host && host.runs(Service.DHCP)))
                    servers.add(lan.face());
            }
            if (servers.size() > 1) return refuse(player, "generator_multiple_dhcp");
            ask = servers.isEmpty() ? lans().getFirst().face() : servers.getFirst();
        }
        return super.assign(player, ask, requested);
    }
    private AddressAssignment.Result refuse(ServerPlayer player, String error) {
        message(player, error);
        return AddressAssignment.Result.refuse(error);
    }

    // ---- Burning and handing out ----

    @Override public void serverTick() {
        core.tick(new GeneratorCore.Fuel() {
            @Override public boolean available() { return isFuel(fuel.getFirst()); }
            @Override public void consume() { fuel.getFirst().shrink(1); }
        });
        if (onPowerBeat() || routers.stream().anyMatch(RouterBlockEntity::isRemoved)
                || batteries.stream().anyMatch(BatteryBlockEntity::isRemoved)) {
            routersCounted = false;
            setChanged();
        }
        hand();
        charging.tick();
        setLit(core.generating());
    }
    private void countRouters() {
        routersCounted = true;
        countedAt = CableTopology.changes();
        var found = new LinkedHashSet<RouterBlockEntity>();
        var banks = new LinkedHashSet<BatteryBlockEntity>();
        for (Direction face : Direction.values()) {
            if (!connected(face)) continue;
            for (var port : CableNetwork.routersAt(level, getBlockPos().relative(face)).ports())
                if (port.device() instanceof RouterBlockEntity router) found.add(router);
                else if (port.device() instanceof BatteryBlockEntity battery) banks.add(battery);
        }
        routers.clear();
        routers.addAll(found);
        batteries.clear();
        batteries.addAll(banks);
    }
    /**
     * Shares this tick's output among the routers first, then charges the batteries with what the routers had no room
     * for; what they take leaves the buffer. While a battery has room the buffer keeps emptying, so the generator
     * keeps burning until the batteries are full too.
     */
    private void hand() {
        // Only devices still in place and in loaded chunks: what they take must be saved with what this gives.
        var to = routers().stream().filter(RouterBlockEntity::live).toList();
        var banks = batteries().stream().filter(BatteryBlockEntity::live).toList();
        int available = core.output();
        if (to.isEmpty() && banks.isEmpty() || available == 0) return;
        var hand = PowerFlow.hand(available, to.stream().mapToInt(router -> router.battery().room()).toArray(),
                banks.stream().mapToInt(BatteryBlockEntity::chargeRoom).toArray());
        int taken = 0;
        for (int i = 0; i < to.size(); i++)
            taken += to.get(i).receive(getBlockPos(), hand.routers()[i]);
        int charged = 0;
        for (int i = 0; i < banks.size(); i++)
            if (hand.batteries()[i] > 0) charged += banks.get(i).charge(getBlockPos(), hand.batteries()[i]);
        charging.add(charged);
        core.drain(taken + charged);
        // Saved at once, as the routers and batteries save what they took: no power appears if only they are saved.
        if (taken + charged > 0) setChanged();
    }

    /** Coal and charcoal sent over the network go into the fuel slot (port 0), while it has room; anything else is refused. */
    @Override public Optional<com.asagistudio.caac.network.transfer.ItemReceiver> itemReceiver(int port) {
        if (port != 0) return Optional.empty();
        return Optional.of(new com.asagistudio.caac.network.transfer.ItemReceiver() {
            @Override public boolean hasRoom(ItemStack item) {
                var held = fuel.getFirst();
                return isFuel(item) && (held.isEmpty() || ItemStack.isSameItemSameComponents(held, item) && held.getCount() < held.getMaxStackSize());
            }
            @Override public void receive(ItemStack item) {
                var held = fuel.getFirst();
                if (held.isEmpty()) fuel.set(0, item.copyWithCount(1));
                else held.grow(1);
                setChanged();
            }
        });
    }

    // ---- Fuel slot: coal and charcoal only, from players and hoppers ----

    @Override public int getContainerSize() { return 1; }
    @Override public boolean isEmpty() { return fuel.getFirst().isEmpty(); }
    @Override public ItemStack getItem(int slot) { return fuel.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        var taken = ContainerHelper.removeItem(fuel, slot, count);
        if (!taken.isEmpty()) setChanged();
        return taken;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(fuel, slot); }
    @Override public void setItem(int slot, ItemStack stack) {
        fuel.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        setChanged();
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return isFuel(stack); }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { fuel.clear(); }
    @Override public int[] getSlotsForFace(Direction side) { return SLOTS; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return isFuel(stack); }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        ContainerHelper.saveAllItems(out.child("fuel"), fuel);
        out.putInt("buffer", core.buffer());
        out.putInt("burn_left", core.burnLeft());
        out.putInt("burn_total", core.burnTotal());
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        fuel.clear();
        ContainerHelper.loadAllItems(in.childOrEmpty("fuel"), fuel);
        core.load(in.getIntOr("buffer", 0), in.getIntOr("burn_left", 0), in.getIntOr("burn_total", 0));
    }
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        Containers.dropContents(level, pos, this);
    }
    /** How much is stored, for screens: the buffer out of {@link PowerSettings#GENERATOR_BUFFER}. */
    public int buffer() { return core.buffer(); }
}
