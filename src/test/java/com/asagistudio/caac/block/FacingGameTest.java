package com.asagistudio.caac.block;

import com.asagistudio.caac.GameTestPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A player places a PC, a High-Spec PC, the routers and a generator; each shows its front to the player. */
public final class FacingGameTest {
    private FacingGameTest() {}

    /** Places the block on the floor at {@code floor} as a player standing two blocks away, looking toward {@code looking}. */
    private static void place(GameTestHelper test, Block block, BlockPos floor, Direction looking) {
        test.setBlock(floor, Blocks.STONE);
        test.setBlock(floor.above(), Blocks.AIR); // The empty test structure is walled with barriers.
        var at = floor.above();
        var player = GameTestPlayers.player(test);
        player.setGameMode(GameType.SURVIVAL);
        Vec3 stand = at.getCenter().add(Vec3.atLowerCornerOf(looking.getOpposite().getUnitVec3i()).scale(2)).add(0, 1, 0);
        player.setPos(test.absoluteVec(stand));
        player.setYRot(looking.toYRot());
        player.setXRot(30);
        var stack = new ItemStack(block.asItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(test.absoluteVec(floor.getCenter().add(0, 0.5, 0)), Direction.UP, test.absolutePos(floor), false);
        var result = player.gameMode.useItemOn(player, test.getLevel(), stack, InteractionHand.MAIN_HAND, hit);
        test.assertTrue(test.getBlockState(at).is(block), block + " is placed: " + result);
    }

    public static void frontFacesThePlayer(GameTestHelper test) {
        var blocks = new Block[] {ModBlocks.PC.get(), ModBlocks.HIGH_SPEC_PC.get(), ModBlocks.ROUTER.get(),
                ModBlocks.BASIC_ROUTER.get(), ModBlocks.GENERATOR.get()};
        // One spot inside the test's walls: each block is placed there, looked at, and taken away again.
        var floor = new BlockPos(1, 0, 1);
        var at = floor.above();
        for (var block : blocks) {
            // Looking south from the north: the front faces north. Looking east from the west: the front faces west.
            place(test, block, floor, Direction.SOUTH);
            var facing = test.getBlockState(at).getValue(FacingDeviceBlock.FACING);
            test.assertTrue(facing == Direction.NORTH, block + " looked at from the north faces north: " + facing);

            // Turned a quarter clockwise with a structure, the north front faces east; the lamp stays as it was.
            var turned = test.getBlockState(at).setValue(NetworkDeviceBlock.LIT, true).rotate(Rotation.CLOCKWISE_90);
            test.assertTrue(turned.getValue(FacingDeviceBlock.FACING) == Direction.EAST && turned.getValue(NetworkDeviceBlock.LIT),
                    block + " turns with a structure: " + turned);
            test.setBlock(at, Blocks.AIR);

            place(test, block, floor, Direction.EAST);
            facing = test.getBlockState(at).getValue(FacingDeviceBlock.FACING);
            test.assertTrue(facing == Direction.WEST, block + " looked at from the west faces west: " + facing);
            test.setBlock(at, Blocks.AIR);
        }
        test.succeed();
    }
}
