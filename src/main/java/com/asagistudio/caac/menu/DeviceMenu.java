package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.item.application.ApplicationCard;
import com.asagistudio.caac.network.address.Ipv4Address;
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
    public final int cardSlots;
    public final boolean router;
    /** A Basic Router types each face's own address and keeps static routes. */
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
        Container cards = device == null ? new SimpleContainer(cardSlots) : device.applicationCards().orElse(null);
        for (int port = 0; port < cardSlots; port++) {
            addSlot(new Slot(cards, port, 9 + port * 48, 86) {
                @Override public boolean mayPlace(ItemStack stack) { return stack.getItem() instanceof ApplicationCard; }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        addStandardInventorySlots(inv, 9, terminal() ? 142 : 120);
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
