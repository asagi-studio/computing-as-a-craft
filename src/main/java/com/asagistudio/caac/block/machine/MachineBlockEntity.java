package com.asagistudio.caac.block.machine;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.menu.MachineMenu;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.network.transfer.DataReceiver;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.ItemTransfer;
import com.asagistudio.caac.network.transfer.Pacer;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Simple FA machine: a network device that works items themselves (a press, a crusher). Like a PC it holds one
 * address and draws power from its LAN's router. Each port has its own slots: a tool that decides what the port
 * makes (a press's mold), the materials, and the results. Items sent over the network to the machine's address at a
 * port join that port's materials, when the port takes them; a material the port cannot work stays with the sender.
 * Each port sends its results on to its own destination, one item every {@link TransferSettings#SIMPLE_INTERVAL}
 * ticks; a port without one keeps them for pipes and hoppers. The player may put items in and take them out too.
 */
public abstract class MachineBlockEntity extends NetworkDeviceEntity implements WorldlyContainer {
    /** How many slots of each kind a port has. */
    public record Layout(int ports, int tools, int inputs, int outputs) {
        public int perPort() { return tools + inputs + outputs; }
        public int size() { return ports * perPort(); }
        public int tool(int port) { return port * perPort(); }
        public int input(int port, int index) { return port * perPort() + tools + index; }
        public int output(int port, int index) { return port * perPort() + tools + inputs + index; }
        public int portOf(int slot) { return slot / perPort(); }
        /** 0 a tool, 1 a material, 2 a result. */
        public int kindOf(int slot) {
            int at = slot % perPort();
            return at < tools ? 0 : at < tools + inputs ? 1 : 2;
        }
    }
    /** One piece of work a port can do now: how many of each material it takes, and what it makes. */
    public record Work(int[] consume, List<ItemStack> results) {}

    /** What an idle machine draws, per tick, to stay on. */
    public static final int IDLE_USE = 1;

    private final Layout layout;
    private final NonNullList<ItemStack> items;
    private final MachineCore core;
    private final Endpoint[] targets;
    private final TransferStatus[] statuses;
    private final Service[] services;
    private final Pacer pacer = new Pacer();

    protected MachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, Layout layout, int duration) {
        super(type, pos, state);
        this.layout = layout;
        this.items = NonNullList.withSize(layout.size(), ItemStack.EMPTY);
        this.core = new MachineCore(layout.ports(), duration);
        this.targets = new Endpoint[layout.ports()];
        Arrays.fill(targets, Endpoint.NONE);
        this.statuses = new TransferStatus[layout.ports()];
        Arrays.fill(statuses, TransferStatus.NO_TARGET);
        this.services = new Service[layout.ports()];
    }

    // ---- What a machine makes: each kind says ----

    /** What the machine draws, per tick, while it works a piece. */
    protected abstract int workUse();
    /** Whether {@code stack} goes in a tool slot. */
    public abstract boolean isTool(ItemStack stack);
    /** Whether the port, with the tools it has now, works {@code stack} as its material number {@code index}. */
    public final boolean accepts(int port, int index, ItemStack stack) { return acceptsWith(tool(port), index, stack); }
    /**
     * Whether a port with {@code tool} works {@code stack} as its material number {@code index}: the rule alone, from
     * nothing but its arguments, so a screen on the client asks it too.
     */
    public abstract boolean acceptsWith(ItemStack tool, int index, ItemStack stack);
    /** The work the port can do with what it holds now, if any. */
    protected abstract Optional<Work> work(int port);
    /**
     * Every set of results a piece of {@code work} may end in: a piece begins only when each fits. Most kinds make
     * just what {@link #work} said; an exposure machine's chips come out good or defective.
     */
    protected List<List<ItemStack>> outcomes(int port, Work work) { return List.of(work.results()); }
    /** What a finished piece makes: what {@link #work} said, unless the kind rolls for it (an exposure machine's yield). */
    protected List<ItemStack> finish(int port, Work work) { return work.results(); }
    /** A line the screen shows beside a port's slots, from the tool in it: what an exposure mask takes. */
    public Optional<net.minecraft.network.chat.Component> hint(ItemStack tool) { return Optional.empty(); }

    public Layout layout() { return layout; }
    public MachineCore core() { return core; }
    public ItemStack tool(int port) { return layout.tools() > 0 ? items.get(layout.tool(port)) : ItemStack.EMPTY; }
    public ItemStack input(int port, int index) { return items.get(layout.input(port, index)); }

    @Override public int powerUse() { return core.drawing() ? workUse() : IDLE_USE; }
    /** Whether the LAN's router powers the machine, as its lamp shows. */
    public boolean powered() { return getBlockState().getValue(NetworkDeviceBlock.LIT); }

    // ---- Working ----

    @Override public void serverTick() {
        super.serverTick();
        // A machine without a cable beside it has no power at once, before its lamp goes out: no piece goes on or begins.
        if (!powered() || !cabled()) {
            if (core.working()) dirty();
            core.stop();
            for (int port = 0; port < layout.ports(); port++) statuses[port] = TransferStatus.NO_POWER;
            return;
        }
        int done = core.tick(port -> port == core.current() && port == startedPort && started != null ? stillReady() : ready(port));
        // The lamp lags a cut cable by up to two power windows: a piece is finished only on power the LAN has now.
        if (done >= 0) {
            if (CableNetwork.poweredAt(this)) complete(done);
            else for (int port = 0; port < layout.ports(); port++) statuses[port] = TransferStatus.NO_POWER;
        }
        noteStarted();
        // The piece's progress is saved: a chunk saved mid-piece is saved again as it comes along.
        if (core.working() || done >= 0) dirty();
        if (pacer.tick(TransferSettings.SIMPLE_INTERVAL)) sendResults();
    }
    /**
     * The piece in work, pinned as it began: its port, what it takes and makes, and the material in each slot it takes
     * from. A material arriving in another slot (a defective chip beside a wafer's silicon) leaves it be; one of its
     * own materials taken out or swapped starts it again from nothing. It is saved with the progress.
     */
    private int startedPort = -1;
    private Work started;
    private final List<net.minecraft.world.item.Item> startedWith = new ArrayList<>();
    private void noteStarted() {
        if (core.began()) pin(core.current(), work(core.current()).orElse(null));
        else if (!core.working()) { startedPort = -1; started = null; }
    }
    /** Pins {@code work} as the piece in work on {@code port}, with the materials the port holds now. */
    private void pin(int port, Work work) {
        startedPort = work == null ? -1 : port;
        started = work;
        startedWith.clear();
        if (work != null) for (int i = 0; i < layout.inputs(); i++) startedWith.add(input(port, i).getItem());
    }
    /** Marks the chunk for saving, without telling the neighbours: only the piece's progress changed. */
    private void dirty() { if (level != null) level.blockEntityChanged(getBlockPos()); }
    /**
     * A slot changed. When it is one the piece in work takes from and its material is no longer the one it began with
     * (or too few are left), the piece is dropped now, not at the next tick, so a save between the two never pairs the
     * new material with the old one's progress.
     */
    private void materialChanged(int slot) {
        if (layout.kindOf(slot) != 1 || layout.portOf(slot) != startedPort || started == null || !core.working()) return;
        if (!takes(slot % layout.perPort() - layout.tools())) core.stop();
    }
    /**
     * Any change the machine is told of (a shift-click that shrinks a stack in place tells only this): a piece in work
     * whose materials are no longer all there is dropped now, before anything can top them up again.
     */
    @Override public void setChanged() {
        if (started != null && core.working()) for (int i = 0; i < layout.inputs(); i++) if (!takes(i)) { core.stop(); break; }
        super.setChanged();
    }
    /** Whether material slot {@code index} of the piece in work still holds what the piece takes from it. */
    private boolean takes(int index) {
        int need = started.consume()[index];
        if (need == 0) return true;
        var held = input(startedPort, index);
        return held.getItem() == startedWith.get(index) && held.getCount() >= need;
    }
    /**
     * Whether the piece in work can go on: its materials are still there. Room for what it makes was checked as it
     * began and is checked again as it is finished; in between the result slots only empty (nothing puts results in
     * but the machine), so each tick need not try them.
     */
    private boolean stillReady() {
        for (int i = 0; i < layout.inputs(); i++) if (!takes(i)) return false;
        return true;
    }
    /** Whether the port has a piece to work and room for what it makes. */
    public boolean ready(int port) { return work(port).filter(work -> fitsAll(port, work)).isPresent(); }
    /** Whether each way {@code work} may end fits the port's result slots. */
    protected boolean fitsAll(int port, Work work) {
        for (var results : outcomes(port, work)) if (!fits(port, results)) return false;
        return true;
    }
    /** Finishes the pinned piece: takes its materials and puts what it makes in the results. */
    private void complete(int port) {
        if (port != startedPort || started == null || !stillReady() || !fitsAll(port, started)) return;
        var work = started;
        for (int i = 0; i < layout.inputs(); i++) items.get(layout.input(port, i)).shrink(work.consume()[i]);
        for (var made : finish(port, work)) insertResult(port, made.copy());
        setChanged();
    }
    /** Whether every result fits the port's result slots together. */
    private boolean fits(int port, List<ItemStack> results) {
        var slots = new ArrayList<ItemStack>();
        for (int i = 0; i < layout.outputs(); i++) slots.add(items.get(layout.output(port, i)).copy());
        for (var made : results) if (!place(slots, made.copy()).isEmpty()) return false;
        return true;
    }
    private void insertResult(int port, ItemStack made) {
        var slots = new ArrayList<ItemStack>();
        for (int i = 0; i < layout.outputs(); i++) slots.add(items.get(layout.output(port, i)));
        place(slots, made);
        for (int i = 0; i < layout.outputs(); i++) items.set(layout.output(port, i), slots.get(i));
    }
    /**
     * Puts {@code made} in {@code slots}: onto stacks of the same item first, then into empty slots, so that one kind
     * never takes two slots while another kind has none. Answers what did not fit.
     */
    static ItemStack place(List<ItemStack> slots, ItemStack made) {
        for (var held : slots) {
            if (made.isEmpty()) break;
            if (held.isEmpty() || !ItemStack.isSameItemSameComponents(held, made)) continue;
            int moved = Math.min(made.getCount(), held.getMaxStackSize() - held.getCount());
            held.grow(moved);
            made.shrink(moved);
        }
        for (int i = 0; i < slots.size() && !made.isEmpty(); i++) {
            if (!slots.get(i).isEmpty()) continue;
            int moved = Math.min(made.getCount(), made.getMaxStackSize());
            slots.set(i, made.copyWithCount(moved));
            made.shrink(moved);
        }
        return made;
    }

    // ---- Sending results on ----

    public Endpoint target(int port) { return targets[port]; }
    public TransferStatus status(int port) { return statuses[port]; }
    public Optional<Service> statusService(int port) { return Optional.ofNullable(services[port]); }
    /** Sets where the port's results go: an address, or a name looked up each time items move. */
    public void setTarget(ServerPlayer player, int port, Destination destination, int appPort) {
        if (port < 0 || port >= layout.ports() || appPort < 0) { if (player != null) message(player, "invalid_port"); return; }
        targets[port] = Endpoint.of(destination, appPort);
        setChanged();
        if (player != null) message(player, "transfer.target_set", destination.text(), Integer.toString(appPort));
    }
    /** Clears where the port's results go: they stay for pipes and hoppers. */
    public void clearTarget(int port) {
        targets[port] = Endpoint.NONE;
        statuses[port] = TransferStatus.NO_TARGET;
        setChanged();
    }
    private void sendResults() {
        Boolean supplied = null;
        for (int port = 0; port < layout.ports(); port++) {
            services[port] = null;
            if (!targets[port].set()) { statuses[port] = TransferStatus.NO_TARGET; continue; }
            if (!hasResults(port)) { statuses[port] = TransferStatus.IDLE; continue; }
            if (supplied == null) supplied = CableNetwork.poweredAt(this);
            if (!supplied) { statuses[port] = TransferStatus.NO_POWER; continue; }
            var to = ItemTransfer.target(this, targets[port]);
            services[port] = to.service();
            if (to.problem() != null) { statuses[port] = to.problem(); continue; }
            var receiver = to.receiver();
            if (!receiver.takesItems()) { statuses[port] = TransferStatus.NO_ITEMS; continue; }
            // One item a turn: the first result the destination takes; one it refuses does not hold back the others.
            statuses[port] = TransferStatus.FULL;
            for (int i = 0; i < layout.outputs(); i++) {
                var held = items.get(layout.output(port, i));
                if (held.isEmpty() || !receiver.offer(held)) continue;
                held.shrink(1);
                statuses[port] = TransferStatus.SENDING;
                setChanged();
                break;
            }
        }
    }
    private boolean hasResults(int port) {
        for (int i = 0; i < layout.outputs(); i++) if (!items.get(layout.output(port, i)).isEmpty()) return true;
        return false;
    }

    // ---- Taking items over the network ----

    /** Items sent to a port join its materials, when the port works them and has room. */
    @Override public Optional<DataReceiver> dataReceiver(int port) {
        if (port < 0 || port >= layout.ports()) return Optional.empty();
        return Optional.of(new DataReceiver() {
            @Override public boolean hasRoom(ItemStack item) { return materialSlot(port, item) >= 0; }
            @Override public void receive(ItemStack item) {
                int slot = materialSlot(port, item);
                if (slot < 0) return;
                var held = items.get(slot);
                if (held.isEmpty()) items.set(slot, item.copyWithCount(1));
                else held.grow(1);
                setChanged();
            }
        });
    }
    /** The material slot of the port that takes one of {@code item} now, or -1. */
    public int materialSlot(int port, ItemStack item) {
        for (int i = 0; i < layout.inputs(); i++) {
            if (!accepts(port, i, item)) continue;
            var held = items.get(layout.input(port, i));
            if (held.isEmpty() || ItemStack.isSameItemSameComponents(held, item) && held.getCount() < held.getMaxStackSize()) return layout.input(port, i);
        }
        return -1;
    }

    // ---- Settings screen ----

    @Override public void open(ServerPlayer player, Direction face) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new MachineMenu(id, inv, this), getBlockState().getBlock().getName()), buf -> {
            buf.writeBlockPos(getBlockPos());
            buf.writeVarInt(layout.ports());
            buf.writeVarInt(layout.tools());
            buf.writeVarInt(layout.inputs());
            buf.writeVarInt(layout.outputs());
            for (int port = 0; port < layout.ports(); port++) {
                buf.writeUtf(targets[port].text());
                buf.writeVarInt(targets[port].port());
            }
        });
    }

    // ---- Slots: players, hoppers and pipes ----

    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        var taken = ContainerHelper.removeItem(items, slot, count);
        if (!taken.isEmpty()) { materialChanged(slot); setChanged(); }
        return taken;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        materialChanged(slot);
        setChanged();
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (layout.kindOf(slot)) {
            case 0 -> isTool(stack);
            case 1 -> accepts(layout.portOf(slot), slot % layout.perPort() - layout.tools(), stack);
            default -> false;
        };
    }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { items.clear(); }
    /** Hoppers and pipes put materials in and take results out, on every face; tools are the player's to change. */
    /**
     * What pipes and hoppers see: materials in, results out, never the tools. Every face is the same; a pipe that
     * names no face gets the same slots and rules (the plain wrapper would hand it every slot, tools included).
     */
    public static net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> pipes(MachineBlockEntity machine, Direction side) {
        return new net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper(machine, side == null ? Direction.UP : side);
    }
    @Override public int[] getSlotsForFace(Direction side) {
        return IntStream.range(0, items.size()).filter(slot -> layout.kindOf(slot) != 0).toArray();
    }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return layout.kindOf(slot) == 1 && canPlaceItem(slot, stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return layout.kindOf(slot) == 2; }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        ContainerHelper.saveAllItems(out.child("items"), items);
        for (int port = 0; port < layout.ports(); port++) targets[port].save(out, "target_" + port);
        var work = core.save();
        out.putInt("work_port", work[0]);
        out.putInt("work_progress", work[1]);
        out.putInt("work_next", work[2]);
        if (started != null && core.working()) {
            out.putIntArray("work_consume", started.consume());
            var made = out.list("work_results", ItemStack.CODEC);
            for (var result : started.results()) made.add(result);
        }
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        items.clear();
        ContainerHelper.loadAllItems(in.childOrEmpty("items"), items);
        for (int port = 0; port < layout.ports(); port++) targets[port] = Endpoint.load(in, "target_" + port);
        core.load(in.getIntOr("work_port", -1), in.getIntOr("work_progress", 0), in.getIntOr("work_next", 0));
        // The piece in work as it began, not what the materials would make now (they may have changed since it began).
        var consume = in.getIntArray("work_consume").filter(c -> c.length == layout.inputs());
        var results = new ArrayList<ItemStack>();
        in.list("work_results", ItemStack.CODEC).ifPresent(list -> list.forEach(results::add));
        if (!core.working()) pin(-1, null);
        else if (consume.isPresent() && !results.isEmpty()) pin(core.current(), new Work(consume.get(), List.copyOf(results)));
        else core.stop();
    }
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        Containers.dropContents(level, pos, this);
    }
}
