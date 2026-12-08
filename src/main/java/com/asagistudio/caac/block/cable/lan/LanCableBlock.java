package com.asagistudio.caac.block.cable.lan;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.mojang.serialization.MapCodec;
import com.asagistudio.caac.item.ModItems;
import net.minecraft.world.entity.player.Player;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.*;

/**
 * A cable that links to neighbouring cables of the same kind and to the devices it {@linkplain #attaches attaches} to.
 * The wiring wrench cuts and rejoins the link between two cables. {@code FiberCableBlock} is the router-to-router kind.
 */
public class LanCableBlock extends Block implements EntityBlock {
    // Keep the original serialized booleans readable in existing chunk palettes.
    public enum End implements StringRepresentable {
        OPEN("false"), LINKED("true"), CUT("cut");

        private final String name;
        End(String name) { this.name = name; }
        @Override public String getSerializedName() { return name; }
    }

    private static final MapCodec<LanCableBlock> CODEC = simpleCodec(LanCableBlock::new);
    private static final Map<Direction, EnumProperty<End>> ENDS = new EnumMap<>(Direction.class);
    static {
        for (Direction face : Direction.values()) ENDS.put(face, EnumProperty.create(face.getSerializedName(), End.class));
    }
    private final Function<BlockState, VoxelShape> shapes;

    /** A cable placed or taken away changes what the cables reach (its ends changing shape does not). */
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(state.getBlock())) com.asagistudio.caac.network.topology.CableTopology.changed();
    }
    @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        com.asagistudio.caac.network.topology.CableTopology.changed();
    }

    public LanCableBlock(Properties properties) {
        super(properties);
        BlockState state = defaultBlockState();
        for (var property : ENDS.values()) state = state.setValue(property, End.OPEN);
        registerDefaultState(state);
        var arms = Shapes.rotateAll(Block.box(6, 6, 0, 10, 10, 6));
        var caps = Shapes.rotateAll(Block.box(5, 5, 4, 11, 11, 6));
        shapes = getShapeForEachState(s -> {
            VoxelShape shape = Block.cube(4);
            for (Direction face : Direction.values()) {
                switch (end(s, face)) {
                    case LINKED -> shape = Shapes.or(shape, arms.get(face));
                    case CUT -> shape = Shapes.or(shape, caps.get(face));
                }
            }
            return shape;
        });
    }
    @Override public CableConnections newBlockEntity(BlockPos pos, BlockState state) { return new CableConnections(pos, state); }
    @Override protected MapCodec<? extends LanCableBlock> codec() { return CODEC; }
    /** Whether this cable plugs into {@code neighbor}: a LAN cable plugs into every CaaC device. */
    public boolean attaches(BlockState neighbor) { return neighbor.getBlock() instanceof NetworkDeviceBlock; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        ENDS.values().forEach(p -> builder.add(p));
    }
    public static End end(BlockState state, Direction face) { return state.getValue(ENDS.get(face)); }
    static BlockState withEnd(BlockState state, Direction face, End end) { return state.setValue(ENDS.get(face), end); }

    private End connection(BlockGetter level, BlockPos pos, Direction face, BlockState neighbor) {
        if (attaches(neighbor)) return End.LINKED;
        if (!neighbor.is(this)) return End.OPEN;
        return CableConnections.linked(level, pos, face, pos.relative(face)) ? End.LINKED : End.CUT;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        BlockPos pos = context.getClickedPos();
        for (Direction face : Direction.values()) {
            state = withEnd(state, face, connection(context.getLevel(), pos, face, context.getLevel().getBlockState(pos.relative(face))));
        }
        return state;
    }
    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction face, BlockPos neighbor, BlockState other, RandomSource random) {
        if (level.isClientSide()) return state;
        return withEnd(state, face, connection(level, pos, face, other));
    }
    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockState updated = state;
        for (Direction face : Direction.values()) {
            BlockPos next = pos.relative(face);
            if (level.hasChunkAt(next)) updated = withEnd(updated, face, connection(level, pos, face, level.getBlockState(next)));
        }
        if (updated != state) level.setBlock(pos, updated, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player
                && (player.isHolding(ModItems.WRENCH.get()) || player.isHolding(ModItems.TESTER.get()))) return Shapes.block();
        return shapes.apply(state);
    }
    @Override protected boolean propagatesSkylightDown(BlockState state) { return false; }
}
