package com.asagistudio.caac.block.machine.hand;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity;
import com.asagistudio.caac.menu.HandCrusherMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The Hand Crusher: one material slot and one result slot. A player turns it, by right-clicking the block or with the
 * screen's Turn button; {@link HandCrank#TURNS} turns crush one raw iron, copper or gold (or its ore) into two dusts,
 * as the Simple Crusher does. It needs no power and no address. Hoppers put materials in from above or the sides and
 * take the dust out from below, but they never turn it.
 */
public final class HandCrusherBlockEntity extends BlockEntity implements WorldlyContainer {
    public static final int MATERIAL = 0, RESULT = 1;
    private static final int[] IN = {MATERIAL}, OUT = {RESULT};
    private final NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    private final HandCrank crank = new HandCrank();

    public HandCrusherBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.HAND_CRUSHER_ENTITY.get(), pos, state); }

    public HandCrank crank() { return crank; }

    /** Whether {@code made} goes whole into a result slot holding {@code result}. */
    public static boolean fits(ItemStack result, ItemStack made) {
        if (made.isEmpty()) return false;
        if (result.isEmpty()) return true;
        return ItemStack.isSameItemSameComponents(result, made) && result.getCount() + made.getCount() <= result.getMaxStackSize();
    }
    /** What one turn now would do, without turning: for the screen and the message. */
    public static HandCrank.Turn wouldTurn(ItemStack material, ItemStack result) {
        var made = CrusherBlockEntity.crushed(material);
        if (made.isEmpty()) return HandCrank.Turn.NOTHING;
        return fits(result, made) ? HandCrank.Turn.TURNED : HandCrank.Turn.FULL;
    }

    /**
     * One turn by {@code player}: the arm moves a quarter, with the grindstone's sound and a little stone dust, and the
     * eighth turn crushes the material. A turn that cannot crush tells the player why on the action bar instead.
     */
    public HandCrank.Turn turn(Player player) {
        var made = CrusherBlockEntity.crushed(items.get(MATERIAL));
        var turn = crank.turn(!made.isEmpty(), fits(items.get(RESULT), made));
        switch (turn) {
            case NOTHING -> tell(player, "caac.hand_crusher.empty");
            case FULL -> tell(player, "caac.hand_crusher.full");
            case TURNED, FINISHED -> {
                if (turn == HandCrank.Turn.FINISHED) {
                    items.get(MATERIAL).shrink(1);
                    if (items.get(RESULT).isEmpty()) items.set(RESULT, made);
                    else items.get(RESULT).grow(made.getCount());
                }
                moved();
                setChanged();
            }
        }
        return turn;
    }
    private static void tell(Player player, String key) {
        if (player instanceof ServerPlayer server) server.sendOverlayMessage(Component.translatable(key));
    }
    /** The crank on the front a quarter on, and the sound and dust of the stones. */
    private void moved() {
        if (!(level instanceof ServerLevel server)) return;
        var state = getBlockState();
        if (state.hasProperty(HandCrusherBlock.TURN))
            server.setBlock(worldPosition, state.setValue(HandCrusherBlock.TURN, (state.getValue(HandCrusherBlock.TURN) + 1) % 4), Block.UPDATE_CLIENTS);
        server.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.5F, 0.9F + server.getRandom().nextFloat() * 0.2F);
        // A little stone dust out of the front, where the millstone is drawn.
        var front = state.hasProperty(HandCrusherBlock.FACING) ? state.getValue(HandCrusherBlock.FACING) : Direction.NORTH;
        var center = worldPosition.getCenter().add(front.getStepX() * 0.55, -0.1, front.getStepZ() * 0.55);
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SMOOTH_STONE.defaultBlockState()),
                center.x, center.y, center.z, 4, 0.15, 0.15, 0.15, 0.0);
    }

    /** A player with a material in hand puts as much of it as fits into the material slot; what is left stays in hand. */
    public boolean insert(ItemStack held) {
        if (CrusherBlockEntity.crushed(held).isEmpty()) return false;
        var slot = items.get(MATERIAL);
        if (!slot.isEmpty() && !ItemStack.isSameItemSameComponents(slot, held)) return false;
        int room = (slot.isEmpty() ? held.getMaxStackSize() : slot.getMaxStackSize() - slot.getCount());
        int moved = Math.min(room, held.getCount());
        if (moved <= 0) return false;
        if (slot.isEmpty()) setItem(MATERIAL, held.split(moved));
        else { slot.grow(moved); held.shrink(moved); setChanged(); }
        return true;
    }

    public void open(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new HandCrusherMenu(id, inventory, this), getBlockState().getBlock().getName()));
    }

    // ---- Slots: players and hoppers ----

    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        var taken = ContainerHelper.removeItem(items, slot, count);
        if (taken.isEmpty()) return taken;
        // Taking some of the same material keeps the turns; taking it all starts again.
        if (items.get(slot).isEmpty()) materialChanged(slot);
        setChanged();
        return taken;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) {
        var taken = ContainerHelper.takeItem(items, slot);
        if (!taken.isEmpty()) materialChanged(slot);
        return taken;
    }
    @Override public void setItem(int slot, ItemStack stack) {
        var before = items.get(slot);
        boolean same = ItemStack.isSameItemSameComponents(before, stack);
        items.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        if (!same) materialChanged(slot);
        setChanged();
    }
    /** Another material, or none, starts the turns again: the turns were for the material that was there. */
    private void materialChanged(int slot) {
        if (slot == MATERIAL) crank.reset();
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot == MATERIAL && !CrusherBlockEntity.crushed(stack).isEmpty(); }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { items.clear(); crank.reset(); }
    /** Materials go in from above and the sides; dust comes out below. */
    @Override public int[] getSlotsForFace(Direction side) { return side == Direction.DOWN ? OUT : IN; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return side != Direction.DOWN && canPlaceItem(slot, stack); }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return slot == RESULT && side == Direction.DOWN; }
    /** What pipes see: a pipe that names no face is treated as one above it. */
    public static net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> pipes(HandCrusherBlockEntity crusher, Direction side) {
        return new net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper(crusher, side == null ? Direction.UP : side);
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        ContainerHelper.saveAllItems(out.child("items"), items);
        out.putInt("turns", crank.turns());
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        items.clear();
        ContainerHelper.loadAllItems(in.childOrEmpty("items"), items);
        crank.load(in.getIntOr("turns", 0));
    }
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        Containers.dropContents(level, pos, this);
    }
}
