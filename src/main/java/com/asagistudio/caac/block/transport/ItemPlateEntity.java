package com.asagistudio.caac.block.transport;

import com.asagistudio.caac.network.transfer.TransferSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** A Simple Item Importer or Exporter: a buffer of {@link TransferSettings#BUFFER_SLOTS} item slots, and items one at a time. */
public abstract class ItemPlateEntity extends TransportPlateEntity {
    protected final SimpleContainer buffer = new SimpleContainer(TransferSettings.BUFFER_SLOTS) {
        @Override public void setChanged() { ItemPlateEntity.this.setChanged(); }
    };

    protected ItemPlateEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    public Container buffer() { return buffer; }

    /** The item slots of the block it sticks to, as seen through the face it sticks to; none for a block without them. */
    protected ResourceHandler<ItemResource> attachedSlots() {
        if (!attachedLoaded()) return null;
        return level.getCapability(Capabilities.Item.BLOCK, attached(), back().getOpposite());
    }

    @Override public void serverTick() {
        if (!overflow.isEmpty()) dropOverflow();
        super.serverTick();
    }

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
            var all = NonNullList.withSize(buffer.getContainerSize() + overflow.size(), ItemStack.EMPTY);
            for (int slot = 0; slot < buffer.getContainerSize(); slot++) all.set(slot, buffer.getItem(slot));
            for (int i = 0; i < overflow.size(); i++) all.set(buffer.getContainerSize() + i, overflow.get(i));
            ContainerHelper.saveAllItems(out.child("buffer"), all);
        }
    }
    /** Slots a plate saved before its buffer shrank to {@link TransferSettings#BUFFER_SLOTS}. */
    private static final int OLD_BUFFER_SLOTS = 9;
    /** Items loaded from an older, larger buffer that did not fit: they drop on top of the plate on its next tick. */
    private final List<ItemStack> overflow = new ArrayList<>();

    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        buffer.getItems().clear();
        overflow.clear();
        var saved = NonNullList.withSize(OLD_BUFFER_SLOTS, ItemStack.EMPTY);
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
