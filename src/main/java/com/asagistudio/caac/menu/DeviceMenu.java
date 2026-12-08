package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.generator.GeneratorBlockEntity;
import com.asagistudio.caac.block.transport.TransportPlateEntity;
import com.asagistudio.caac.block.transport.exporter.ItemExporterBlockEntity;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import net.minecraft.core.BlockPos;
import com.asagistudio.caac.power.GeneratorCore;
import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.item.application.ApplicationCard;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceLocator;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.naming.LanNames;
import com.asagistudio.caac.network.naming.NameNote;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.network.topology.CableKind;
import com.asagistudio.caac.network.topology.LanSummary;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class DeviceMenu extends AbstractContainerMenu implements SavedField.Holder {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, CaaC.MOD_ID);
    public static final Supplier<MenuType<DeviceMenu>> TYPE = MENUS.register("device", () -> IMenuTypeExtension.create(DeviceMenu::new));
    public static final Supplier<MenuType<ChestMenu>> STORAGE = MENUS.register("terminal_storage", () ->
        new MenuType<>(DeviceMenu::clientStorage, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<DhcpMenu>> DHCP = MENUS.register("terminal_dhcp", () -> IMenuTypeExtension.create(DhcpMenu::new));
    public static final Supplier<MenuType<RoutesMenu>> ROUTES = MENUS.register("router_routes", () -> IMenuTypeExtension.create(RoutesMenu::new));
    public static final Supplier<MenuType<DiagnosticsMenu>> DIAGNOSTICS = MENUS.register("network_tester", () -> IMenuTypeExtension.create(DiagnosticsMenu::new));
    public static final Supplier<MenuType<TransporterMenu>> TRANSPORTER = MENUS.register("terminal_transporter", () -> IMenuTypeExtension.create(TransporterMenu::new));
    public static final Supplier<MenuType<CraftMqMenu>> CRAFTMQ = MENUS.register("terminal_craftmq", () -> IMenuTypeExtension.create(CraftMqMenu::new));
    public static final Supplier<MenuType<ConsumerMenu>> CONSUMER = MENUS.register("terminal_consumer", () -> IMenuTypeExtension.create(ConsumerMenu::new));
    public static final Supplier<MenuType<LoadBalancerMenu>> BALANCER = MENUS.register("terminal_load_balancer", () -> IMenuTypeExtension.create(LoadBalancerMenu::new));
    public static final Supplier<MenuType<BatteryMenu>> BATTERY = MENUS.register("battery", () -> IMenuTypeExtension.create(BatteryMenu::new));
    public static final Supplier<MenuType<LiquidStorageMenu>> LIQUID_STORAGE = MENUS.register("terminal_liquid_storage", () -> IMenuTypeExtension.create(LiquidStorageMenu::new));
    public static final Supplier<MenuType<MachineMenu>> MACHINE = MENUS.register("machine", () -> IMenuTypeExtension.create(MachineMenu::new));
    public static final Supplier<MenuType<HandCrusherMenu>> HAND_CRUSHER = MENUS.register("hand_crusher", () -> IMenuTypeExtension.create(HandCrusherMenu::new));
    private static ChestMenu clientStorage(int id, Inventory inventory) {
        return new ChestMenu(STORAGE.get(), id, inventory, new SimpleContainer(54), 6);
    }
    public static void register(IEventBus bus) { MENUS.register(bus); }

    private final NetworkDeviceEntity device;
    public NetworkDeviceEntity device() { return device; }
    private final ContainerData portData;
    public String address(Direction side) {
        int index = side.ordinal() * 3;
        if ((portData.get(index) & 2) == 0) return "";
        return new Ipv4Address((portData.get(index + 1) << 16) | (portData.get(index + 2) & 65535)).toString();
    }
    /** What the input shows: a host's address, or a router's "address/prefix" (a Simple Router's is its gateway). */
    public String configuration(Direction side) {
        if (!router) return address(side);
        int index = side.ordinal() * 3;
        int prefix = (portData.get(index) >>> 2) - 1;
        if (prefix < 0) return "";
        int address = (portData.get(index + 1) << 16) | (portData.get(index + 2) & 65535);
        return new Ipv4Address(address) + "/" + prefix;
    }
    public boolean connected(Direction side) { return (portData.get(side.ordinal() * 3) & 1) != 0; }
    /** Whether any face has a cable: all a single-address device needs to show. */
    public boolean cabled() {
        for (Direction side : Direction.values()) if (connected(side)) return true;
        return false;
    }
    /**
     * The LAN behind a single-address device, refreshed once a second on the server: whether a cable is attached,
     * the router subnet (prefix + 1, then the network address in two halves), the number of devices, and the
     * application at the saved destination of a terminal or importer (ordinal + 1), and what that destination's name
     * stands for. A Basic Router shows its two NICs instead.
     */
    private final ContainerData lanData;
    private static final int LAN_FIELDS = 6 + NameNote.VALUES;
    /** What the terminal or importer has saved as its destination, as this side knows it. */
    private Endpoint savedTarget = Endpoint.NONE;
    /** The name of the destination field when the server tells what it saved there. */
    public static final String TARGET = "target";
    @Override public void saved(String field, Endpoint endpoint) { if (field.equals(TARGET)) savedTarget = endpoint; }
    /** Whether the destination fields, holding {@code typed} and {@code port}, name what the terminal or importer has saved now. */
    public boolean targetShows(String typed, int port) { return SavedField.shows(savedTarget, typed, port); }
    public boolean lanCabled() { return lanData.get(0) != 0; }
    public Optional<Ipv4Subnet> lanSubnet() {
        int prefix = lanData.get(1) - 1;
        if (prefix < 0) return Optional.empty();
        return Ipv4Subnet.containing(new Ipv4Address((lanData.get(2) << 16) | (lanData.get(3) & 65535)), prefix);
    }
    public int lanDevices() { return lanData.get(4); }
    /** The application at the saved destination, when the terminal can reach it. */
    /** What the saved destination's name stands for now: none when it is an address. */
    public NameNote targetNote() {
        return NameNote.read(lanData.get(6), lanData.get(7), lanData.get(8));
    }
    public Optional<Service> targetService() {
        int service = lanData.get(5) - 1;
        return service < 0 || service >= Service.values().length ? Optional.empty() : Optional.of(Service.values()[service]);
    }
    public final int cardSlots;
    public final boolean router;
    /** A Basic Router types an "address/prefix" for each of its two NICs (LAN and fiber) and keeps static routes. */
    public final boolean basicRouter;
    /** A generator has a fuel slot and a power well instead of application cards. */
    public final boolean generator;
    /** A Simple Item Importer sends to an address and port; an Exporter shows its buffer and the player's inventory. */
    public final boolean importer, exporter;
    /** A Simple Liquid Importer (with {@link #importer}) or Liquid Exporter: a liquid buffer instead of item slots. */
    public final boolean liquid, liquidExporter;
    /** Where the device stands, so the screen can name the block a plate sticks to. */
    public BlockPos pos = BlockPos.ZERO;
    /** The slots of the device itself, before the player's inventory: its cards, or a generator's fuel. */
    private final int ownSlots;
    public int targetPort;
    public Direction face = Direction.NORTH;
    public String target;

    DeviceMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, null, buf.readVarInt(), buf.readVarInt());
        face = buf.readEnum(Direction.class);
        target = buf.readUtf();
        targetPort = buf.readVarInt();
        savedTarget = Endpoint.parse(target, targetPort);
        pos = buf.readBlockPos();
    }
    public DeviceMenu(int id, Inventory inv, NetworkDeviceEntity device) {
        this(id, inv, device, device.applicationCards().map(Container::getContainerSize).orElse(0), device.menuKind());
        savedTarget = Endpoint.parse(device.savedTarget(), device.savedApplicationPort());
    }
    /** {@code kind} is {@link NetworkDeviceEntity#menuKind()}: 0 a host, 1 a Simple Router, 2 a Basic Router, 3 a generator. */
    private DeviceMenu(int id, Inventory inv, NetworkDeviceEntity device, int cardSlots, int kind) {
        super(TYPE.get(), id);
        this.device = device;
        this.router = kind == 1 || kind == 2;
        this.basicRouter = kind == 2;
        this.generator = kind == 3;
        this.importer = kind == 4 || kind == 6;
        this.liquid = kind == 6 || kind == 7;
        this.liquidExporter = kind == 7;
        this.exporter = kind == 5;
        this.cardSlots = cardSlots;
        int routerKind = router ? kind : 0;
        portData = device == null ? new SimpleContainerData(18) : new ContainerData() {
            @Override public int get(int index) {
                Direction side = Direction.values()[index / 3];
                if (device instanceof BasicRouterBlockEntity basic) return basicRouterNic(basic, side, index % 3);
                var ip = device.address(side);
                int bits = ip.map(Ipv4Address::bits).orElse(0);
                return switch (index % 3) {
                    case 0 -> {
                        int prefix = device instanceof RouterBlockEntity r
                                ? r.subnet(side).map(net -> net.prefix() + 1).orElse(0) : 0;
                        yield (device.connected(side) ? 1 : 0) | (ip.isPresent() ? 2 : 0) | (prefix << 2);
                    }
                    case 1 -> bits >>> 16;
                    default -> bits & 65535;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 18; }
        };
        addDataSlots(portData);
        lanData = device == null || routerKind == 2 ? new SimpleContainerData(LAN_FIELDS) : new LanData(device);
        addDataSlots(lanData);
        powerData = device == null ? new SimpleContainerData(POWER_FIELDS) : new PowerData(device);
        addDataSlots(powerData);
        transportData = device == null ? new SimpleContainerData(TRANSPORT_FIELDS) : new TransportData(device);
        addDataSlots(transportData);
        if (device != null) pos = device.getBlockPos();
        if (importer || liquidExporter) {
            ownSlots = 0;
            return;
        }
        if (exporter) {
            Container buffer = device == null ? new SimpleContainer(TransferSettings.BUFFER_SLOTS) : ((com.asagistudio.caac.block.transport.ItemPlateEntity) device).buffer();
            for (int i = 0; i < TransferSettings.BUFFER_SLOTS; i++) addSlot(new Slot(buffer, i, BUFFER_X + i * 18, EXPORTER_BUFFER_Y));
            ownSlots = TransferSettings.BUFFER_SLOTS;
            addStandardInventorySlots(inv, INVENTORY_X, EXPORTER_INVENTORY_Y);
            return;
        }
        if (generator) {
            Container fuel = device == null ? new SimpleContainer(1) : (Container) device;
            addSlot(new Slot(fuel, 0, FUEL_X, FUEL_Y) {
                @Override public boolean mayPlace(ItemStack stack) { return GeneratorBlockEntity.isFuel(stack); }
            });
            ownSlots = 1;
            addStandardInventorySlots(inv, INVENTORY_X, GENERATOR_INVENTORY_Y);
            return;
        }
        ownSlots = cardSlots;
        Container cards = device == null ? new SimpleContainer(cardSlots) : device.applicationCards().orElse(null);
        for (int port = 0; port < cardSlots; port++) {
            addSlot(new Slot(cards, port, CARD_X, cardY(cardSlots, port)) {
                @Override public boolean mayPlace(ItemStack stack) { return stack.getItem() instanceof ApplicationCard; }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        if (routerKind == 0) addStandardInventorySlots(inv, INVENTORY_X, inventoryY(cardSlots, routerKind));
    }
    /**
     * A Basic Router's two NICs, sent under their key faces ({@code DOWN} for LAN, {@code UP} for fiber): whether the
     * NIC has a cable, its address, and its prefix. Other faces send nothing.
     */
    private static int basicRouterNic(BasicRouterBlockEntity router, Direction key, int field) {
        if (key != CableKind.LAN.key() && key != CableKind.FIBER.key()) return 0;
        var kind = CableKind.ofKey(key);
        var iface = Optional.ofNullable(router.interfaces().get(key));
        int bits = iface.map(nic -> nic.address().bits()).orElse(0);
        return switch (field) {
            case 0 -> (router.cabledFace(kind).isPresent() ? 1 : 0) | (iface.isPresent() ? 2 : 0)
                    | (iface.map(nic -> nic.subnet().prefix() + 1).orElse(0) << 2);
            case 1 -> bits >>> 16;
            default -> bits & 65535;
        };
    }
    public static int inventoryY(int cardSlots, int routerKind) { return SlotLayout.inventoryY(cardSlots, routerKind); }
    public static final int SCREEN_WIDTH = SlotLayout.SCREEN_WIDTH, INVENTORY_X = SlotLayout.INVENTORY_X, CARD_X = SlotLayout.CARD_X;
    public static int cardY(int cardSlots, int port) { return SlotLayout.cardY(cardSlots, port); }

    private static final class LanData implements ContainerData {
        private final NetworkDeviceEntity device;
        private final int[] values = new int[LAN_FIELDS];
        private long refreshed = Long.MIN_VALUE;
        private Endpoint saved = Endpoint.NONE;

        LanData(NetworkDeviceEntity device) { this.device = device; }

        @Override public int get(int index) {
            long second = device.getLevel().getGameTime() / 20;
            // Once a second, and at once after a Set, so the screen shows what a new destination reaches.
            if (second != refreshed || !saved.equals(Endpoint.parse(device.savedTarget(), device.savedApplicationPort()))) {
                refreshed = second;
                refresh();
            }
            return values[index];
        }
        private void refresh() {
            var lan = LanSummary.of(device, device.summaryFace());
            int network = lan.subnet().map(subnet -> subnet.network().bits()).orElse(0);
            values[0] = lan.cabled() ? 1 : 0;
            values[1] = lan.subnet().map(subnet -> subnet.prefix() + 1).orElse(0);
            values[2] = network >>> 16;
            values[3] = network & 65535;
            values[4] = Math.min(lan.devices(), Short.MAX_VALUE);
            var note = NameNote.NONE;
            values[5] = 0;
            var saved = Destination.parse(device.savedTarget());
            if (saved.ok()) {
                var found = ServiceLocator.locate(device, Direction.NORTH, saved.destination(), device.savedApplicationPort());
                if (found.error() == null) values[5] = found.service().ordinal() + 1;
                if (saved.destination() instanceof Destination.Name) {
                    var lookup = LanNames.lookup(CableNetwork.scan(device, Direction.NORTH), saved.destination());
                    note = lookup.ok() ? NameNote.resolved(lookup.address()) : NameNote.failed(lookup.problem());
                }
            }
            for (int i = 0; i < NameNote.VALUES; i++) values[6 + i] = note.value(i);
            this.saved = Endpoint.parse(device.savedTarget(), device.savedApplicationPort());
        }
        @Override public void set(int index, int value) {}
        @Override public int getCount() { return LAN_FIELDS; }
    }
    /** A terminal has no card slots and one extra row for its destination and ping. */
    public boolean terminal() { return !router && !generator && !importer && !exporter && !liquidExporter && cardSlots == 0; }

    /** Where an exporter's buffer row is, and where the player's inventory starts below it. */
    public static final int EXPORTER_BUFFER_Y = 112, EXPORTER_INVENTORY_Y = 160;
    /** The exporter's buffer slots, centred on the panel. */
    public static final int BUFFER_X = (SCREEN_WIDTH - TransferSettings.BUFFER_SLOTS * 18 + 2) / 2;
    /** An importer's or exporter's state: the status, the application it names (ordinal + 1), and what dropped. */
    private final ContainerData transportData;
    private static final int TRANSPORT_FIELDS = 6;
    public TransferStatus transportStatus() { return TransferStatus.byOrdinal(transportData.get(0)); }
    public Optional<Service> transportService() {
        int service = transportData.get(1) - 1;
        return service < 0 || service >= Service.values().length ? Optional.empty() : Optional.of(Service.values()[service]);
    }
    public int dropped() { return (transportData.get(2) << 16) | (transportData.get(3) & 65535); }
    /** What a liquid plate's buffer holds: the liquid (by its registry number), and how many mB. */
    public net.minecraft.world.level.material.Fluid bufferLiquid() {
        return net.minecraft.core.registries.BuiltInRegistries.FLUID.byId(transportData.get(4));
    }
    public int bufferAmount() { return transportData.get(5); }
    private static final class TransportData implements ContainerData {
        private final NetworkDeviceEntity device;
        TransportData(NetworkDeviceEntity device) { this.device = device; }
        @Override public int get(int index) {
            if (!(device instanceof TransportPlateEntity plate)) return 0;
            int dropped = plate instanceof ItemExporterBlockEntity exporter ? exporter.dropped() : 0;
            return switch (index) {
                case 0 -> plate.status().ordinal();
                case 1 -> plate.statusService().map(s -> s.ordinal() + 1).orElse(0);
                case 2 -> dropped >>> 16;
                case 3 -> dropped & 65535;
                case 4 -> plate instanceof com.asagistudio.caac.block.transport.LiquidPlateEntity liquid
                        ? net.minecraft.core.registries.BuiltInRegistries.FLUID.getId(liquid.bufferLiquid().getFluid()) : 0;
                default -> plate instanceof com.asagistudio.caac.block.transport.LiquidPlateEntity liquid ? liquid.bufferAmount() : 0;
            };
        }
        @Override public void set(int index, int value) {}
        @Override public int getCount() { return TRANSPORT_FIELDS; }
    }

    /** Where a generator's fuel slot is, and where its player inventory starts. */
    public static final int FUEL_X = 12, FUEL_Y = 99, GENERATOR_INVENTORY_Y = 150;

    /**
     * The power of a router or generator, refreshed as the server sends data. Values above a short are sent in two
     * halves. A router sends its battery, supply, use and sources; a generator its buffer, what it does and how
     * many routers it reaches.
     */
    private final ContainerData powerData;
    private static final int POWER_FIELDS = 13;
    private static final int ON = 1, PIPE = 2;
    private int power(int index) { return powerData.get(index); }
    private int wide(int index) { return (power(index) << 16) | (power(index + 1) & 65535); }
    /** A router runs, or a generator burns. */
    public boolean powerOn() { return (power(0) & ON) != 0; }
    /** A router's battery, or a generator's buffer. */
    public int stored() { return wide(1); }
    public int capacity() { return wide(3); }
    /** What generators offer and pipes deliver to a router, per tick. */
    public int supply() { return power(5); }
    /** What a router and its LAN use, per tick. */
    public int use() { return power(6); }
    /** How many generators feed a router, or how many routers a generator reaches. */
    public int sources() { return power(7); }
    /** How many Simple Batteries a router drew on lately, or how many a generator reaches. */
    public int batteries() { return power(11); }
    /** What a generator charged its batteries with lately, per tick. */
    public int charging() { return power(12); }
    public boolean piped() { return (power(0) & PIPE) != 0; }
    /** How many devices on a router's LAN draw power from it. */
    public int poweredDevices() { return power(8); }
    /** How much of a generator's burning fuel is left, in thousandths. */
    public int burn() { return power(9); }
    public GeneratorCore.State generatorState() {
        int state = power(10);
        return state >= 0 && state < GeneratorCore.State.values().length ? GeneratorCore.State.values()[state] : GeneratorCore.State.NO_FUEL;
    }

    private static final class PowerData implements ContainerData {
        private final NetworkDeviceEntity device;
        PowerData(NetworkDeviceEntity device) { this.device = device; }
        @Override public int get(int index) {
            if (device instanceof RouterBlockEntity router) {
                var battery = router.battery();
                return switch (index) {
                    case 0 -> (router.running() ? ON : 0) | (router.piped() ? PIPE : 0);
                    case 1 -> battery.stored() >>> 16;
                    case 2 -> battery.stored() & 65535;
                    case 3 -> battery.capacity() >>> 16;
                    case 4 -> battery.capacity() & 65535;
                    case 5 -> Math.min(router.supply(), Short.MAX_VALUE);
                    case 6 -> Math.min(router.totalUse(), Short.MAX_VALUE);
                    case 7 -> router.generators();
                    case 8 -> Math.min(router.poweredDevices(), Short.MAX_VALUE);
                    case 11 -> Math.min(router.batteries(), Short.MAX_VALUE);
                    default -> 0;
                };
            }
            if (device instanceof GeneratorBlockEntity generator) {
                var core = generator.core();
                return switch (index) {
                    case 0 -> core.generating() ? ON : 0;
                    case 1 -> core.buffer() >>> 16;
                    case 2 -> core.buffer() & 65535;
                    case 3 -> PowerSettings.GENERATOR_BUFFER >>> 16;
                    case 4 -> PowerSettings.GENERATOR_BUFFER & 65535;
                    case 7 -> generator.routers().size();
                    case 9 -> (int)Math.ceil(core.burnFraction() * 1000);
                    case 10 -> generator.state().ordinal();
                    case 11 -> Math.min(generator.batteries().size(), Short.MAX_VALUE);
                    case 12 -> Math.min(generator.chargeRate(), Short.MAX_VALUE);
                    default -> 0;
                };
            }
            return 0;
        }
        @Override public void set(int index, int value) {}
        @Override public int getCount() { return POWER_FIELDS; }
    }
    @Override public boolean stillValid(Player player) {
        return device == null || Container.stillValidBlockEntity(device, player);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (ownSlots == 0) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < ownSlots ? moveItemStackTo(stack, ownSlots, slots.size(), true)
                : slot.hasItem() && getSlot(0).mayPlace(stack) && moveItemStackTo(stack, 0, ownSlots, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }
}
