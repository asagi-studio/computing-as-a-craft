package com.asagistudio.caac.block.battery;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.menu.BatteryMenu;
import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.power.SimpleBatteryCore;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Simple Battery. It has no settings and no address. Like a generator it plugs into LAN cables on any face without
 * joining them: it passes power, not data. The generators on its cables charge it with what their routers have no
 * room for, and the routers on its cables draw on it for what their generators leave short. Other mods' pipes do not
 * plug into it. Batteries never charge each other.
 */
public final class BatteryBlockEntity extends NetworkDeviceEntity {
    private final SimpleBatteryCore core = new SimpleBatteryCore(PowerSettings.BATTERY_CAPACITY, PowerSettings.BATTERY_RATE);
    /** When each generator last charged it, and each router last drew on it, by game time. */
    private final Map<BlockPos, Long> generators = new HashMap<>();
    private final Map<BlockPos, Long> routers = new HashMap<>();

    public BatteryBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.BATTERY_ENTITY.get(), pos, state); }

    public SimpleBatteryCore core() { return core; }
    private long now() { return level == null ? 0 : level.getGameTime(); }

    /** A battery does not join its cables: every face is a LAN of its own. */
    @Override public Direction nic(Direction face) { return face; }
    /** It is no host: it neither answers nor sends, so it does not make a LAN with two routers a LAN with hosts. */
    @Override public boolean networkHost() { return false; }

    /** What a generator may still put in this tick. */
    public int chargeRoom() { return core.chargeRoom(now()); }
    /** What a router may still take this tick. */
    public int available() { return core.available(now()); }
    /** The generator at {@code generator} charges it with up to {@code amount}; answers what it took. */
    public int charge(BlockPos generator, int amount) {
        int taken = core.charge(amount, now());
        if (taken > 0) {
            generators.put(generator.immutable(), now());
            setChanged();
        }
        return taken;
    }
    /** The router at {@code router} draws up to {@code amount}; answers what it gave. */
    public int discharge(BlockPos router, int amount) {
        int given = core.discharge(amount, now());
        if (given > 0) {
            routers.put(router.immutable(), now());
            setChanged();
        }
        return given;
    }
    /** How many generators charged it lately. */
    public int chargingGenerators() { return recent(generators); }
    /** How many routers drew on it lately. */
    public int poweredRouters() { return recent(routers); }
    private int recent(Map<BlockPos, Long> seen) {
        long now = now();
        return (int)seen.values().stream().filter(at -> now - at <= PowerSettings.WINDOW).count();
    }

    @Override public void serverTick() {
        super.serverTick();
        core.tick();
        if (onPowerBeat()) {
            long now = now();
            generators.values().removeIf(at -> now - at > PowerSettings.WINDOW);
            routers.values().removeIf(at -> now - at > PowerSettings.WINDOW);
        }
        var state = getBlockState();
        if (state.hasProperty(BatteryBlock.CHARGE) && state.getValue(BatteryBlock.CHARGE) != core.lamps())
            level.setBlock(getBlockPos(), state.setValue(BatteryBlock.CHARGE, core.lamps()), Block.UPDATE_CLIENTS);
    }

    /** Its screen shows the charge and where power goes; there is nothing to set. */
    @Override public void open(ServerPlayer player, Direction face) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new BatteryMenu(id, inventory, this),
                getBlockState().getBlock().getName()));
    }

    /** The item a broken battery drops keeps its power keeps its power. */
    @Override protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (core.stored() > 0) components.set(com.asagistudio.caac.item.ModItems.STORED_ENERGY.get(), core.stored());
    }
    /** ... and a placed one gets it back. */
    @Override protected void applyImplicitComponents(net.minecraft.core.component.DataComponentGetter components) {
        super.applyImplicitComponents(components);
        core.load(Math.min(core.capacity(), components.getOrDefault(com.asagistudio.caac.item.ModItems.STORED_ENERGY.get(), 0)));
    }
    @Override public void removeComponentsFromTag(ValueOutput out) {
        super.removeComponentsFromTag(out);
        out.discard("stored");
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("stored", core.stored());
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        core.load(in.getIntOr("stored", 0));
    }
}
