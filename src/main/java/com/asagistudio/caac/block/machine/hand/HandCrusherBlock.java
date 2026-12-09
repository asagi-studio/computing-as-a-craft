package com.asagistudio.caac.block.machine.hand;

import com.asagistudio.caac.block.DeviceFront;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Hand Crusher's block: a box like the other machines, a stone case with a millstone and its crank on the front,
 * which faces the player who placed it. Right-clicking it with raw ore (or ore blocks) puts the ore in; with anything
 * else it turns the crank once, and the crank on the front moves a quarter round ({@link #TURN}). Sneaking with an
 * empty hand opens its screen.
 */
public final class HandCrusherBlock extends BaseEntityBlock {
    private static final MapCodec<HandCrusherBlock> CODEC = simpleCodec(HandCrusherBlock::new);
    /** The way the front faces, as the other machines' fronts. */
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Which quarter the crank on the front points to; each turn moves it on by one. */
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);

    public HandCrusherBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(TURN, 0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, TURN); }
    @Override protected MapCodec<HandCrusherBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new HandCrusherBlockEntity(pos, state); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, DeviceFront.placed(context.getHorizontalDirection()));
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, DeviceFront.rotated(state.getValue(FACING), rotation));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, DeviceFront.mirrored(state.getValue(FACING), mirror));
    }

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
