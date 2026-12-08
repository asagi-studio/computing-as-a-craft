package com.asagistudio.caac.block.transport;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * A Simple Liquid Importer or Exporter: one buffer of {@link #BUFFER_MB} mB for one kind of liquid, which other mods'
 * pipes may fill (importer) or drain (exporter), and liquid moved one send of up to 1,000 mB at a time. Liquid is
 * never dropped: what does not fit stays where it is. Breaking the plate loses what its buffer held.
 */
public abstract class LiquidPlateEntity extends TransportPlateEntity {
    /** The buffer holds four buckets. */
    public static final int BUFFER_MB = 4_000;
    protected final FluidStacksResourceHandler buffer = new FluidStacksResourceHandler(1, BUFFER_MB) {
        @Override protected void onContentsChanged(int index, FluidStack previous) { LiquidPlateEntity.this.setChanged(); }
    };

    protected LiquidPlateEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    public FluidResource bufferLiquid() { return buffer.getResource(0); }
    public int bufferAmount() { return (int) buffer.getAmountAsLong(0); }
    /** Puts {@code amount} mB of {@code liquid} in the buffer outright: for tests. */
    public void setBuffer(FluidResource liquid, int amount) { buffer.set(0, amount == 0 ? FluidResource.EMPTY : liquid, amount); }

    /** How many mB of {@code liquid}, up to {@code most}, the buffer has room for. */
    protected int bufferRoom(FluidResource liquid, int most) {
        try (var tx = Transaction.openRoot()) { return buffer.insert(0, liquid, most, tx); }
    }
    /** Fills the buffer with up to {@code most} mB of {@code liquid}; answers how much went in. */
    protected int fillBuffer(FluidResource liquid, int most) {
        try (var tx = Transaction.openRoot()) {
            int filled = buffer.insert(0, liquid, most, tx);
            tx.commit();
            return filled;
        }
    }
    /** Takes up to {@code most} mB out of the buffer; answers how much came out. */
    protected int drainBuffer(int most) {
        var liquid = bufferLiquid();
        if (liquid.isEmpty()) return 0;
        try (var tx = Transaction.openRoot()) {
            int drained = buffer.extract(0, liquid, most, tx);
            tx.commit();
            return drained;
        }
    }

    /** The liquid handler of the block it sticks to, as seen through the face it sticks to; none for a block without one. */
    protected ResourceHandler<FluidResource> attachedTanks() {
        if (!attachedLoaded()) return null;
        return level.getCapability(Capabilities.Fluid.BLOCK, attached(), back().getOpposite());
    }

    /** The buffer for other mods' pipes, on every face: an importer takes liquid in, an exporter gives it out. */
    public ResourceHandler<FluidResource> pipeTank(boolean insert) {
        return new DelegatingResourceHandler<>(buffer) {
            @Override public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
                return insert ? super.insert(index, resource, amount, transaction) : 0;
            }
            @Override public int insert(FluidResource resource, int amount, TransactionContext transaction) {
                return insert ? super.insert(resource, amount, transaction) : 0;
            }
            @Override public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
                return insert ? 0 : super.extract(index, resource, amount, transaction);
            }
            @Override public int extract(FluidResource resource, int amount, TransactionContext transaction) {
                return insert ? 0 : super.extract(resource, amount, transaction);
            }
        };
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        buffer.serialize(out.child("liquid_buffer"));
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        buffer.set(0, FluidResource.EMPTY, 0);
        buffer.deserialize(in.childOrEmpty("liquid_buffer"));
    }
}
