package com.asagistudio.caac.block.machine.hand;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.HandCrusherMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Hand Crusher: a player puts raw iron in and turns it eight times for two iron dusts, a full result slot stops the
 * crank, hoppers put materials in and take dust out but never turn it, and the screen's Turn button turns it.
 */
public final class HandCrusherGameTest {
    private HandCrusherGameTest() {}
    private static final BlockPos AT = new BlockPos(1, 2, 1);

    static HandCrusherBlockEntity place(GameTestHelper test, BlockPos at) {
        test.setBlock(at, ModBlocks.HAND_CRUSHER.get());
        return (HandCrusherBlockEntity) test.getBlockEntity(at, HandCrusherBlockEntity.class);
    }
    static ServerPlayer player(GameTestHelper test, BlockPos at) {
        var player = GameTestPlayers.player(test);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(test.absoluteVec(at.getCenter().add(0, 1, -1.5)));
        return player;
    }
    /** The player right-clicks the top of the block with what is in the main hand. */
    static void click(GameTestHelper test, ServerPlayer player, BlockPos at) {
        var hit = new BlockHitResult(test.absoluteVec(at.getCenter().add(0, 0.25, 0)), Direction.UP, test.absolutePos(at), false);
        player.gameMode.useItemOn(player, test.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND, hit);
    }

