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
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * What the Simple Item and Liquid Importers and Exporters share: one address like a PC, power from their LAN's router,
 * a buffer (items in {@link ItemPlateEntity}, liquid in {@link LiquidPlateEntity}), and the block behind them, which
 * they move data with at the Simple speed of one send every {@link TransferSettings#SIMPLE_INTERVAL} ticks while their
 * LAN has power.
 */
public abstract class TransportPlateEntity extends NetworkDeviceEntity {
    private final Pacer pacer = new Pacer();
    private TransferStatus status = TransferStatus.IDLE;
    /** The application whose state the status names (which one is full), or empty. */
    private Optional<Service> statusService = Optional.empty();

    protected TransportPlateEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public int powerUse() { return PowerSettings.TRANSPORT_PLATE_USE; }
    /** The plate's back is the block it sticks to: no cable plugs in there. */
    @Override public boolean connected(Direction face) { return face != back() && super.connected(face); }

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
    /** Whether the block the plate sticks to is loaded. */
    protected boolean attachedLoaded() { return level != null && level.hasChunkAt(attached()); }
    /** Whether the LAN's router powers the plate, as its lamp shows. The lamp lags a cut cable by a few seconds. */
    public boolean powered() { return getBlockState().getValue(NetworkDeviceBlock.LIT); }
    /** How many times the plate has asked its LAN for power: tests read it to see that idle plates never ask. */
    private int supplyChecks;
    public int supplyChecks() { return supplyChecks; }
    /**
     * Whether a running router powers the plate right now, asked of its LAN rather than read from the lamp: data stops
     * the moment its cable is cut. Moves ask this only when they have something to move, right before moving it; when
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
        if (!powered()) { status(TransferStatus.NO_POWER); return; }
        if (pacer.tick(TransferSettings.SIMPLE_INTERVAL)) move();
    }
    /** Moves one send's worth, or sets the status that says why not. */
    protected abstract void move();
}
