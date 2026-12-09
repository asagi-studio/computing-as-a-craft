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
    /** The player right-clicks the block, which opens the screen, shift-clicks what is in hand into it and closes it. */
    static void putIn(GameTestHelper test, ServerPlayer player, BlockPos at) {
        click(test, player, at);
        test.assertTrue(player.containerMenu instanceof HandMachineMenu, "A right-click opens the screen: " + player.containerMenu);
        var menu = player.containerMenu;
        for (int i = 2; i < menu.slots.size(); i++)
            if (menu.slots.get(i).container == player.getInventory() && menu.slots.get(i).getContainerSlot() == player.getInventory().getSelectedSlot()) menu.quickMoveStack(player, i);
        player.closeContainer();
    }
    /** The player right-clicks the top of the block while sneaking: a turn of the crank. */
    static void turnClick(GameTestHelper test, ServerPlayer player, BlockPos at) {
        player.setShiftKeyDown(true);
        click(test, player, at);
        player.setShiftKeyDown(false);
    }
    /** {@code times} sneaking right-clicks, one each turn's length apart, checking after each. */
    static GameTestSequence clicks(GameTestSequence sequence, GameTestHelper test, ServerPlayer player, int times, java.util.function.IntConsumer after) {
        for (int i = 1; i <= times; i++) {
            int done = i;
            sequence = sequence.thenExecuteAfter(HandCrank.COOLDOWN, () -> {
                turnClick(test, player, AT);
                after.accept(done);
            });
        }
        return sequence;
    }

    /** AT: raw iron goes in through the screen; seven sneaking right-clicks turn it, the eighth makes two iron dusts. */
    public static void playerCrushesRawIron(GameTestHelper test) {
        var crusher = place(test, ModBlocks.HAND_CRUSHER.get(), AT);
        var player = player(test, AT);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_IRON, 3));
        putIn(test, player, AT);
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

    /**
     * IT: clicks while a turn goes are not taken, except one in its last {@link HandCrank#QUEUE} ticks, which turns it
     * again as the turn ends; a player who walked away by then does not turn it.
     */
    public static void clicksWaitForTheTurn(GameTestHelper test) {
        var press = place(test, ModBlocks.HAND_PRESS.get(), AT);
        var player = player(test, AT);
        press.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.IRON_INGOT));
        turnClick(test, player, AT);
        turnClick(test, player, AT);
        test.assertTrue(press.crank().turns() == 1, "Two clicks in one tick turn it once: " + press.crank().turns());
        long[] started = {press.crank().turnedAt()};
        test.startSequence()
                .thenExecuteAfter(HandCrank.COOLDOWN - HandCrank.QUEUE - 1, () -> {
                    turnClick(test, player, AT);
                    test.assertFalse(press.queued(), "A click early in the turn is not kept");
                })
                .thenExecuteAfter(1, () -> {
                    turnClick(test, player, AT);
                    turnClick(test, player, AT);
                    test.assertTrue(press.queued() && press.crank().turns() == 1, "A click near the end is kept");
                })
                .thenExecuteAfter(HandCrank.QUEUE, () -> {
                    test.assertTrue(press.crank().turns() == 2, "The kept click turns it as the turn ends, once: " + press.crank().turns());
                    test.assertTrue(press.crank().turnedAt() == started[0] + HandCrank.COOLDOWN, "with no stop between the turns");
                })
                .thenExecuteAfter(HandCrank.COOLDOWN - 2, () -> {
                    turnClick(test, player, AT);
                    test.assertTrue(press.queued(), "Kept again");
                    player.setPos(test.absoluteVec(AT.getCenter().add(0, 0, 20)));
                })
                .thenExecuteAfter(3, () -> test.assertTrue(press.crank().turns() == 2 && !press.queued(),
                        "The player walked away: the kept click does not turn it: " + press.crank().turns()))
                .thenSucceed();
    }

    /** AT: an iron ingot pressed four times is an iron plate; a copper ingot makes a copper plate; raw iron is not taken. */
    public static void playerPressesPlates(GameTestHelper test) {
        var press = place(test, ModBlocks.HAND_PRESS.get(), AT);
        var player = player(test, AT);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_IRON));
        putIn(test, player, AT);
        test.assertTrue(press.getItem(HandMachineBlockEntity.MATERIAL).isEmpty() && player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.RAW_IRON),
                "The press does not take raw iron");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 2));
        putIn(test, player, AT);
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
        putIn(test, player, AT);
        test.assertTrue(drawer.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 2, "The plates go in");
        clicks(test.startSequence(), test, player, HandWork.WIRE_DRAWER.turns(), done -> {}).thenExecute(() -> {
            var wire = drawer.getItem(HandMachineBlockEntity.RESULT);
            test.assertTrue(wire.is(ModItems.COPPER_WIRE.get()) && wire.getCount() == 3, "Three copper wires: " + wire);
            drawer.setItem(HandMachineBlockEntity.RESULT, new ItemStack(ModItems.COPPER_WIRE.get(), 62));
        }).thenExecuteAfter(HandCrank.COOLDOWN, () -> {
            turnClick(test, player, AT);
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
        turnClick(test, player, AT);
        test.assertTrue(crusher.crank().turns() == 0 && crusher.crank().quarters() == 0, "Nothing turns");
        crusher.setItem(HandMachineBlockEntity.RESULT, new ItemStack(ModItems.COPPER_DUST.get()));
        turnClick(test, player, AT);
        test.assertTrue(crusher.crank().turns() == 0, "Another dust in the way stops it too");
        crusher.setItem(HandMachineBlockEntity.MATERIAL, ItemStack.EMPTY);
        crusher.setItem(HandMachineBlockEntity.RESULT, ItemStack.EMPTY);
        turnClick(test, player, AT);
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

    /** IT: a right-click with an empty hand opens the screen; it holds the slots and has no button to turn the crank. */
    public static void screenOnlyHoldsTheSlots(GameTestHelper test) {
        var press = place(test, ModBlocks.HAND_PRESS.get(), AT);
        var player = player(test, AT);
        press.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.IRON_INGOT));
        click(test, player, AT);
        test.assertTrue(player.containerMenu instanceof HandMachineMenu, "A right-click opens the screen: " + player.containerMenu);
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

    /** Shift-clicking all of the material out of the screen starts the turns again, as taking it out by hand does. */
    public static void shiftClickingAllOutStartsAgain(GameTestHelper test) {
        var crusher = place(test, ModBlocks.HAND_CRUSHER.get(), AT);
        var player = player(test, AT);
        crusher.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.RAW_IRON, 5));
        clicks(test.startSequence(), test, player, 5, done -> {}).thenExecute(() -> {
            test.assertTrue(crusher.crank().turns() == 5, "Turned 5");
            var menu = new HandMachineMenu(1, player.getInventory(), crusher);
            menu.quickMoveStack(player, 0);
            test.assertTrue(crusher.getItem(HandMachineBlockEntity.MATERIAL).isEmpty(), "All the raw iron is out");
            test.assertTrue(crusher.crank().turns() == 0, "The turns start again: " + crusher.crank().turns());
            crusher.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.RAW_COPPER));
            test.assertTrue(crusher.crank().turns() == 0, "Raw copper starts from nothing");
        }).thenSucceed();
    }

    /**
     * Held down while sneaking (a click every 4 ticks), the button turns it every {@link HandCrank#COOLDOWN} ticks with
     * no stop, the ingots staying in hand. A plain click with ingots in hand opens the screen and puts nothing in, as a
     * furnace does; while a turn goes it does nothing.
     */
    public static void materialWaitsForTheTurn(GameTestHelper test) {
        var press = place(test, ModBlocks.HAND_PRESS.get(), AT);
        var player = player(test, AT);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 3));
        press.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.IRON_INGOT, 1));
        long[] started = new long[1];
        var sequence = test.startSequence().thenExecute(() -> {
            turnClick(test, player, AT);
            started[0] = press.crank().turnedAt();
        });
        // Clicks at 4, 8, ... 28 ticks: without kept clicks they would turn it at 0, 12, 24 only.
        for (int i = 1; i <= 7; i++) sequence = sequence.thenExecuteAfter(4, () -> turnClick(test, player, AT));
        sequence.thenExecuteAfter(4, () -> {
            test.assertTrue(press.crank().turnedAt() == started[0] + 3L * HandCrank.COOLDOWN,
                    "Four turns, each as the last ends: " + (press.crank().turnedAt() - started[0]));
            test.assertTrue(press.getItem(HandMachineBlockEntity.RESULT).is(ModItems.IRON_PLATE.get()) && player.getMainHandItem().getCount() == 3,
                    "The fourth makes a plate; the ingots in hand stay there: " + player.getMainHandItem());
        }).thenExecuteAfter(HandCrank.COOLDOWN, () -> {
            press.setItem(HandMachineBlockEntity.RESULT, ItemStack.EMPTY);
            press.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.IRON_INGOT, 2));
            turnClick(test, player, AT);
            click(test, player, AT);
            test.assertFalse(player.containerMenu instanceof HandMachineMenu, "While it turns, a plain click opens no screen");
        }).thenExecuteAfter(HandCrank.COOLDOWN, () -> {
            click(test, player, AT);
            test.assertTrue(player.containerMenu instanceof HandMachineMenu, "Done, a plain click opens the screen");
            test.assertTrue(press.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 2 && player.getMainHandItem().getCount() == 3
                    && press.crank().turns() == 1, "with the ingots still in hand, nothing put in and no turn");
        }).thenSucceed();
    }

    /** The crank's handle, a press's head and a wire drawer's drum catch the cursor: aiming at them clicks the machine. */
    public static void movingPartsCatchTheCursor(GameTestHelper test) {
        record Aim(Block block, double x, double y, double z, String what) {}
        for (var aim : java.util.List.of(new Aim(ModBlocks.HAND_CRUSHER.get(), 14, 15, 8, "the crusher's handle"),
                new Aim(ModBlocks.HAND_PRESS.get(), 13.5, 15.8, 8, "the press's handle"), new Aim(ModBlocks.HAND_PRESS.get(), 8, 8, 8, "the press's head"),
                new Aim(ModBlocks.HAND_WIRE_DRAWER.get(), 11.5, 10, 0.2, "the wire drawer's handle"),
                new Aim(ModBlocks.HAND_WIRE_DRAWER.get(), 11.5, 9.5, 8, "the wire drawer's coil"))) {
            var state = aim.block().defaultBlockState().setValue(HandMachineBlock.FACING, Direction.NORTH);
            var shape = state.getShape(test.getLevel(), test.absolutePos(AT));
            boolean inside = shape.toAabbs().stream().anyMatch(box -> box.contains(aim.x() / 16, aim.y() / 16, aim.z() / 16));
            test.assertTrue(inside, aim.what() + " is part of the block's shape");
        }
        test.succeed();
    }

    /** Saved halfway, it comes back with its slots and its turns, and finishes in the turns left; broken, it drops both slots once. */
    public static void savedHalfwayAndBroken(GameTestHelper test) {
        var crusher = place(test, ModBlocks.HAND_CRUSHER.get(), AT);
        var player = player(test, AT);
        crusher.setItem(HandMachineBlockEntity.RESULT, new ItemStack(ModItems.IRON_DUST.get(), 2));
        crusher.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(Items.RAW_IRON, 3));
        var registries = test.getLevel().registryAccess();
        var sequence = clicks(test.startSequence(), test, player, 5, done -> {}).thenExecuteAfter(HandCrank.COOLDOWN, () -> {
            var tag = crusher.saveWithFullMetadata(registries);
            crusher.setItem(HandMachineBlockEntity.MATERIAL, ItemStack.EMPTY);
            crusher.setItem(HandMachineBlockEntity.RESULT, ItemStack.EMPTY);
            crusher.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
            test.assertTrue(crusher.crank().turns() == 5, "The turns come back: " + crusher.crank().turns());
            test.assertTrue(crusher.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 3 && crusher.getItem(HandMachineBlockEntity.RESULT).getCount() == 2,
                    "Both slots come back");
        });
        clicks(sequence, test, player, 3, done -> {}).thenExecute(() -> {
            test.assertTrue(crusher.getItem(HandMachineBlockEntity.RESULT).getCount() == 4, "Three turns more make two dusts: " + crusher.getItem(1));
            test.assertTrue(crusher.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 2, "and use one raw iron");
            test.destroyBlock(AT);
        }).thenExecuteAfter(1, () -> {
            int raw = 0, dust = 0;
            for (var item : test.getEntities(net.minecraft.world.entity.EntityType.ITEM, AT, 2)) {
                if (item.getItem().is(Items.RAW_IRON)) raw += item.getItem().getCount();
                if (item.getItem().is(ModItems.IRON_DUST.get())) dust += item.getItem().getCount();
            }
            test.assertTrue(raw == 2 && dust == 4, "Broken, it drops 2 raw iron and 4 dusts once: " + raw + ", " + dust);
        }).thenSucceed();
    }

    /** A hopper at the side puts plates in; a full hopper below leaves the wire in the machine until it has room. */
    public static void sideHopperAndFullHopperBelow(GameTestHelper test) {
        var drawer = place(test, ModBlocks.HAND_WIRE_DRAWER.get(), AT);
        test.setBlock(AT.east(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST));
        test.setBlock(AT.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        var side = (HopperBlockEntity) test.getBlockEntity(AT.east(), HopperBlockEntity.class);
        var below = (HopperBlockEntity) test.getBlockEntity(AT.below(), HopperBlockEntity.class);
        side.setItem(0, new ItemStack(ModItems.COPPER_PLATE.get()));
        for (int i = 0; i < below.getContainerSize(); i++) below.setItem(i, new ItemStack(Items.DIRT, 64));
        var player = player(test, AT);
        var sequence = test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(drawer.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 1, "The side hopper puts the plate in"));
        for (int i = 0; i < HandWork.WIRE_DRAWER.turns(); i++) sequence = sequence.thenExecuteAfter(HandCrank.COOLDOWN, () -> drawer.turn(player));
        sequence.thenIdle(20)
                .thenExecute(() -> {
                    test.assertTrue(drawer.getItem(HandMachineBlockEntity.RESULT).getCount() == 3, "The full hopper takes nothing: the wire stays");
                    below.setItem(0, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> test.assertTrue(below.getItem(0).is(ModItems.COPPER_WIRE.get()) && below.getItem(0).getCount() == 3,
                        "With room, the three wires move down"))
                .thenExecute(() -> test.assertTrue(drawer.getItem(HandMachineBlockEntity.RESULT).isEmpty(), "and none is left or made twice"))
                .thenSucceed();
    }

    /** Sneaking, a block or a material in either hand turns it: no block is placed and nothing goes in. */
    public static void sneakingTurnsWithAnythingInHand(GameTestHelper test) {
        var drawer = place(test, ModBlocks.HAND_WIRE_DRAWER.get(), AT);
        var player = player(test, AT);
        drawer.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(ModItems.COPPER_PLATE.get()));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.COPPER_PLATE.get()));
        turnClick(test, player, AT);
        test.assertTrue(drawer.crank().turns() == 1, "A block in the main hand turns it: " + drawer.crank().turns());
        test.assertTrue(player.getMainHandItem().getCount() == 1 && test.getBlockState(AT.above()).isAir(), "and no cobblestone is placed");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.COPPER_PLATE.get(), 2));
        test.startSequence().thenExecuteAfter(HandCrank.COOLDOWN, () -> {
            turnClick(test, player, AT);
            test.assertTrue(drawer.crank().turns() == 2 && drawer.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 1
                    && player.getMainHandItem().getCount() == 2, "Plates in hand: it turns, and they stay in hand");
        }).thenSucceed();
    }

    /** Saved right after the turn that works a plate: one plate less and three wires more, once, and the result full lamp with nothing to work. */
    public static void savedRightAfterTheLastTurn(GameTestHelper test) {
        var drawer = place(test, ModBlocks.HAND_WIRE_DRAWER.get(), AT);
        var player = player(test, AT);
        drawer.setItem(HandMachineBlockEntity.MATERIAL, new ItemStack(ModItems.COPPER_PLATE.get(), 2));
        var registries = test.getLevel().registryAccess();
        var sequence = test.startSequence();
        for (int i = 0; i < HandWork.WIRE_DRAWER.turns(); i++) sequence = sequence.thenExecuteAfter(HandCrank.COOLDOWN, () -> drawer.turn(player));
        sequence.thenExecute(() -> {
            var tag = drawer.saveWithFullMetadata(registries);
            drawer.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
            test.assertTrue(drawer.getItem(HandMachineBlockEntity.MATERIAL).getCount() == 1 && drawer.getItem(HandMachineBlockEntity.RESULT).getCount() == 3,
                    "One plate less, three wires more: " + drawer.getItem(0) + ", " + drawer.getItem(1));
            test.assertTrue(drawer.busy(), "The turn still goes after loading");
            test.assertTrue(drawer.getUpdateTag(registries).getLongOr("sent_at", -1) == test.getLevel().getGameTime(),
                    "The client is told the server's time with it, to draw the turn as far along as it is");
            test.assertTrue(drawer.crank().turns() == 0 && drawer.worked().is(ModItems.COPPER_PLATE.get()), "and the plate being drawn comes back too");
            test.assertTrue(HandMachineBlockEntity.wouldTurn(HandWork.WIRE_DRAWER, ItemStack.EMPTY, new ItemStack(ModItems.COPPER_WIRE.get(), 64)) == HandCrank.Turn.FULL,
                    "With nothing left, a full result slot still shows full");
            test.assertTrue(HandMachineBlockEntity.wouldTurn(HandWork.WIRE_DRAWER, ItemStack.EMPTY, new ItemStack(ModItems.COPPER_WIRE.get(), 63)) == HandCrank.Turn.FULL,
                    "63 wires leave no room for the next three: full");
            test.assertTrue(HandMachineBlockEntity.wouldTurn(HandWork.WIRE_DRAWER, ItemStack.EMPTY, new ItemStack(ModItems.COPPER_WIRE.get(), 61)) == HandCrank.Turn.NOTHING,
                    "and with room for three, nothing to draw");
            // Clicked with no plate and 63 wires, it says to take the wires out, as the screen does.
            drawer.setItem(HandMachineBlockEntity.MATERIAL, ItemStack.EMPTY);
            drawer.setItem(HandMachineBlockEntity.RESULT, new ItemStack(ModItems.COPPER_WIRE.get(), 63));
        }).thenExecuteAfter(HandCrank.COOLDOWN, () -> {
            test.assertTrue(drawer.turn(player) == HandCrank.Turn.FULL, "No plate and 63 wires: full, not nothing to draw");
        }).thenSucceed();
    }
}
