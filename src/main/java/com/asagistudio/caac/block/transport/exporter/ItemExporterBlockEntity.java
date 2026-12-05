package com.asagistudio.caac.block.transport.exporter;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.transport.TransportPlateEntity;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.transfer.ItemReceiver;
import com.asagistudio.caac.network.transfer.TransferRule;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Simple Item Exporter. Items sent to its address on port 0 land in its buffer; what does not fit drops on top of
 * it, and the screen counts what dropped. Every {@link com.asagistudio.caac.network.transfer.TransferSettings#SIMPLE_INTERVAL}
 * ticks it puts one item from the buffer into the block it sticks to, through that face (on top of a furnace its
 * input, on its side its fuel). Pipes may pull from the buffer. It does not fetch items itself.
 */
public final class ItemExporterBlockEntity extends TransportPlateEntity implements ServiceHost {
    /** The Simple Exporter receives on port 0 only. */
    public static final int PORT = 0;
    private int dropped;
    private final ItemReceiver receiver = new ItemReceiver() {
        @Override public boolean hasRoom(ItemStack item) { return buffer.canAddItem(item); }
        @Override public void receive(ItemStack item) {
            var left = buffer.addItem(item);
            if (TransferRule.land(left.isEmpty()) == TransferRule.Landing.DROPPED) drop(left);
        }
        @Override public boolean keepsData() { return false; }
    };

    public ItemExporterBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.EXPORTER_ENTITY.get(), pos, state); }

    @Override public int menuKind() { return 5; }
    @Override public int servicePorts() { return 1; }
    @Override public Optional<Service> service(int port) { return port == PORT ? Optional.of(Service.EXPORTER) : Optional.empty(); }
    @Override public Optional<ItemReceiver> receiver(int port) { return port == PORT ? Optional.of(receiver) : Optional.empty(); }
    /** How many items have dropped above it because its buffer was full. */
    public int dropped() { return dropped; }

    /** Drops an item on top of the exporter, where its overflow gathers. */
    private void drop(ItemStack item) {
        if (level == null) return;
        var pos = getBlockPos();
        var entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, item);
        entity.setDeltaMovement(0, 0, 0);
        level.addFreshEntity(entity);
        dropped += item.getCount();
        setChanged();
    }

    @Override protected void move() {
        var slots = attachedSlots();
        if (slots == null) { status(TransferStatus.NO_BLOCK); return; }
        // Nothing to put in: the LAN is not asked for power.
        if (buffer.isEmpty()) { status(TransferStatus.IDLE); return; }
        if (!supplied()) return;
        for (int slot = 0; slot < buffer.getContainerSize(); slot++) {
            var item = buffer.getItem(slot);
            if (item.isEmpty()) continue;
            if (ResourceHandlerUtil.insertStacking(slots, ItemResource.of(item), 1, null) == 1) {
                buffer.removeItem(slot, 1);
                status(TransferStatus.SENDING);
                return;
            }
        }
        status(TransferStatus.BLOCKED);
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("dropped", dropped);
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        dropped = in.getIntOr("dropped", 0);
    }
}