    /** AT: raw iron in hand goes in; seven right-clicks turn it, the eighth makes two iron dusts, and the arm moves each time. */
    public static void playerCrushesRawIron(GameTestHelper test) {
        var crusher = place(test, AT);
        var player = player(test, AT);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_IRON, 3));
        click(test, player, AT);
        test.assertTrue(crusher.getItem(HandCrusherBlockEntity.MATERIAL).is(Items.RAW_IRON) && crusher.getItem(HandCrusherBlockEntity.MATERIAL).getCount() == 3,
                "The raw iron goes in: " + crusher.getItem(HandCrusherBlockEntity.MATERIAL));
        test.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "The hand is empty");
        for (int i = 1; i < HandCrank.TURNS; i++) {
            click(test, player, AT);
            test.assertTrue(crusher.crank().turns() == i, "Turned " + i + ": " + crusher.crank().turns());
            test.assertTrue(test.getBlockState(AT).getValue(HandCrusherBlock.TURN) == i % 4, "The arm is a quarter on");
            test.assertTrue(crusher.getItem(HandCrusherBlockEntity.RESULT).isEmpty(), "No dust before the eighth turn");
        }
        click(test, player, AT);
        var dust = crusher.getItem(HandCrusherBlockEntity.RESULT);
        test.assertTrue(dust.is(ModItems.IRON_DUST.get()) && dust.getCount() == 2, "Two iron dusts: " + dust);
        test.assertTrue(crusher.getItem(HandCrusherBlockEntity.MATERIAL).getCount() == 2, "One raw iron is used");
        test.assertTrue(crusher.crank().turns() == 0, "The next one starts from nothing");
        test.succeed();
    }

    /** A result slot that cannot take two more dusts stops the crank: the turns and the arm stay. */
    public static void fullResultDoesNotTurn(GameTestHelper test) {
        var crusher = place(test, AT);
        var player = player(test, AT);
        crusher.setItem(HandCrusherBlockEntity.MATERIAL, new ItemStack(Items.RAW_IRON));
        crusher.setItem(HandCrusherBlockEntity.RESULT, new ItemStack(ModItems.IRON_DUST.get(), 63));
        click(test, player, AT);
        test.assertTrue(crusher.crank().turns() == 0 && test.getBlockState(AT).getValue(HandCrusherBlock.TURN) == 0, "Nothing turns");
        test.assertTrue(HandCrusherBlockEntity.wouldTurn(crusher.getItem(0), crusher.getItem(1)) == HandCrank.Turn.FULL, "The screen shows full");
        // Copper dust in the result slot does not take iron dust either.
        crusher.setItem(HandCrusherBlockEntity.RESULT, new ItemStack(ModItems.COPPER_DUST.get()));
        click(test, player, AT);
        test.assertTrue(crusher.crank().turns() == 0, "Another dust in the way stops it too");
        // Nothing to crush: an empty hand on an empty crusher turns nothing.
        crusher.setItem(HandCrusherBlockEntity.MATERIAL, ItemStack.EMPTY);
        crusher.setItem(HandCrusherBlockEntity.RESULT, ItemStack.EMPTY);
        click(test, player, AT);
        test.assertTrue(crusher.crank().turns() == 0, "Nothing to crush");
        test.succeed();
    }

    /** Taking the material out, or putting another in, starts the turns again. */
    public static void newMaterialStartsAgain(GameTestHelper test) {
        var crusher = place(test, AT);
        var player = player(test, AT);
        crusher.setItem(HandCrusherBlockEntity.MATERIAL, new ItemStack(Items.RAW_IRON, 2));
        for (int i = 0; i < 5; i++) click(test, player, AT);
        crusher.removeItem(HandCrusherBlockEntity.MATERIAL, 1);
        test.assertTrue(crusher.crank().turns() == 5, "Taking some of the same keeps the turns");
        crusher.setItem(HandCrusherBlockEntity.MATERIAL, new ItemStack(Items.RAW_COPPER));
        test.assertTrue(crusher.crank().turns() == 0, "Another material starts again");
        test.succeed();
    }

    /** IT: a hopper above puts raw copper in and one below takes the dust out; hoppers alone never crush. */
    public static void hoppersFeedButDoNotTurn(GameTestHelper test) {
        var crusher = place(test, AT);
        test.setBlock(AT.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        test.setBlock(AT.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        var above = (HopperBlockEntity) test.getBlockEntity(AT.above(), HopperBlockEntity.class);
        var below = (HopperBlockEntity) test.getBlockEntity(AT.below(), HopperBlockEntity.class);
        above.setItem(0, new ItemStack(Items.RAW_COPPER, 2));
        above.setItem(1, new ItemStack(Items.COBBLESTONE));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.getItem(HandCrusherBlockEntity.MATERIAL).getCount() == 2, "The hopper puts the raw copper in"))
                .thenIdle(60)
                .thenExecute(() -> {
                    test.assertTrue(crusher.crank().turns() == 0 && crusher.getItem(HandCrusherBlockEntity.RESULT).isEmpty(), "Hoppers never turn it");
                    test.assertTrue(above.getItem(1).is(Items.COBBLESTONE), "Cobblestone is not a material: it stays in the hopper");
                    var player = player(test, AT);
                    for (int i = 0; i < HandCrank.TURNS; i++) crusher.turn(player);
                })
                .thenWaitUntil(() -> {
                    int dust = 0;
                    for (int i = 0; i < below.getContainerSize(); i++) if (below.getItem(i).is(ModItems.COPPER_DUST.get())) dust += below.getItem(i).getCount();
                    test.assertTrue(dust == 2, "The hopper below takes the two copper dusts: " + dust);
                })
                .thenExecute(() -> test.assertTrue(crusher.getItem(HandCrusherBlockEntity.MATERIAL).getCount() == 1, "One raw copper is left"))
                .thenSucceed();
    }

    /** AT: a player places it, and its front faces the player, as the other machines' fronts do. */
    public static void frontFacesThePlayer(GameTestHelper test) {
        var floor = new BlockPos(1, 1, 1);
        test.setBlock(floor, Blocks.STONE);
        var at = floor.above();
        test.setBlock(at, Blocks.AIR);
        var player = GameTestPlayers.player(test);
        player.setGameMode(GameType.SURVIVAL);
        // Standing to the north, looking south: the front faces north.
        player.setPos(test.absoluteVec(at.getCenter().add(0, 1, -2)));
        player.setYRot(Direction.SOUTH.toYRot());
        player.setXRot(30);
        var stack = new ItemStack(ModBlocks.HAND_CRUSHER.get().asItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(test.absoluteVec(floor.getCenter().add(0, 0.5, 0)), Direction.UP, test.absolutePos(floor), false);
        player.gameMode.useItemOn(player, test.getLevel(), stack, InteractionHand.MAIN_HAND, hit);
        var state = test.getBlockState(at);
        test.assertTrue(state.is(ModBlocks.HAND_CRUSHER.get()), "It is placed: " + state);
        test.assertTrue(state.getValue(HandCrusherBlock.FACING) == Direction.NORTH, "Its front faces the player: " + state);
        // Turning it keeps the way it faces.
        var crusher = (HandCrusherBlockEntity) test.getBlockEntity(at, HandCrusherBlockEntity.class);
        crusher.setItem(HandCrusherBlockEntity.MATERIAL, new ItemStack(Items.RAW_IRON));
        crusher.turn(player);
        state = test.getBlockState(at);
        test.assertTrue(state.getValue(HandCrusherBlock.FACING) == Direction.NORTH && state.getValue(HandCrusherBlock.TURN) == 1, "The crank turns, the front stays: " + state);
        test.succeed();
    }

    /** IT: sneaking with an empty hand opens the screen, and its Turn button turns the crank as a right-click does. */
    public static void screenButtonTurns(GameTestHelper test) {
        var crusher = place(test, AT);
        var player = player(test, AT);
        crusher.setItem(HandCrusherBlockEntity.MATERIAL, new ItemStack(Items.GOLD_ORE));
        player.setShiftKeyDown(true);
        click(test, player, AT);
        test.assertTrue(player.containerMenu instanceof HandCrusherMenu, "Sneaking opens the screen: " + player.containerMenu);
        test.assertTrue(crusher.crank().turns() == 0, "Opening the screen does not turn it");
        var menu = (HandCrusherMenu) player.containerMenu;
        for (int i = 1; i <= HandCrank.TURNS; i++) {
            test.assertTrue(menu.clickMenuButton(player, HandCrusherMenu.TURN_BUTTON), "The Turn button is taken");
            if (i < HandCrank.TURNS) test.assertTrue(crusher.crank().turns() == i, "Turned " + i);
        }
        var dust = crusher.getItem(HandCrusherBlockEntity.RESULT);
        test.assertTrue(dust.is(ModItems.GOLD_DUST.get()) && dust.getCount() == 2, "Gold ore makes two gold dusts: " + dust);
        // Shift-clicking the dust takes it into the inventory.
        menu.quickMoveStack(player, 1);
        test.assertTrue(crusher.getItem(HandCrusherBlockEntity.RESULT).isEmpty() && player.getInventory().countItem(ModItems.GOLD_DUST.get()) == 2,
                "The dust goes to the inventory");
        test.succeed();
    }
}
