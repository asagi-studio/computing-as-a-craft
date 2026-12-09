package com.asagistudio.caac.block.machine.hand;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.HandMachineMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The hand machines. A player puts a material in and right-clicks the block to turn it: the Hand Crusher makes two
 * dusts in eight turns, the Hand Press a plate in four and the Hand Wire Drawer three copper wires in four. A turn takes
 * half a second, and clicks before then are not taken. A full result slot stops the crank, hoppers put materials in
 * and take the result out but never turn it, and the screen only holds the slots.
 */
public final class HandMachineGameTest {
    private HandMachineGameTest() {}
    private static final BlockPos AT = new BlockPos(1, 2, 1);

    static HandMachineBlockEntity place(GameTestHelper test, Block block, BlockPos at) {
        test.setBlock(at, block);
        return (HandMachineBlockEntity) test.getBlockEntity(at, HandMachineBlockEntity.class);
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
    /** {@code times} right-clicks, one each turn's length apart, checking after each. */
    static GameTestSequence clicks(GameTestSequence sequence, GameTestHelper test, ServerPlayer player, int times, java.util.function.IntConsumer after) {
        for (int i = 1; i <= times; i++) {
            int done = i;
            sequence = sequence.thenExecuteAfter(HandCrank.COOLDOWN, () -> {
                click(test, player, AT);
                after.accept(done);
            });
        }
        return sequence;
    }

    /** AT: raw iron in hand goes in; seven right-clicks turn it, the eighth makes two iron dusts. */
    public static void playerCrushesRawIron(GameTestHelper test) {
        var crusher = place(test, ModBlocks.HAND_CRUSHER.get(), AT);
        var player = player(test, AT);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_IRON, 3));
        click(test, player, AT);
        test.assertTrue(crusher.getItem(HandMachineBlockEntity.MATERIAL).is(Items.RAW_IRON) && crusher.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 3,
                "The raw iron goes in: " + crusher.getItem(HandMachineBlockEntity.MATERIAL));
        test.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "The hand is empty");
        clicks(test.startSequence(), test, player, HandWork.CRUSHER.turns(), done -> {
            if (done < 8) {
                test.assertTrue(crusher.crank().turns() == done, "Turned " + done + ": " + crusher.crank().turns());
                test.assertTrue(crusher.getItem(HandMachineBlockEntity.RESULT).isEmpty(), "No dust before the eighth turn");
            }
        }).thenExecute(() -> {
            var dust = crusher.getItem(HandMachineBlockEntity.RESULT);
            test.assertTrue(dust.is(ModItems.IRON_DUST.get()) && dust.getCount() == 2, "Two iron dusts: " + dust);
            test.assertTrue(crusher.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 2, "One raw iron is used");
            test.assertTrue(crusher.crank().turns() == 0, "The next one starts from nothing");
        }).thenSucceed();
    }

    /** IT: holding the button clicks every 4 ticks; clicks while a turn is going are not taken. */
    public static void clicksWaitForTheTurn(GameTestHelper test) {
        var press = place(test, ModBlocks.HAND_PRESS.get(), AT);
        var player = player(test, AT);
        press.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.IRON_INGOT));
        click(test, player, AT);
        click(test, player, AT);
        test.assertTrue(press.crank().turns() == 1, "Two clicks in one tick turn it once: " + press.crank().turns());
        test.startSequence()
                .thenExecuteAfter(4, () -> {
                    click(test, player, AT);
                    test.assertTrue(press.crank().turns() == 1, "Still turning after 4 ticks");
                })
                .thenExecuteAfter(HandCrank.COOLDOWN - 4, () -> {
                    click(test, player, AT);
                    test.assertTrue(press.crank().turns() == 2, "After half a second it turns again: " + press.crank().turns());
                })
                .thenSucceed();
    }

    /** AT: an iron ingot pressed four times is an iron plate; a copper ingot makes a copper plate; raw iron is not taken. */
    public static void playerPressesPlates(GameTestHelper test) {
        var press = place(test, ModBlocks.HAND_PRESS.get(), AT);
        var player = player(test, AT);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_IRON));
        click(test, player, AT);
        test.assertTrue(press.getItem(HandMachineBlockEntity.MATERIAL).isEmpty() && player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.RAW_IRON),
                "The press does not take raw iron");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 2));
        click(test, player, AT);
        test.assertTrue(press.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 2, "The ingots go in");
        var sequence = clicks(test.startSequence(), test, player, HandWork.PRESS.turns(), done -> {
            if (done < 4) test.assertTrue(press.getItem(HandMachineBlockEntity.RESULT).isEmpty(), "No plate before the fourth turn");
        }).thenExecute(() -> {
            var plate = press.getItem(HandMachineBlockEntity.RESULT);
            test.assertTrue(plate.is(ModItems.IRON_PLATE.get()) && plate.getCount() == 1, "One iron plate: " + plate);
            test.assertTrue(press.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 1, "One ingot is used");
            press.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.COPPER_INGOT));
            press.setItem(HandMachineBlockEntity.RESULT, ItemStack.EMPTY);
        });
        clicks(sequence, test, player, HandWork.PRESS.turns(), done -> {}).thenExecute(() -> {
            var plate = press.getItem(HandMachineBlockEntity.RESULT);
            test.assertTrue(plate.is(ModItems.COPPER_PLATE.get()) && plate.getCount() == 1, "One copper plate: " + plate);
        }).thenSucceed();
    }

    /** AT: a copper plate drawn four times is three copper wires; 62 wires in the result slot stop the crank. */
    public static void playerDrawsCopperWire(GameTestHelper test) {
        var drawer = place(test, ModBlocks.HAND_WIRE_DRAWER.get(), AT);
        var player = player(test, AT);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.COPPER_PLATE.get(), 2));
        click(test, player, AT);
        test.assertTrue(drawer.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 2, "The plates go in");
        clicks(test.startSequence(), test, player, HandWork.WIRE_DRAWER.turns(), done -> {}).thenExecute(() -> {
            var wire = drawer.getItem(HandMachineBlockEntity.RESULT);
            test.assertTrue(wire.is(ModItems.COPPER_WIRE.get()) && wire.getCount() == 3, "Three copper wires: " + wire);
            drawer.setItem(HandMachineBlockEntity.RESULT, new ItemStack(ModItems.COPPER_WIRE.get(), 62));
        }).thenExecuteAfter(HandCrank.COOLDOWN, () -> {
            click(test, player, AT);
            test.assertTrue(drawer.crank().turns() == 0, "Three more wires do not fit: it does not turn");
            test.assertTrue(HandMachineBlockEntity.wouldTurn(HandWork.WIRE_DRAWER, drawer.getItem(0), drawer.getItem(1)) == HandCrank.Turn.FULL, "The screen shows full");
        }).thenSucceed();
    }

    /** A result slot that cannot take the result stops the crank; another result in the way does too. */
    public static void fullResultDoesNotTurn(GameTestHelper test) {
        var crusher = place(test, ModBlocks.HAND_CRUSHER.get(), AT);
        var player = player(test, AT);
        crusher.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.RAW_IRON));
        crusher.setItem(HandMachineBlockEntity.RESULT, new ItemStack(ModItems.IRON_DUST.get(), 63));
        click(test, player, AT);
        test.assertTrue(crusher.crank().turns() == 0 && crusher.crank().quarters() == 0, "Nothing turns");
        crusher.setItem(HandMachineBlockEntity.RESULT, new ItemStack(ModItems.COPPER_DUST.get()));
        click(test, player, AT);
        test.assertTrue(crusher.crank().turns() == 0, "Another dust in the way stops it too");
        crusher.setItem(HandMachineBlockEntity.MATERIAL, ItemStack.EMPTY);
        crusher.setItem(HandMachineBlockEntity.RESULT, ItemStack.EMPTY);
        click(test, player, AT);
        test.assertTrue(crusher.crank().turns() == 0, "Nothing to crush");
        test.succeed();
    }

    /** Taking the material out, or putting another in, starts the turns again. */
    public static void newMaterialStartsAgain(GameTestHelper test) {
        var crusher = place(test, ModBlocks.HAND_CRUSHER.get(), AT);
        var player = player(test, AT);
        crusher.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.RAW_IRON, 2));
        clicks(test.startSequence(), test, player, 5, done -> {}).thenExecute(() -> {
            crusher.removeItem(HandMachineBlockEntity.MATERIAL, 1);
            test.assertTrue(crusher.crank().turns() == 5, "Taking some of the same keeps the turns");
            crusher.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.RAW_COPPER));
            test.assertTrue(crusher.crank().turns() == 0, "Another material starts again");
        }).thenSucceed();
    }

    /** IT: a hopper above puts copper plates in and one below takes the wire out; hoppers alone never turn it. */
    public static void hoppersFeedButDoNotTurn(GameTestHelper test) {
        var drawer = place(test, ModBlocks.HAND_WIRE_DRAWER.get(), AT);
        test.setBlock(AT.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        test.setBlock(AT.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        var above = (HopperBlockEntity) test.getBlockEntity(AT.above(), HopperBlockEntity.class);
        var below = (HopperBlockEntity) test.getBlockEntity(AT.below(), HopperBlockEntity.class);
        above.setItem(0, new ItemStack(ModItems.COPPER_PLATE.get(), 2));
        above.setItem(1, new ItemStack(Items.IRON_INGOT));
        var player = player(test, AT);
        var sequence = test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(drawer.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 2, "The hopper puts the plates in"))
                .thenIdle(60)
                .thenExecute(() -> {
                    test.assertTrue(drawer.crank().turns() == 0 && drawer.getItem(HandMachineBlockEntity.RESULT).isEmpty(), "Hoppers never turn it");
                    test.assertTrue(above.getItem(1).is(Items.IRON_INGOT), "An ingot is not drawn: it stays in the hopper");
                });
        for (int i = 0; i < HandWork.WIRE_DRAWER.turns(); i++) sequence = sequence.thenExecuteAfter(HandCrank.COOLDOWN, () -> drawer.turn(player));
        sequence.thenWaitUntil(() -> {
                    int wire = 0;
                    for (int i = 0; i < below.getContainerSize(); i++) if (below.getItem(i).is(ModItems.COPPER_WIRE.get())) wire += below.getItem(i).getCount();
                    test.assertTrue(wire == 3, "The hopper below takes the three wires: " + wire);
                })
                .thenExecute(() -> test.assertTrue(drawer.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 1, "One plate is left"))
                .thenSucceed();
    }

    /** IT: sneaking with an empty hand opens the screen; it holds the slots and has no button to turn the crank. */
    public static void screenOnlyHoldsTheSlots(GameTestHelper test) {
        var press = place(test, ModBlocks.HAND_PRESS.get(), AT);
        var player = player(test, AT);
        press.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.IRON_INGOT));
        player.setShiftKeyDown(true);
        click(test, player, AT);
        test.assertTrue(player.containerMenu instanceof HandMachineMenu, "Sneaking opens the screen: " + player.containerMenu);
        var menu = (HandMachineMenu) player.containerMenu;
        test.assertTrue(menu.work() == HandWork.PRESS, "It is the press's screen");
        test.assertTrue(press.crank().turns() == 0, "Opening the screen does not turn it");
        test.assertFalse(menu.clickMenuButton(player, 0), "There is no button to turn it");
        test.assertTrue(press.crank().turns() == 0, "Nothing turned");
        // Shift-clicking the ingot takes it back; shift-clicking it again puts it in the material slot.
        menu.quickMoveStack(player, 0);
        test.assertTrue(press.getItem(HandMachineBlockEntity.MATERIAL).isEmpty() && player.getInventory().countItem(Items.IRON_INGOT) == 1, "The ingot goes to the inventory");
        int inventorySlot = -1;
        for (int i = 2; i < menu.slots.size(); i++) if (menu.slots.get(i).getItem().is(Items.IRON_INGOT)) inventorySlot = i;
        menu.quickMoveStack(player, inventorySlot);
        test.assertTrue(press.getItem(HandMachineBlockEntity.MATERIAL).is(Items.IRON_INGOT), "and back into the press");
        test.succeed();
    }

    /** Placed, a hand machine's front faces the player who placed it. */
    public static void facesThePlayer(GameTestHelper test) {
        var player = player(test, AT);
        player.setYRot(0); // looking south
        var hit = new BlockHitResult(test.absoluteVec(AT.getCenter()), Direction.UP, test.absolutePos(AT.below()), false);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.HAND_WIRE_DRAWER.get()), hit);
        var state = ModBlocks.HAND_WIRE_DRAWER.get().getStateForPlacement(context);
        test.assertTrue(state != null && state.getValue(HandMachineBlock.FACING) == Direction.NORTH, "Looking south, the front faces north: " + state);
        test.succeed();
    }
}
