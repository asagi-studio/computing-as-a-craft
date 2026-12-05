package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.item.application.ApplicationCard;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceLocator;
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

public final class DeviceMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, CaaC.MOD_ID);
    public static final Supplier<MenuType<DeviceMenu>> TYPE = MENUS.register("device", () -> IMenuTypeExtension.create(DeviceMenu::new));
    public static final Supplier<MenuType<ChestMenu>> STORAGE = MENUS.register("terminal_storage", () ->
        new MenuType<>(DeviceMenu::clientStorage, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<DhcpMenu>> DHCP = MENUS.register("terminal_dhcp", () -> IMenuTypeExtension.create(DhcpMenu::new));
    public static final Supplier<MenuType<RoutesMenu>> ROUTES = MENUS.register("router_routes", () -> IMenuTypeExtension.create(RoutesMenu::new));
    public static final Supplier<MenuType<DiagnosticsMenu>> DIAGNOSTICS = MENUS.register("network_tester", () -> IMenuTypeExtension.create(DiagnosticsMenu::new));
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
     * application at the terminal's saved destination (ordinal + 1). A Basic Router shows its two NICs instead.
     */
    private final ContainerData lanData;
    private static final int LAN_FIELDS = 6;
    public boolean lanCabled() { return lanData.get(0) != 0; }
    public Optional<Ipv4Subnet> lanSubnet() {
        int prefix = lanData.get(1) - 1;
        if (prefix < 0) return Optional.empty();
        return Ipv4Subnet.containing(new Ipv4Address((lanData.get(2) << 16) | (lanData.get(3) & 65535)), prefix);
    }
    public int lanDevices() { return lanData.get(4); }
    /** The application at the saved destination, when the terminal can reach it. */
    public Optional<Service> targetService() {
        int service = lanData.get(5) - 1;
        return service < 0 || service >= Service.values().length ? Optional.empty() : Optional.of(Service.values()[service]);
    }
    public final int cardSlots;
    public final boolean router;
    /** A Basic Router types an "address/prefix" for each of its two NICs (LAN and fiber) and keeps static routes. */
    public final boolean basicRouter;
    public int targetPort;
    public Direction face = Direction.NORTH;
    public String target;

    DeviceMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, null, buf.readVarInt(), buf.readVarInt());
        face = buf.readEnum(Direction.class);
        target = buf.readUtf();
        targetPort = buf.readVarInt();
    }
    public DeviceMenu(int id, Inventory inv, NetworkDeviceEntity device) {
        this(id, inv, device, device.applicationCards().map(Container::getContainerSize).orElse(0),
                device instanceof BasicRouterBlockEntity ? 2 : device instanceof RouterBlockEntity ? 1 : 0);
    }
    /** {@code routerKind} is 0 for other devices, 1 for a Simple Router and 2 for a Basic Router. */
    private DeviceMenu(int id, Inventory inv, NetworkDeviceEntity device, int cardSlots, int routerKind) {
        super(TYPE.get(), id);
        this.device = device;
        this.router = routerKind > 0;
        this.basicRouter = routerKind == 2;
        this.cardSlots = cardSlots;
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
        Container cards = device == null ? new SimpleContainer(cardSlots) : device.applicationCards().orElse(null);
        for (int port = 0; port < cardSlots; port++) {
            addSlot(new Slot(cards, port, cardX(cardSlots, port), cardY(cardSlots)) {
                @Override public boolean mayPlace(ItemStack stack) { return stack.getItem() instanceof ApplicationCard; }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        if (routerKind == 0) addStandardInventorySlots(inv, 9, inventoryY(cardSlots, routerKind));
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
    /** Where the player's inventory starts: below the cards of a PC (one card) or High-Spec PC (three), or the terminal's destination. Routers have none. */
    public static int inventoryY(int cardSlots, int routerKind) {
        if (routerKind > 0) return 120;
        return cardSlots == 0 ? 142 : cardSlots == 1 ? 120 : 140;
    }
    /** A PC's one card sits on the left of its well; a High-Spec PC's cards stand side by side, 65 pixels apart. */
    public static int cardX(int cardSlots, int port) { return cardSlots == 1 ? 12 : 35 + port * 65; }
    public static int cardY(int cardSlots) { return 82; }

    private static final class LanData implements ContainerData {
        private final NetworkDeviceEntity device;
        private final int[] values = new int[LAN_FIELDS];
        private long refreshed = Long.MIN_VALUE;

        LanData(NetworkDeviceEntity device) { this.device = device; }

        @Override public int get(int index) {
            long second = device.getLevel().getGameTime() / 20;
            if (second != refreshed) {
                refreshed = second;
                refresh();
            }
            return values[index];
        }
        private void refresh() {
            var lan = LanSummary.of(device, Direction.NORTH);
            int network = lan.subnet().map(subnet -> subnet.network().bits()).orElse(0);
            values[0] = lan.cabled() ? 1 : 0;
            values[1] = lan.subnet().map(subnet -> subnet.prefix() + 1).orElse(0);
            values[2] = network >>> 16;
            values[3] = network & 65535;
            values[4] = Math.min(lan.devices(), Short.MAX_VALUE);
            values[5] = Ipv4Address.parse(device.savedTarget())
                    .map(ip -> ServiceLocator.locate(device, Direction.NORTH, ip, device.savedApplicationPort()))
                    .filter(found -> found.error() == null)
                    .map(found -> found.service().ordinal() + 1).orElse(0);
        }
        @Override public void set(int index, int value) {}
        @Override public int getCount() { return LAN_FIELDS; }
    }
    /** A terminal has no card slots and one extra row for its destination and ping. */
    public boolean terminal() { return !router && cardSlots == 0; }
    @Override public boolean stillValid(Player player) {
        return device == null || Container.stillValidBlockEntity(device, player);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (cardSlots == 0) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < cardSlots ? moveItemStackTo(stack, cardSlots, slots.size(), true)
                : slot.hasItem() && getSlot(0).mayPlace(stack) && moveItemStackTo(stack, 0, cardSlots, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }
}
