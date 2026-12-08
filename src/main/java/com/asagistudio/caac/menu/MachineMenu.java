package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.machine.MachineBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.topology.LanSummary;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A Simple FA machine's screen: its address and LAN, then one well per port with the port's tool, materials and
 * results, where its results go, and how the piece in work comes along.
 */
public final class MachineMenu extends AbstractContainerMenu {
    /** Where the first port's well starts, and how tall each is. */
    public static final int PORT_TOP = 66, PORT_STEP = 48;
    /** Where a port's slots sit inside its well: the tool, then the materials, then after the arrow the results. */
    public static final int TOOL_X = 12, SLOT_ROW = 24;
    public static int inputX(MachineBlockEntity.Layout layout, int index) { return (layout.tools() > 0 ? 40 : 12) + index * 18; }
    public static int arrowX(MachineBlockEntity.Layout layout) { return inputX(layout, layout.inputs()) + 4; }
    public static int outputX(MachineBlockEntity.Layout layout, int index) { return arrowX(layout) + 28 + index * 18; }
    public static int portTop(int port) { return PORT_TOP + port * PORT_STEP; }
    /**
     * Whether the screen shows one port at a time, picked by a row of tabs: a machine of two ports or more would not
     * fit a 240-pixel-high window (1280×720 at GUI scale 3) with a well for each. Its well is taller, with a full-width
     * state line.
     */
    public static boolean tabbed(MachineBlockEntity.Layout layout) { return layout.ports() > 1; }
    /** Below the tabs, a tabbed well; its state line. */
    public static final int TAB_H = 18, TABBED_WELL_H = 58, TABBED_STATUS_Y = 44;
    /** Where {@code port}'s well starts: its own place, or for a tabbed screen the one well's under the tabs. */
    public static int wellTop(MachineBlockEntity.Layout layout, int port) { return tabbed(layout) ? PORT_TOP + TAB_H : portTop(port); }
    public static int wellHeight(MachineBlockEntity.Layout layout) { return tabbed(layout) ? TABBED_WELL_H : PORT_STEP - 3; }
    public static int inventoryY(MachineBlockEntity.Layout layout) {
        return tabbed(layout) ? PORT_TOP + TAB_H + TABBED_WELL_H + 15 : portTop(layout.ports()) + 12;
    }
    /** The port a tabbed screen shows. The screen tells the server, so a shift-click goes to that port's slots only. */
    public int shown;

    private final MachineBlockEntity machine;
    /** The machine whose rules decide what goes in a slot: on the client, its block entity there (it holds no items, only the rules). */
    private final MachineBlockEntity rules;
    public final MachineBlockEntity.Layout layout;
    public BlockPos pos = BlockPos.ZERO;
    /** What each port's destination was when the screen opened: the text and the port. */
    public final String[] targets;
    public final int[] targetPorts;
    private final ContainerData data;
    private final int ownSlots;
    private static final int HEAD = 6, PER_PORT = 3;

    MachineMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, null, buf.readBlockPos(),
                new MachineBlockEntity.Layout(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
        for (int port = 0; port < layout.ports(); port++) {
            targets[port] = buf.readUtf();
            targetPorts[port] = buf.readVarInt();
        }
    }
    public MachineMenu(int id, Inventory inventory, MachineBlockEntity machine) {
        this(id, inventory, machine, machine.getBlockPos(), machine.layout());
        for (int port = 0; port < layout.ports(); port++) {
            targets[port] = machine.target(port).text();
            targetPorts[port] = machine.target(port).port();
        }
    }
    private MachineMenu(int id, Inventory inventory, MachineBlockEntity machine, BlockPos pos, MachineBlockEntity.Layout layout) {
        super(DeviceMenu.MACHINE.get(), id);
        this.machine = machine;
        this.rules = machine != null ? machine : inventory.player.level().getBlockEntity(pos) instanceof MachineBlockEntity there ? there : null;
        this.layout = layout;
        this.pos = pos;
        this.targets = new String[layout.ports()];
        this.targetPorts = new int[layout.ports()];
        data = machine == null ? new SimpleContainerData(HEAD + layout.ports() * PER_PORT) : new Data(machine);
        addDataSlots(data);
        Container items = machine == null ? new SimpleContainer(layout.size()) : machine;
        for (int port = 0; port < layout.ports(); port++) {
            int y = wellTop(layout, port) + SLOT_ROW;
            if (layout.tools() > 0) addSlot(new MachineSlot(items, layout.tool(port), TOOL_X, y, port));
            for (int i = 0; i < layout.inputs(); i++) addSlot(new MachineSlot(items, layout.input(port, i), inputX(layout, i), y, port));
            for (int i = 0; i < layout.outputs(); i++) addSlot(new MachineSlot(items, layout.output(port, i), outputX(layout, i), y, port));
        }
        ownSlots = slots.size();
        addStandardInventorySlots(inventory, DeviceMenu.INVENTORY_X, inventoryY(layout));
    }
    public MachineBlockEntity machine() { return machine; }

