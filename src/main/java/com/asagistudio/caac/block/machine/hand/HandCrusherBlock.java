package com.asagistudio.caac.block.machine.hand;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Hand Crusher's block: a workstation like the grindstone, not a CaaC case. A cobblestone base, two millstones,
 * and a wooden spindle and crank. Right-clicking it with raw ore (or ore blocks) puts the ore in; with anything else
 * it turns the crank once, and the crank moves a quarter round ({@link #TURN}). Sneaking with an empty hand opens its
 * screen.
 */
public final class HandCrusherBlock extends BaseEntityBlock {
    private static final MapCodec<HandCrusherBlock> CODEC = simpleCodec(HandCrusherBlock::new);
    /** Which quarter the crank arm points to; each turn moves it on by one. */
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);
    /** The base, the two stones and the spindle; the arm is left out so it does not catch the cursor. */
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 4, 16), Block.box(1, 4, 1, 15, 8, 15),
            Block.box(2, 8, 2, 14, 12, 14), Block.box(7, 12, 7, 9, 14, 9));

    public HandCrusherBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TURN, 0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(TURN); }
    @Override protected MapCodec<HandCrusherBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new HandCrusherBlockEntity(pos, state); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

    /** Raw ore in hand goes into the material slot; anything else turns the crank as an empty hand does. */
    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                    InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof HandCrusherBlockEntity crusher)) return InteractionResult.PASS;
        if (com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity.crushed(stack).isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!level.isClientSide() && !crusher.insert(stack)) crusher.turn(player);
        return InteractionResult.SUCCESS;
    }
    /** A turn of the crank, or with sneaking the screen. */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof HandCrusherBlockEntity crusher) {
            if (player.isShiftKeyDown()) crusher.open(server);
            else crusher.turn(player);
        }
        return InteractionResult.SUCCESS;
    }
}
