package com.asagistudio.caac.block.transport;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.network.transfer.Pacer;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import com.asagistudio.caac.power.PowerSettings;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * What a Simple Item Importer and Exporter share: one address like a PC, power from their LAN's router, a buffer of
 * {@link TransferSettings#BUFFER_SLOTS} slots, and the block behind them, which they move items with at the Simple
 * speed of {@link TransferSettings#SIMPLE_INTERVAL} ticks an item while their LAN has power.
 */
public abstract class TransportPlateEntity extends NetworkDeviceEntity {
    protected final SimpleContainer buffer = new SimpleContainer(TransferSettings.BUFFER_SLOTS) {
        @Override public void setChanged() { TransportPlateEntity.this.setChanged(); }
    };
    private final Pacer pacer = new Pacer();
    private TransferStatus status = TransferStatus.IDLE;
    /** The application whose state the status names (which one is full), or empty. */
    private Optional<Service> statusService = Optional.empty();

    protected TransportPlateEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public int powerUse() { return PowerSettings.TRANSPORT_PLATE_USE; }
    /** The plate's back is the block it sticks to: no cable plugs in there. */
    @Override public boolean connected(Direction face) { return face != back() && super.connected(face); }

    public Container buffer() { return buffer; }
    public TransferStatus status() { return status; }
    public Optional<Service> statusService() { return statusService; }
    protected void status(TransferStatus status, Optional<Service> service) {
        this.status = status;
        this.statusService = service;
    }
    protected void status(TransferStatus status) { status(status, Optional.empty()); }

    /** The way from the plate to the block it sticks to. */
    public Direction back() { return getBlockState().getValue(BlockStateProperties.FACING).getOpposite(); }
    /** The block the plate sticks to. */
    public BlockPos attached() { return getBlockPos().relative(back()); }
    /** The item slots of the block it sticks to, as seen through the face it sticks to; none for a block without them. */
    protected ResourceHandler<ItemResource> attachedSlots() {
        if (level == null || !level.hasChunkAt(attached())) return null;
        return level.getCapability(Capabilities.Item.BLOCK, attached(), back().getOpposite());
    }
    /** Whether the LAN's router powers the plate, as its lamp shows. The lamp lags a cut cable by a few seconds. */
    public boolean powered() { return getBlockState().getValue(NetworkDeviceBlock.LIT); }
    /** How many times the plate has asked its LAN for power: tests read it to see that idle plates never ask. */
    private int supplyChecks;
    public int supplyChecks() { return supplyChecks; }
    /**
     * Whether a running router powers the plate right now, asked of its LAN rather than read from the lamp: items stop
     * the moment its cable is cut. Moves ask this only when they have an item to move, right before moving it; when
     * the answer is no, the status says so.
     */
    protected boolean supplied() {
        supplyChecks++;
        if (CableNetwork.poweredAt(this)) return true;
        status(TransferStatus.NO_POWER);
        return false;
    }

    @Override public void serverTick() {
        super.serverTick();
        if (!overflow.isEmpty()) dropOverflow();
        if (!powered()) { status(TransferStatus.NO_POWER); return; }
        if (pacer.tick(TransferSettings.SIMPLE_INTERVAL)) move();
    }
    /** Moves one item, or sets the status that says why not. */
    protected abstract void move();

    /** Slots for other mods' pipes and hoppers, on every face: an importer takes items in, an exporter gives them out. */
    public ResourceHandler<ItemResource> pipeSlots(boolean insert) {
        return new DelegatingResourceHandler<>(VanillaContainerWrapper.of(buffer)) {
            @Override public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                return insert ? super.insert(index, resource, amount, transaction) : 0;
            }
            @Override public int insert(ItemResource resource, int amount, TransactionContext transaction) {
                return insert ? super.insert(resource, amount, transaction) : 0;
            }
            @Override public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                return insert ? 0 : super.extract(index, resource, amount, transaction);
            }
            @Override public int extract(ItemResource resource, int amount, TransactionContext transaction) {
                return insert ? 0 : super.extract(resource, amount, transaction);
            }
        };
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (overflow.isEmpty()) ContainerHelper.saveAllItems(out.child("buffer"), buffer.getItems());
        else {
            // Saved again before its first tick: keep the older items in the slots after the buffer's.
            var all = net.minecraft.core.NonNullList.withSize(buffer.getContainerSize() + overflow.size(), net.minecraft.world.item.ItemStack.EMPTY);
            for (int slot = 0; slot < buffer.getContainerSize(); slot++) all.set(slot, buffer.getItem(slot));
            for (int i = 0; i < overflow.size(); i++) all.set(buffer.getContainerSize() + i, overflow.get(i));
            ContainerHelper.saveAllItems(out.child("buffer"), all);
        }
    }
    /** Slots a plate saved before its buffer shrank to {@link TransferSettings#BUFFER_SLOTS}. */
    private static final int OLD_BUFFER_SLOTS = 9;
    /** Items loaded from an older, larger buffer that did not fit: they drop on top of the plate on its next tick. */
    private final java.util.List<net.minecraft.world.item.ItemStack> overflow = new java.util.ArrayList<>();

    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        buffer.getItems().clear();
        overflow.clear();
        var saved = net.minecraft.core.NonNullList.withSize(OLD_BUFFER_SLOTS, net.minecraft.world.item.ItemStack.EMPTY);
        ContainerHelper.loadAllItems(in.childOrEmpty("buffer"), saved);
        for (int slot = 0; slot < saved.size(); slot++) {
            var stack = saved.get(slot);
            if (stack.isEmpty()) continue;
            if (slot < buffer.getContainerSize()) buffer.getItems().set(slot, stack);
            else overflow.add(stack);
        }
    }
    /** Puts what an older buffer held beyond the slots it has now back in where it fits, and drops the rest above. */
    private void dropOverflow() {
        for (var stack : overflow) {
            var left = buffer.addItem(stack);
            if (!left.isEmpty()) Containers.dropItemStack(level, getBlockPos().getX() + 0.5, getBlockPos().getY() + 1.05, getBlockPos().getZ() + 0.5, left);
        }
        overflow.clear();
        setChanged();
    }
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        Containers.dropContents(level, pos, buffer);
        for (var stack : overflow) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
        overflow.clear();
    }
}
