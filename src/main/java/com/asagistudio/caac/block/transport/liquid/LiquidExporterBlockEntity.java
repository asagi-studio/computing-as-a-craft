package com.asagistudio.caac.block.transport.liquid;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.transport.LiquidPlateEntity;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.transfer.DataReceiver;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * A Simple Liquid Exporter. Liquid sent to its address on port 0 lands in its buffer, only as much as fits: unlike the
 * Item Exporter, it never overflows, so a sender keeps what has no room. Every
 * {@link com.asagistudio.caac.network.transfer.TransferSettings#SIMPLE_INTERVAL} ticks it pours up to
 * {@link LiquidUnits#SEND_MB} mB from the buffer into the block it sticks to, through that face. Pipes may drain the buffer.
 */
public final class LiquidExporterBlockEntity extends LiquidPlateEntity implements ServiceHost {
    /** The Simple Liquid Exporter receives on port 0 only. */
    public static final int PORT = 0;
    private final DataReceiver receiver = new DataReceiver() {
        @Override public boolean hasRoom(ItemStack item) { return false; }
        @Override public void receive(ItemStack item) {}
        @Override public boolean takesItems() { return false; }
        @Override public boolean takesLiquids() { return true; }
        @Override public int liquidRoom(FluidResource liquid, int most) { return bufferRoom(liquid, most); }
        @Override public int receiveLiquid(FluidResource liquid, int most) { return fillBuffer(liquid, most); }
    };

    public LiquidExporterBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.LIQUID_EXPORTER_ENTITY.get(), pos, state); }

    @Override public int menuKind() { return 7; }
    @Override public int servicePorts() { return 1; }
    @Override public Optional<Service> service(int port) { return port == PORT ? Optional.of(Service.LIQUID_EXPORTER) : Optional.empty(); }
    @Override public Optional<DataReceiver> receiver(int port) { return port == PORT ? Optional.of(receiver) : Optional.empty(); }

    @Override protected void move() {
        var tanks = attachedTanks();
        if (tanks == null) { status(TransferStatus.NO_BLOCK); return; }
        // Nothing to pour: the LAN is not asked for power.
        if (bufferAmount() == 0) { status(TransferStatus.IDLE); return; }
        if (!supplied()) return;
        var liquid = bufferLiquid();
        int poured;
        try (var tx = Transaction.openRoot()) {
            poured = tanks.insert(liquid, Math.min(LiquidUnits.SEND_MB, bufferAmount()), tx);
            tx.commit();
        }
        if (poured <= 0) { status(TransferStatus.BLOCKED); return; }
        drainBuffer(poured);
        status(TransferStatus.SENDING);
    }
}
