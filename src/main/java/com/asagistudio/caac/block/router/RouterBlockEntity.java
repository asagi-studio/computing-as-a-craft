package com.asagistudio.caac.block.router;

import com.asagistudio.caac.block.*;
import com.asagistudio.caac.network.address.*;
import com.asagistudio.caac.network.nic.AddressAssignment;
import com.asagistudio.caac.network.routing.RouteTable;
import com.asagistudio.caac.network.routing.RouterInterface;
import com.asagistudio.caac.network.routing.RouterLinks;
import com.asagistudio.caac.network.topology.CableKind;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.network.topology.CableTopology;
import com.asagistudio.caac.power.Battery;
import com.asagistudio.caac.power.PowerFlow;
import com.asagistudio.caac.block.battery.BatteryBlockEntity;
import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.power.RateMeter;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * A Simple Router: one NIC, whatever face its cables touch, that serves one subnet and answers on its gateway
 * ({@code .1}) address. It is the gateway of its one LAN and forwards nowhere else. {@link BasicRouterBlockEntity}
 * adds a second NIC for fiber optic cable, any interface address, and static routes.
 *
 * <p>A router is also where its LAN gets power. Generators on its LAN cables and other mods' pipes charge its battery;
 * each tick it draws what it and the devices on its LAN use. When the battery runs out it stops, and its LAN with it:
 * nothing there answers or forwards until the battery is back at {@link PowerSettings#RESTART_PERCENT} percent.
 */
public class RouterBlockEntity extends NetworkDeviceEntity {
    private final EnumMap<Direction, RouterInterface> interfaces = new EnumMap<>(Direction.class);
    private final Battery battery;
    private final int ownUse;
    private final RateMeter supply = new RateMeter();
    /** When each generator last offered power, by game time, and when a pipe last delivered. */
    private final Map<BlockPos, Long> generators = new HashMap<>();
    private long pipeAt = Long.MIN_VALUE / 2;
    /** When each Simple Battery last gave power, by game time. */
    private final Map<BlockPos, Long> batteriesAt = new HashMap<>();
    /** The Simple Batteries on its LAN, as last counted: it draws on them for what its generators leave short. */
    private final List<BatteryBlockEntity> banks = new ArrayList<>();
    /** What the devices on the router's LAN use, and how many they are, as last counted. */
    private int devices;
    private boolean counted;
    /** The cabling's change count at the last count: when it moves, the router counts again before drawing. */
    private long countedAt = -1;
    /** The devices on its LAN that use power, as last counted: the router tells them whether it runs. */
    private final List<NetworkDeviceEntity> consumers = new ArrayList<>();
    private final EnergyInput energyInput = new EnergyInput();

    public RouterBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlocks.ROUTER_ENTITY.get(), pos, state, PowerSettings.SIMPLE_ROUTER_BATTERY, PowerSettings.SIMPLE_ROUTER_USE);
    }
    protected RouterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int battery, int use) {
        super(type, pos, state);
        this.battery = new Battery(battery);
        this.ownUse = use;
    }
    @Override public int menuKind() { return 1; }

    /** Where the interface of the NIC reached through {@code face} is kept, by the NIC's {@linkplain #nicKey key}. */
    private Direction slot(Direction face) { return nicKey(face); }
    public Optional<RouterInterface> routerInterface(Direction face) { return Optional.ofNullable(interfaces.get(slot(face))); }
    public Map<Direction, RouterInterface> interfaces() { return Collections.unmodifiableMap(interfaces); }
    public Optional<Ipv4Subnet> subnet(Direction face) { return routerInterface(face).map(RouterInterface::subnet); }
    @Override public Optional<Ipv4Address> address(Direction face) { return routerInterface(face).map(RouterInterface::address); }
    /** Whether this router forwards to other routers by its static routes. */
    public boolean forwardsToRouters() { return false; }
    public RouteTable routes() { return RouteTable.EMPTY; }

    // ---- Power ----

    /** Whether the router runs: it forwards, and its LAN's devices have power. */
    public boolean running() { return battery.running(); }
    public Battery battery() { return battery; }
    /** What the router itself uses each tick. */
    public int ownUse() { return ownUse; }
    /** What the router and the devices on its LAN use each tick, whether it runs or not. */
    /**
     * What it uses this tick: itself and its LAN's devices. The devices are found once a window, but each one's use is
     * read now, since a machine draws more while it works a piece and less once it stops.
     */
    public int totalUse() {
        count();
        int use = ownUse;
        for (var device : consumers) if (!device.isRemoved()) use += device.powerUse();
        return use;
    }
    /** How many devices on its LAN draw power from it. */
    public int poweredDevices() { count(); return devices; }
    /** The average of what generators and pipes delivered into the battery, per tick. */
    public int supply() { return supply.rate(); }
    /** How many generators offered power lately. */
    public int generators() {
        long now = level == null ? 0 : level.getGameTime();
        return (int)generators.values().stream().filter(at -> now - at <= PowerSettings.WINDOW).count();
    }
    /** How many Simple Batteries gave power lately. */
    public int batteries() {
        long now = level == null ? 0 : level.getGameTime();
        return (int)batteriesAt.values().stream().filter(at -> now - at <= PowerSettings.WINDOW).count();
    }
    /** Whether a pipe delivered power lately. */
    public boolean piped() { return level != null && level.getGameTime() - pipeAt <= PowerSettings.WINDOW; }
    /** What the router is called in messages: its LAN address, or where it stands when it has none. */
    public String label() {
        return Optional.ofNullable(interfaces.get(CableKind.LAN.key())).map(nic -> nic.address().toString())
                .orElseGet(() -> getBlockPos().getX() + ", " + getBlockPos().getY() + ", " + getBlockPos().getZ());
    }

    /**
     * A generator on this router's LAN cables hands over {@code amount} this tick. Answers what the battery took,
     * which is what counts as supply: a generator that shares among routers gives one what another has no room for.
     */
    public int receive(BlockPos generator, int amount) {
        if (level != null) generators.put(generator, level.getGameTime());
        int taken = battery.accept(amount);
        supply.add(taken);
        // Saved at once, as the generator saves what it gave: no power is lost or made if only one of them is saved.
        if (taken > 0) setChanged();
        return taken;
    }
    /** Takes power from other mods' pipes, on any face. The router never gives power back. */
    public EnergyHandler energyInput() { return energyInput; }

    /** The face of the NIC whose LAN the router powers: its only NIC, or a Basic Router's LAN NIC. */
    protected Optional<Direction> poweredFace() {
        for (Direction face : Direction.values()) if (connected(face)) return Optional.of(face);
        return Optional.empty();
    }
    /** Counts again what the devices on its LAN use, on the next look. */
    public void recount() { counted = false; }
    private void count() {
        if (counted && countedAt == CableTopology.changes() || level == null) return;
        counted = true;
        countedAt = CableTopology.changes();
        devices = 0;
        consumers.clear();
        banks.clear();
        poweredFace().ifPresent(face -> {
            for (var port : CableNetwork.scan(this, face).ports()) {
                // A battery cabled to this LAN on two faces is still one battery.
                if (port.device() instanceof BatteryBlockEntity bank && !banks.contains(bank)) banks.add(bank);
                int use = port.device().powerUse();
                if (use <= 0) continue;
                devices++;
                consumers.add(port.device());
            }
        });
    }

    /**
     * Once a window the router counts its LAN again (one scan per LAN) and tells the devices it found whether it
     * runs; it tells them at once when it stops or runs again.
     */
    @Override public void serverTick() {
        boolean beat = onPowerBeat();
        if (beat) {
            counted = false;
            generators.values().removeIf(at -> level.getGameTime() - at > PowerSettings.WINDOW);
            batteriesAt.values().removeIf(at -> level.getGameTime() - at > PowerSettings.WINDOW);
            setChanged();
        }
        drawOnBatteries();
        boolean was = battery.running();
        boolean now = battery.tick(totalUse());
        supply.tick();
        if (now != was) setChanged();
        setLit(now);
        if (beat || now != was) {
            for (var device : consumers) if (!device.isRemoved()) device.powerNotice(getBlockPos(), now);
        }
    }

    /**
     * Takes from the Simple Batteries on its LAN what its generators and pipes left short: the room left in its own
     * battery, which is what it is about to use and what it still has to charge. One round of generators has handed
     * out since its last tick, whichever ticks first, so a router they cover draws nothing. Shared equally among the
     * batteries by what each can give this tick.
     */
    private void drawOnBatteries() {
        count();
        int shortfall = battery.room();
        if (shortfall <= 0 || banks.isEmpty()) return;
        var live = banks.stream().filter(BatteryBlockEntity::live).toList();
        int[] given = PowerFlow.discharge(shortfall, live.stream().mapToInt(BatteryBlockEntity::available).toArray());
        for (int i = 0; i < live.size(); i++) {
            if (given[i] <= 0) continue;
            int got = battery.accept(live.get(i).discharge(getBlockPos(), given[i]));
            if (got <= 0) continue;
            supply.add(got);
            batteriesAt.put(live.get(i).getBlockPos(), level.getGameTime());
            // Saved at once, as the battery saves what it gave.
            setChanged();
        }
    }

    /** Pipes charge the battery; a cancelled transfer takes the charge back out. */
    private final class EnergyInput extends SnapshotJournal<Integer> implements EnergyHandler {
        @Override public long getAmountAsLong() { return battery.stored(); }
        @Override public long getCapacityAsLong() { return battery.capacity(); }
        @Override public int insert(int amount, TransactionContext transaction) {
            int taken = Math.min(Math.max(amount, 0), battery.room());
            if (taken <= 0) return 0;
            updateSnapshots(transaction);
            battery.accept(taken);
            return taken;
        }
        @Override public int extract(int amount, TransactionContext transaction) { return 0; }
        @Override protected Integer createSnapshot() { return battery.stored(); }
        @Override protected void revertToSnapshot(Integer snapshot) { battery.load(snapshot, battery.running()); }
        @Override protected void onRootCommit(Integer original) {
            int delivered = battery.stored() - original;
            if (delivered <= 0) return;
            supply.add(delivered);
            if (level != null) pipeAt = level.getGameTime();
            setChanged();
        }
    }

    // ---- Configuration ----

    /** What the player types. A Simple Router takes its gateway as "address/prefix", which must be the first host. */
    protected Optional<RouterInterface> parseInterface(String text) { return RouterInterface.parseGateway(text); }
    protected String invalidInterfaceMessage() { return "invalid_gateway"; }

    /** A router face takes its address from its interface; hosts cannot be assigned here. */
    @Override public AddressAssignment.Result assign(ServerPlayer player, Direction face, Optional<Ipv4Address> requested) {
        message(player, invalidInterfaceMessage());
        return AddressAssignment.Result.refuse(invalidInterfaceMessage());
    }
    public void clear(Direction face) { clearKey(slot(face)); }
    /** Forgets the interface of the NIC named by {@code key}, cabled or not. */
    protected void clearKey(Direction key) { interfaces.remove(key); setChanged(); }

    public void configure(ServerPlayer player, Direction face, String text) {
        face = nic(face);
        if (!connected(face)) { message(player, "disconnected"); return; }
        var parsed = parseInterface(text);
        if (parsed.isEmpty()) { message(player, invalidInterfaceMessage()); return; }
        var iface = parsed.get();
        var subnet = iface.subnet();
        for (var entry : interfaces.entrySet()) {
            var other = entry.getValue().subnet();
            if (entry.getKey() != slot(face) && (subnet.contains(other.network()) || other.contains(subnet.network()))) {
                message(player, "overlap"); return;
            }
        }
        var error = RouterLinks.check(CableNetwork.scan(this, face), this, face, iface);
        if (error != null) { message(player, error); return; }
        interfaces.put(slot(face), iface);
        setChanged();
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("battery", battery.stored());
        out.putBoolean("running", battery.running());
        var subnets = out.child("subnets");
        var addresses = out.child("addresses");
        interfaces.forEach((face, iface) -> {
            subnets.putString(face.getSerializedName(), iface.subnet().toString());
            if (!iface.address().equals(iface.subnet().gateway())) addresses.putString(face.getSerializedName(), iface.address().toString());
        });
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        battery.load(in.getIntOr("battery", 0), in.getBooleanOr("running", false));
        interfaces.clear();
        var subnets = in.childOrEmpty("subnets");
        var addresses = in.childOrEmpty("addresses");
        var saved = new LinkedHashMap<Direction, RouterInterface>();
        for (Direction face : Direction.values()) {
            Ipv4Subnet.parse(subnets.getStringOr(face.getSerializedName(), "")).ifPresent(subnet -> {
                var address = Ipv4Address.parse(addresses.getStringOr(face.getSerializedName(), ""))
                        .filter(subnet::allowsInterface).orElse(subnet.gateway());
                saved.put(face, new RouterInterface(address, subnet));
            });
        }
        interfaces.putAll(loadInterfaces(in, saved));
    }
    /**
     * Places the interfaces read from a save, keyed by the face names they were saved under, in face order (down, up,
     * north, south, west, east). Older Simple Routers kept a subnet per face: the first one becomes the router's.
     */
    protected Map<Direction, RouterInterface> loadInterfaces(ValueInput in, Map<Direction, RouterInterface> saved) {
        return saved.isEmpty() ? Map.of() : Map.of(Direction.DOWN, saved.values().iterator().next());
    }
}