    /** A machine slot: the machine's rules decide what goes in, the same on both sides, with the tool the slot's port holds. */
    private final class MachineSlot extends Slot {
        private final int port;
        MachineSlot(Container container, int index, int x, int y, int port) { super(container, index, x, y); this.port = port; }
        /** A tabbed screen draws and clicks only the shown port's slots. */
        @Override public boolean isActive() { return machine != null || !tabbed(layout) || port == shown; }
        boolean shown() { return !tabbed(layout) || port == shown; }
        @Override public boolean mayPlace(ItemStack stack) {
            // A hidden port takes nothing: a drag begun on another tab does not drop into it.
            if (layout.kindOf(getContainerSlot()) == 2 || !shown()) return false;
            if (rules == null) return true;
            int slot = getContainerSlot();
            if (layout.kindOf(slot) == 0) return rules.isTool(stack);
            var tool = layout.tools() > 0 ? container.getItem(layout.tool(port)) : ItemStack.EMPTY;
            return rules.acceptsWith(tool, slot % layout.perPort() - layout.tools(), stack);
        }
        /** A hidden port's slots give nothing up: no double-click or shift-double-click reaches them. */
        @Override public boolean mayPickup(Player player) { return shown(); }
        @Override public int getMaxStackSize() { return layout.kindOf(getContainerSlot()) == 0 ? 1 : super.getMaxStackSize(); }
    }

    public boolean cabled() { return (data.get(0) & 1) != 0; }
    public boolean powered() { return (data.get(0) & 2) != 0; }
    public String address() {
        if ((data.get(0) & 4) == 0) return "";
        return new Ipv4Address((data.get(1) << 16) | (data.get(2) & 65535)).toString();
    }
    public boolean lanCabled() { return (data.get(0) & 8) != 0; }
    public Optional<Ipv4Subnet> lanSubnet() {
        int prefix = data.get(3) - 1;
        if (prefix < 0) return Optional.empty();
        return Ipv4Subnet.containing(new Ipv4Address((data.get(4) << 16) | (data.get(5) & 65535)), prefix);
    }
    /** How far the piece on {@code port} has come, in thousandths. */
    public int progress(int port) { return data.get(HEAD + port * PER_PORT); }
    public TransferStatus status(int port) { return TransferStatus.byOrdinal(data.get(HEAD + port * PER_PORT + 1)); }
    public Optional<Service> service(int port) {
        int service = data.get(HEAD + port * PER_PORT + 2) - 1;
        return service < 0 || service >= Service.values().length ? Optional.empty() : Optional.of(Service.values()[service]);
    }

    private static final class Data implements ContainerData {
        private final MachineBlockEntity machine;
        private LanSummary lan = LanSummary.UNPLUGGED;
        private long refreshed = Long.MIN_VALUE;
        Data(MachineBlockEntity machine) { this.machine = machine; }
        @Override public int get(int index) {
            if (index < HEAD) {
                long second = machine.getLevel().getGameTime() / 20;
                if (second != refreshed) {
                    refreshed = second;
                    lan = LanSummary.of(machine, Direction.NORTH);
                }
                var ip = machine.address(Direction.NORTH);
                int bits = ip.map(Ipv4Address::bits).orElse(0);
                int network = lan.subnet().map(subnet -> subnet.network().bits()).orElse(0);
                return switch (index) {
                    case 0 -> (machine.cabled() ? 1 : 0) | (machine.powered() ? 2 : 0) | (ip.isPresent() ? 4 : 0) | (lan.cabled() ? 8 : 0);
                    case 1 -> bits >>> 16;
                    case 2 -> bits & 65535;
                    case 3 -> lan.subnet().map(subnet -> subnet.prefix() + 1).orElse(0);
                    case 4 -> network >>> 16;
                    default -> network & 65535;
                };
            }
            int port = (index - HEAD) / PER_PORT;
            return switch ((index - HEAD) % PER_PORT) {
                case 0 -> machine.core().progress(port);
                case 1 -> machine.status(port).ordinal();
                default -> machine.statusService(port).map(service -> service.ordinal() + 1).orElse(0);
            };
        }
        @Override public void set(int index, int value) {}
        @Override public int getCount() { return HEAD + machine.layout().ports() * PER_PORT; }
    }

    @Override public boolean stillValid(Player player) { return machine == null || Container.stillValidBlockEntity(machine, player); }
    /** A tab on the screen: button {@code n} shows port {@code n}. */
    @Override public boolean clickMenuButton(Player player, int button) {
        if (!tabbed(layout) || button < 0 || button >= layout.ports()) return false;
        shown = button;
        return true;
    }
    /** A double-click gathers from the shown port only: the hidden ports keep their materials and results. */
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return (!(slot instanceof MachineSlot machineSlot) || machineSlot.shown()) && super.canTakeItemForPickAll(stack, slot);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || slot instanceof MachineSlot machineSlot && !machineSlot.shown()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < ownSlots) moved = moveItemStackTo(stack, ownSlots, slots.size(), true);
        else {
            moved = false;
            // Into the first tool or material slot that takes it, as the machine decides; on a tabbed screen, of the shown port.
            for (int i = 0; i < ownSlots && !stack.isEmpty(); i++) {
                if (((MachineSlot) slots.get(i)).shown() && slots.get(i).mayPlace(stack) && moveItemStackTo(stack, i, i + 1, false)) moved = true;
            }
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }
}
