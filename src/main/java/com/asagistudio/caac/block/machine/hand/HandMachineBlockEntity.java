package com.asagistudio.caac.block.machine.hand;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.menu.HandMachineMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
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
 * A hand machine: one material slot and one result slot. A player turns it by right-clicking the block while sneaking;
 * {@link HandWork#turns()} turns work one material into what its powered machine makes. A turn takes
 * {@link HandCrank#COOLDOWN} ticks, and clicks before then are not taken, but one in its last {@link HandCrank#QUEUE}
 * ticks turns it again as it ends. It needs no power and no address. Hoppers
 * put materials in from above or the sides and take the result out from below, but they never turn it.
 *
 * <p>The client is sent the slots and the crank so its renderer can draw the material, the result and the moving
 * parts.
 */
public final class HandMachineBlockEntity extends BlockEntity implements WorldlyContainer {
    public static final int MATERIAL = 0, RESULT = 1;
    private static final int[] IN = {MATERIAL}, OUT = {RESULT};
    private final NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    private final HandWork work;
    private final HandCrank crank;
    /** One of the material the turns so far are for; kept after the last one is worked, so the client draws it being worked. */
    private ItemStack worked = ItemStack.EMPTY;
    /** On the client: the server's time of the last turn it was told of. */
    private long heardTurnedAt = Long.MIN_VALUE / 2;
    private boolean heard;
    /** On the client: when, by its own steady clock ({@link #clientTicks()}), the last turn began. */
    private double clientStart = Double.NEGATIVE_INFINITY;
    /** On the server: the player whose click came near the end of the last turn, to turn it again as it ends; not saved. */
    private java.lang.ref.WeakReference<Player> queuedBy;

    public HandMachineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.HAND_MACHINE_ENTITY.get(), pos, state);
        work = state.getBlock() instanceof HandMachineBlock block ? block.work() : HandWork.CRUSHER;
        crank = new HandCrank(work.turns());
    }

    public HandWork work() { return work; }
    public HandCrank crank() { return crank; }
    /** The material the turns are for (one of it), or empty. */
    public ItemStack worked() { return worked; }
    /** A clock that only goes forward, in ticks: the client's world time is set back and forth by the server's. */
    private static double clientTicks() { return net.minecraft.util.Util.getMillis() / 50.0; }
    /**
     * The time the client draws the crank at, on the crank's own clock: the server's time of the last turn, plus how
     * long ago the client heard of it by its steady clock. A server that lags, or sets the client's world time back,
     * does not stop the crank or turn it back.
     */
    public double drawTime() { return crank.turnedAt() + Math.max(0, clientTicks() - clientStart); }
    /** Whether the last turn is still going: a click now, with or without a material in hand, is not taken. */
    public boolean busy() { return level != null && crank.busy(level.getGameTime()); }

    /** Whether {@code made} goes whole into a result slot holding {@code result}. */
    public static boolean fits(ItemStack result, ItemStack made) {
        if (made.isEmpty()) return false;
        if (result.isEmpty()) return true;
        return ItemStack.isSameItemSameComponents(result, made) && result.getCount() + made.getCount() <= result.getMaxStackSize();
    }
    /** What one turn now would do with these slots, leaving the time aside: for the screen. */
    public static HandCrank.Turn wouldTurn(HandWork work, ItemStack material, ItemStack result) {
        var made = work.made(material);
        // With nothing left to work, a result slot without room for the next one is still what stops it next.
        if (made.isEmpty()) return !result.isEmpty() && result.getCount() + work.yield() > result.getMaxStackSize() ? HandCrank.Turn.FULL : HandCrank.Turn.NOTHING;
        return fits(result, made) ? HandCrank.Turn.TURNED : HandCrank.Turn.FULL;
    }

    /**
     * One turn by {@code player}: the crank goes a quarter round, with the machine's sound and a little stone dust,
     * and the last turn works the material. A turn that cannot work tells the player why on the action bar instead; a
     * click while the last turn is still going is not taken, and says nothing.
     */
    public HandCrank.Turn turn(Player player) {
        long now = level == null ? 0 : level.getGameTime();
        if (crank.queueable(now) && queuedBy == null && level instanceof ServerLevel server) {
            queuedBy = new java.lang.ref.WeakReference<>(player);
            server.scheduleTick(worldPosition, getBlockState().getBlock(), (int) (crank.endsAt() - now));
            return HandCrank.Turn.QUEUED;
        }
        if (crank.busy(now)) return HandCrank.Turn.BUSY;
        noteMaterial();
        var made = work.made(items.get(MATERIAL));
        // Nothing to work and no room for the next one: what to do first is to take the result out, as the screen says.
        if (made.isEmpty() && wouldTurn(work, items.get(MATERIAL), items.get(RESULT)) == HandCrank.Turn.FULL) {
            tell(player, "caac.hand_machine.full");
            return HandCrank.Turn.FULL;
        }
        var turn = crank.turn(!made.isEmpty(), fits(items.get(RESULT), made), now);
        switch (turn) {
            case BUSY, QUEUED -> {}
            case NOTHING -> tell(player, "caac." + work.id() + ".empty");
            case FULL -> tell(player, "caac.hand_machine.full");
            case TURNED, FINISHED -> {
                if (turn == HandCrank.Turn.FINISHED) {
                    items.get(MATERIAL).shrink(1);
                    if (items.get(RESULT).isEmpty()) items.set(RESULT, made);
                    else items.get(RESULT).grow(made.getCount());
                }
                moved(turn == HandCrank.Turn.FINISHED);
                changed();
            }
        }
        return turn;
    }
    /** As the last turn ends, the click kept near its end turns it again, if its player is still there. */
    public void turnQueued() {
        if (queuedBy == null) return;
        var player = queuedBy.get();
        queuedBy = null;
        if (player != null && !player.isRemoved() && player.isAlive() && Container.stillValidBlockEntity(this, player)) turn(player);
    }
    /** Whether a click is kept to turn it again as the last turn ends. */
    public boolean queued() { return queuedBy != null; }
    private static void tell(Player player, String key) {
        if (player instanceof ServerPlayer server) server.sendOverlayMessage(Component.translatable(key));
    }
    /** The sound and the dust of a turn. */
    private void moved(boolean finished) {
        if (!(level instanceof ServerLevel server)) return;
        SoundEvent sound = switch (work) {
            case CRUSHER -> SoundEvents.GRINDSTONE_USE;
            case PRESS -> finished ? SoundEvents.ANVIL_LAND : SoundEvents.WOOD_HIT;
            case WIRE_DRAWER -> finished ? SoundEvents.CHAIN_PLACE : SoundEvents.WOOD_HIT;
        };
        float volume = work == HandWork.CRUSHER ? 0.5F : finished ? 0.3F : 0.6F;
        server.playSound(null, worldPosition, sound, SoundSource.BLOCKS, volume, 0.9F + server.getRandom().nextFloat() * 0.2F);
        var center = worldPosition.getCenter();
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SMOOTH_STONE.defaultBlockState()),
                center.x, worldPosition.getY() + 0.45, center.z, 4, 0.3, 0.02, 0.3, 0.0);
    }

    /** A player with a material in hand puts as much of it as fits into the material slot; what is left stays in hand. */
    public boolean insert(ItemStack held) {
        if (work.made(held).isEmpty()) return false;
        var slot = items.get(MATERIAL);
        if (!slot.isEmpty() && !ItemStack.isSameItemSameComponents(slot, held)) return false;
        int room = (slot.isEmpty() ? held.getMaxStackSize() : slot.getMaxStackSize() - slot.getCount());
        int moved = Math.min(room, held.getCount());
        if (moved <= 0) return false;
        if (slot.isEmpty()) setItem(MATERIAL, held.split(moved));
        else { slot.grow(moved); held.shrink(moved); changed(); }
        return true;
    }

    public void open(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new HandMachineMenu(id, inventory, this), getBlockState().getBlock().getName()),
                buf -> buf.writeEnum(work));
    }

    /** Saved, and sent to the client so it draws what is in it now. */
    private void changed() { setChanged(); }
    /** Every change, a screen's slot changed in place too, is sent to the client: the coil and the bed show what is in it. */
    @Override public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- Slots: players and hoppers ----

    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        var taken = ContainerHelper.removeItem(items, slot, count);
        if (taken.isEmpty()) return taken;
        // Taking some of the same material keeps the turns; taking it all starts again.
        if (slot == MATERIAL) noteMaterial();
        changed();
        return taken;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) {
        var taken = ContainerHelper.takeItem(items, slot);
        if (slot == MATERIAL) noteMaterial();
        return taken;
    }
    @Override public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        if (slot == MATERIAL) noteMaterial();
        changed();
    }
    /**
     * Another material, or none, starts the turns again: the turns were for the material that was there. Taking some of
     * the same keeps them. The slot is looked at as it is now, not as it was: a shift-click empties the stack in the
     * slot before it sets the slot empty.
     */
    private void noteMaterial() {
        var now = items.get(MATERIAL);
        // While the turn that worked the last one goes, the client still draws it: keep it until the turn is done.
        boolean showing = crank.finished() && busy();
        if (now.isEmpty()) {
            if (!worked.isEmpty()) { crank.reset(); if (!showing) worked = ItemStack.EMPTY; }
        } else if (!ItemStack.isSameItemSameComponents(now, worked)) {
            crank.reset();
            if (!showing) worked = now.copyWithCount(1);
        }
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot == MATERIAL && !work.made(stack).isEmpty(); }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { items.clear(); crank.reset(); worked = ItemStack.EMPTY; }
    /** Materials go in from above and the sides; the result comes out below. */
    @Override public int[] getSlotsForFace(Direction side) { return side == Direction.DOWN ? OUT : IN; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return side != Direction.DOWN && canPlaceItem(slot, stack); }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return slot == RESULT && side == Direction.DOWN; }
    /** What pipes see: a pipe that names no face is treated as one above it. */
    public static net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> pipes(HandMachineBlockEntity machine, Direction side) {
        return new net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper(machine, side == null ? Direction.UP : side);
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        ContainerHelper.saveAllItems(out.child("items"), items);
        out.putInt("turns", crank.turns());
        out.putInt("quarters", crank.quarters());
        out.putLong("turned_at", crank.turnedAt());
        out.putBoolean("finished", crank.finished());
        if (!worked.isEmpty()) out.store("worked", ItemStack.CODEC, worked);
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        items.clear();
        ContainerHelper.loadAllItems(in.childOrEmpty("items"), items);
        long turnedAt = in.getLongOr("turned_at", Long.MIN_VALUE / 2);
        var loaded = in.read("worked", ItemStack.CODEC).orElse(items.get(MATERIAL).isEmpty() ? ItemStack.EMPTY : items.get(MATERIAL).copyWithCount(1));
        boolean client = level != null && level.isClientSide();
        boolean sameTurn = heard && turnedAt == heardTurnedAt;
        // The client still draws the last turn working what it worked: a later word of the next material (sent after
        // the turn was done on the server, heard while it is still drawn here) does not change it.
        boolean drawing = client && sameTurn && crank.finished() && crank.progress(drawTime()) < 1;
        // The client times a turn by its own steady clock, from when it hears of it, as far along as the server said
        // when it sent the word (its time then, "sent_at"): a lagging server, or a world time set back and forth, does
        // not make the crank jump, and a turn done before the chunk came is not played again.
        if (!sameTurn) {
            long sentAt = in.getLongOr("sent_at", level != null ? level.getGameTime() : Long.MAX_VALUE / 2);
            clientStart = clientTicks() - Math.max(0, sentAt - turnedAt);
        }
        heardTurnedAt = turnedAt;
        heard = true;
        crank.load(in.getIntOr("turns", 0), in.getIntOr("quarters", 0), turnedAt, in.getBooleanOr("finished", false));
        if (!drawing) worked = loaded;
    }
    /** What the client is sent: what is saved, and the server's time as it sends it. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = saveCustomOnly(registries);
        if (level != null) tag.putLong("sent_at", level.getGameTime());
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        Containers.dropContents(level, pos, this);
    }
}
