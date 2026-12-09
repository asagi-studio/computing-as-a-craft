package com.asagistudio.caac.block.machine.hand;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A hand machine's block: a low workstation of stone on a cobblestone base, like the grindstone, not a CaaC case. Its
 * moving parts (the wooden crank, a press's head, a wire drawer's drum) are drawn by its block entity's renderer.
 * Right-clicking it with a material it takes puts the material in; with anything else it turns the crank once.
 * Sneaking with an empty hand opens its screen. Placed, its front (a wire drawer's crank) faces the player.
 */
public final class HandMachineBlock extends BaseEntityBlock {
    public static final MapCodec<HandMachineBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            HandWork.CODEC.fieldOf("work").forGetter(HandMachineBlock::work), propertiesCodec()).apply(i, HandMachineBlock::new));
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /**
     * Facing north: the parts that stand still, and the room the moving parts sweep as they turn, corners included (the
     * crank, a press's screw and head, a wire drawer's drum and coil), so aiming at any of them clicks the machine.
     */
    private static final Map<HandWork, Map<Direction, VoxelShape>> SHAPES = Map.of(
            HandWork.CRUSHER, Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 0, 16, 4, 16), Block.box(1, 4, 1, 15, 8, 15),
                    Block.box(2, 8, 2, 14, 12, 14), Block.box(0.9, 12, 0.9, 15.1, 16, 15.1))),
            HandWork.PRESS, Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 0, 16, 4, 16), Block.box(2, 4, 2, 14, 6, 14),
                    Block.box(1, 4, 6, 3, 12, 10), Block.box(13, 4, 6, 15, 12, 10), Block.box(1, 12, 6, 15, 14, 10),
                    Block.box(3.7, 6.25, 3.7, 12.3, 10.5, 12.3), Block.box(6.5, 10.5, 6.5, 9.5, 14, 9.5), Block.box(1.9, 14, 1.9, 14.1, 16, 14.1))),
            HandWork.WIRE_DRAWER, Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 0, 16, 4, 16), Block.box(1, 4, 5, 6, 10, 11),
                    Block.box(9, 4, 2, 14, 10, 14), Block.box(8, 4, 0, 15, 11, 12))));

    private final HandWork work;

    public HandMachineBlock(HandWork work, Properties properties) {
        super(properties);
        this.work = work;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }
    public HandWork work() { return work; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override protected MapCodec<HandMachineBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new HandMachineBlockEntity(pos, state); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(work).get(state.getValue(FACING));
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }

    /**
     * A material it takes in hand goes into the material slot. When none of it goes in (the slot is full, or holds another
     * material), the click turns the crank; anything else turns it as an empty hand does.
     */
    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                    InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof HandMachineBlockEntity machine)) return InteractionResult.PASS;
        if (work.made(stack).isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        // While a turn is going, a click is not taken: no material goes in either.
        if (!level.isClientSide() && !machine.busy() && !machine.insert(stack)) machine.turn(player);
        return InteractionResult.SUCCESS;
    }
    /** A turn of the crank, or with sneaking the screen. */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // An empty main hand and a material in the off hand: leave the click to the off hand, which puts it in.
        if (player.getMainHandItem().isEmpty() && !work.made(player.getOffhandItem()).isEmpty()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof HandMachineBlockEntity machine) {
            // While a turn goes, a click is not taken: not the screen either.
            if (machine.busy()) return InteractionResult.SUCCESS;
            if (player.isShiftKeyDown()) machine.open(server);
            else machine.turn(player);
        }
        return InteractionResult.SUCCESS;
    }
}
