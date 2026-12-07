package com.asagistudio.caac.power;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.battery.BatteryBlockEntity;
import com.asagistudio.caac.block.battery.BatteryItem;
import com.asagistudio.caac.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** A Simple Battery keeps its power when it is broken, and gives it back when it is placed again. */
public final class BatteryItemGameTest {
    private BatteryItemGameTest() {}

    private static final BlockPos FLOOR = new BlockPos(1, 0, 1), AT = FLOOR.above();

    private static ItemEntity dropped(GameTestHelper test) {
        var items = test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(AT)).inflate(6),
                item -> item.getItem().is(ModBlocks.BATTERY.get().asItem()));
        test.assertTrue(items.size() == 1, "The battery drops once: " + items.size());
        return items.getFirst();
    }

    /** Broken in survival, the dropped battery holds 312,400 FE and shows a bar; placed again, it holds the same. */
    public static void keepsPower(GameTestHelper test) {
        test.setBlock(FLOOR, Blocks.STONE);
        test.setBlock(AT, ModBlocks.BATTERY.get());
        test.getBlockEntity(AT, BatteryBlockEntity.class).core().load(312_400);
        var player = GameTestPlayers.player(test);
        player.setGameMode(GameType.SURVIVAL);
        test.getLevel().destroyBlock(test.absolutePos(AT), true, player);
        var item = dropped(test);
        var stack = item.getItem().copy();
        item.discard();
        test.assertTrue(BatteryItem.stored(stack) == 312_400, "The item keeps the power: " + BatteryItem.stored(stack));
        test.assertTrue(stack.isBarVisible() && stack.getBarWidth() == 10, "A bar shows it: " + stack.getBarWidth());
        test.assertTrue(test.getBlockState(AT).isAir(), "The battery is gone");

        // Placed on the floor again by the player.
        player.setPos(test.absoluteVec(AT.getCenter().add(0, 1, 2)));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(test.absoluteVec(FLOOR.getCenter().add(0, 0.5, 0)), Direction.UP, test.absolutePos(FLOOR), false);
        player.gameMode.useItemOn(player, test.getLevel(), stack, InteractionHand.MAIN_HAND, hit);
        test.assertTrue(test.getBlockState(AT).is(ModBlocks.BATTERY.get()), "The battery is placed again");
        int stored = test.getBlockEntity(AT, BatteryBlockEntity.class).core().stored();
        test.assertTrue(stored == 312_400, "It holds the same power: " + stored);

        // An empty battery drops a plain item: no bar.
        test.getBlockEntity(AT, BatteryBlockEntity.class).core().load(0);
        test.getLevel().destroyBlock(test.absolutePos(AT), true, player);
        var empty = dropped(test).getItem();
        test.assertTrue(!empty.has(ModItems.STORED_ENERGY.get()) && !empty.isBarVisible(), "An empty battery has no power and no bar");
        test.succeed();
    }

    /** Broken in creative, a battery with power still drops itself with that power, like a shulker box with things in it. */
    public static void creativeKeepsPower(GameTestHelper test) {
        test.setBlock(AT, ModBlocks.BATTERY.get());
        test.getBlockEntity(AT, BatteryBlockEntity.class).core().load(50_000);
        var player = GameTestPlayers.player(test);
        player.setGameMode(GameType.CREATIVE);
        player.setPos(test.absoluteVec(AT.getCenter().add(0, 0, 2)));
        player.gameMode.destroyBlock(test.absolutePos(AT));
        test.assertTrue(test.getBlockState(AT).isAir(), "The battery is gone");
        test.assertTrue(BatteryItem.stored(dropped(test).getItem()) == 50_000, "The dropped battery keeps its power");
        test.succeed();
    }

    /** Blown up, a battery always drops, with its power. */
    public static void explosionKeepsPower(GameTestHelper test) {
        test.setBlock(AT, ModBlocks.BATTERY.get());
        test.getBlockEntity(AT, BatteryBlockEntity.class).core().load(1_000);
        var at = test.absoluteVec(AT.getCenter());
        test.getLevel().explode(null, at.x, at.y, at.z, 3, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(test.getBlockState(AT).isAir(), "The blast breaks the battery"))
                .thenExecute(() -> test.assertTrue(BatteryItem.stored(dropped(test).getItem()) == 1_000, "The dropped battery keeps its power"))
                .thenSucceed();
    }
}
