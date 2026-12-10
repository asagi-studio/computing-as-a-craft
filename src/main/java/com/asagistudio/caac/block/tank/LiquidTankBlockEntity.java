package com.asagistudio.caac.block.tank;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.minecraft.world.entity.player.Player;

/**
 * A Simple Liquid Tank: one kind of liquid, up to {@link #CAPACITY_MB} mB (64 buckets). It has no address and uses no
 * power. A bucket pours in or draws out one bucket a click; other mods' pipes, and liquid importers and exporters stuck
 * to it, fill and drain it on every face. Broken, its liquid stays in the item; placed, the tank gets it back.
 */
public final class LiquidTankBlockEntity extends BlockEntity {
    public static final int CAPACITY_MB = 64_000;
    private final FluidStacksResourceHandler tank = new FluidStacksResourceHandler(1, CAPACITY_MB) {
        @Override protected void onContentsChanged(int index, FluidStack previous) { changed(); }
    };

    public LiquidTankBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.LIQUID_TANK_ENTITY.get(), pos, state); }

    /** The tank for pipes and liquid plates, on every face. */
    public ResourceHandler<FluidResource> tank() { return tank; }
    public FluidResource liquid() { return tank.getResource(0); }
    public int amount() { return (int) tank.getAmountAsLong(0); }
    /** Puts {@code amount} mB of {@code liquid} in outright: for tests. */
    public void set(FluidResource liquid, int amount) { tank.set(0, amount == 0 ? FluidResource.EMPTY : liquid, amount); }

    /** Saved, and drawn again on the client: the liquid's height shows through the glass. */
    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /**
     * One bucket, at most, between the tank and a container in hand (a bucket, another mod's tank). What the container
     * holds decides the way: a container with liquid only pours in (as much as fits, when the tank has less than a
     * bucket of room), and an empty one only draws out. So a full tank never fills the container it was clicked with.
     * Answers what moved, or nothing.
     */
    public FluidStack bucket(ResourceHandler<FluidResource> container, Player player) {
        return holds(container) ? move(container, tank, player, false) : move(tank, container, player, true);
    }
    private static boolean holds(ResourceHandler<FluidResource> container) {
        for (int i = 0; i < container.size(); i++) if (!container.getResource(i).isEmpty() && container.getAmountAsLong(i) > 0) return true;
        return false;
    }
    private FluidStack move(ResourceHandler<FluidResource> from, ResourceHandler<FluidResource> to, Player player, boolean pickup) {
        try (var tx = Transaction.openRoot()) {
            var moved = ResourceHandlerUtil.moveFirst(from, to, liquid -> true, LiquidUnits.SEND_MB, tx);
            if (moved == null || moved.isEmpty()) return FluidStack.EMPTY;
            tx.commit();
            if (level != null) FluidUtil.triggerSoundAndGameEvent(moved.resource(), level, Vec3.atCenterOf(worldPosition), player, pickup);
            return moved.resource().toStack(moved.amount());
        }
    }

    /** "Water: 21,500 / 64,000 mB", or "Empty: 0 / 64,000 mB". */
    public static net.minecraft.network.chat.MutableComponent amountText(FluidResource liquid, int amount) {
        var name = liquid.isEmpty() || amount == 0 ? Component.translatable("caac.liquid.empty") : liquid.toStack(amount).getHoverName();
        return Component.translatable("caac.liquid.tank_amount", name, LiquidUnits.milli(amount), LiquidUnits.milli(CAPACITY_MB));
    }
    public net.minecraft.network.chat.MutableComponent amountText() { return amountText(liquid(), amount()); }

    /** The item a broken tank drops keeps its liquid... */
    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (amount() > 0) components.set(ModItems.LIQUID.get(), SimpleFluidContent.copyOf(liquid().toStack(amount())));
    }
    /** ... and a placed one gets it back. */
    @Override protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        var held = components.getOrDefault(ModItems.LIQUID.get(), SimpleFluidContent.EMPTY).copy();
        tank.set(0, held.isEmpty() ? FluidResource.EMPTY : FluidResource.of(held), held.isEmpty() ? 0 : Math.min(CAPACITY_MB, held.getAmount()));
    }
    @Override public void removeComponentsFromTag(ValueOutput out) {
        super.removeComponentsFromTag(out);
        out.discard("liquid");
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        tank.serialize(out.child("liquid"));
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        // Read into a scratch handler, so a damaged save (no slot, or more than fits) cannot change the tank's one slot of 64 B.
        var saved = new FluidStacksResourceHandler(1, CAPACITY_MB);
        saved.deserialize(in.childOrEmpty("liquid"));
        var liquid = saved.size() > 0 ? saved.getResource(0) : FluidResource.EMPTY;
        int amount = liquid.isEmpty() ? 0 : (int) Math.min(CAPACITY_MB, Math.max(0, saved.getAmountAsLong(0)));
        tank.set(0, amount == 0 ? FluidResource.EMPTY : liquid, amount);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
