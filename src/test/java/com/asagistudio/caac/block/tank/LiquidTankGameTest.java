package com.asagistudio.caac.block.tank;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * The Simple Liquid Tank is a block: buckets pour in and draw out one bucket a click, pipes fill and drain it on every
 * face, and it keeps its liquid in the item when it is broken.
 */
public final class LiquidTankGameTest {
    private LiquidTankGameTest() {}

    static final FluidResource WATER = FluidResource.of(Fluids.WATER), LAVA = FluidResource.of(Fluids.LAVA);
    private static final BlockPos FLOOR = new BlockPos(1, 0, 1), AT = FLOOR.above();

    private static LiquidTankBlockEntity tank(GameTestHelper test) {
        test.setBlock(FLOOR, Blocks.STONE);
        test.setBlock(AT, ModBlocks.LIQUID_TANK.get());
        return test.getBlockEntity(AT, LiquidTankBlockEntity.class);
    }
    private static ServerPlayer player(GameTestHelper test, GameType mode) {
        var player = GameTestPlayers.player(test);
        player.setGameMode(mode);
        player.getInventory().clearContent();
        player.setPos(test.absoluteVec(AT.getCenter().add(0, 0, 2)));
        return player;
    }
    /** The player clicks {@code pos} on {@code face} holding {@code held} in the main hand; answers what the hand holds after. */
    private static ItemStack click(GameTestHelper test, ServerPlayer player, BlockPos pos, Direction face, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var at = test.absolutePos(pos);
        var hit = new BlockHitResult(at.getCenter().relative(face, 0.5), face, at, false);
        player.gameMode.useItemOn(player, test.getLevel(), held, InteractionHand.MAIN_HAND, hit);
        return player.getItemInHand(InteractionHand.MAIN_HAND);
    }

    /** Buckets pour in and draw out one bucket a click; nothing moves when the tank is full or holds another liquid. */
    public static void buckets(GameTestHelper test) {
        var tank = tank(test);
        var player = player(test, GameType.SURVIVAL);
        var held = click(test, player, AT, Direction.SOUTH, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(held.is(Items.BUCKET) && tank.liquid().equals(WATER) && tank.amount() == 1_000,
                "A water bucket pours one bucket: " + held + ", " + tank.amount());
        held = click(test, player, AT, Direction.SOUTH, new ItemStack(Items.LAVA_BUCKET));
        test.assertTrue(held.is(Items.LAVA_BUCKET) && tank.amount() == 1_000 && test.getBlockState(AT.south()).isAir(),
                "Lava does not go into water, and is not poured out beside the tank: " + test.getBlockState(AT.south()));
        held = click(test, player, AT, Direction.SOUTH, new ItemStack(Items.BUCKET));
        test.assertTrue(held.is(Items.WATER_BUCKET) && tank.amount() == 0, "An empty bucket draws it back: " + held);

        // From a stack of empty buckets one fills; it goes to the inventory, the rest stay in hand.
        tank.set(WATER, 2_000);
        held = click(test, player, AT, Direction.SOUTH, new ItemStack(Items.BUCKET, 3));
        test.assertTrue(held.is(Items.BUCKET) && held.getCount() == 2 && player.getInventory().contains(new ItemStack(Items.WATER_BUCKET))
                && tank.amount() == 1_000, "One of three buckets fills: " + held + ", " + tank.amount());

        // A bucket moves a whole bucket or nothing: with half a bucket of room, the water stays in the bucket.
        tank.set(WATER, 63_500);
        held = click(test, player, AT, Direction.SOUTH, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(held.is(Items.WATER_BUCKET) && tank.amount() == 63_500, "Half a bucket of room takes no bucket: " + tank.amount());

        // A full tank takes no more.
        tank.set(WATER, LiquidTankBlockEntity.CAPACITY_MB);
        held = click(test, player, AT, Direction.SOUTH, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(held.is(Items.WATER_BUCKET) && tank.amount() == 64_000 && test.getBlockState(AT.south()).isAir(),
                "A full tank keeps the bucket full: " + held);

        // An empty hand only tells how much it holds; a block in hand is placed against the tank.
        click(test, player, AT, Direction.SOUTH, ItemStack.EMPTY);
        test.assertTrue(tank.amount() == 64_000, "An empty hand changes nothing");
        held = click(test, player, AT, Direction.UP, new ItemStack(Blocks.STONE));
        test.assertTrue(test.getBlockState(AT.above()).is(Blocks.STONE) && held.isEmpty(), "Stone is placed on the tank: " + test.getBlockState(AT.above()));

        // The tank item is no container: it cannot fill or empty anything in hand (or in a liquid storage slot).
        test.assertTrue(ItemAccess.forStack(new ItemStack(ModItems.LIQUID_TANK.get())).getCapability(Capabilities.Fluid.ITEM) == null,
                "The tank item is no liquid container");
        test.succeed();
    }

    /**
     * In creative, a bucket works the tank as it does a cauldron (the bucket in hand stays as it was), and no tank is
     * ever handed out: the bug of tanks multiplying in creative is gone.
     */
    public static void creativeBuckets(GameTestHelper test) {
        var tank = tank(test);
        var player = player(test, GameType.CREATIVE);
        var held = click(test, player, AT, Direction.SOUTH, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(tank.amount() == 1_000 && held.is(Items.WATER_BUCKET), "Creative: the tank takes a bucket, the bucket stays full");
        click(test, player, AT, Direction.SOUTH, new ItemStack(Items.BUCKET));
        test.assertTrue(tank.amount() == 0, "Creative: an empty bucket draws it");
        int tanks = 0;
        for (var stack : player.getInventory().getNonEquipmentItems()) if (stack.is(ModItems.LIQUID_TANK.get())) tanks += stack.getCount();
        test.assertTrue(tanks == 0, "No tank is handed out: " + tanks);
        test.succeed();
    }

    /**
     * With an empty main hand and a bucket in the off hand, the off hand works the tank (the client tries the main hand,
     * then the off hand). Another mod's container with some liquid only pours in, as much as fits; clicked on a full
     * tank, it takes nothing out of it.
     */
    public static void offHandAndOtherContainers(GameTestHelper test) {
        var tank = tank(test);
        var player = player(test, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.WATER_BUCKET));
        var at = test.absolutePos(AT);
        var hit = new BlockHitResult(at.getCenter().relative(Direction.SOUTH, 0.5), Direction.SOUTH, at, false);
        var main = player.gameMode.useItemOn(player, test.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        test.assertFalse(main.consumesAction(), "The empty main hand lets the off hand go: " + main);
        player.gameMode.useItemOn(player, test.getLevel(), player.getOffhandItem(), InteractionHand.OFF_HAND, hit);
        test.assertTrue(tank.amount() == 1_000 && player.getOffhandItem().is(Items.BUCKET), "The off hand's bucket pours: " + tank.amount());
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        // A container holding 2 B of water, like another mod's tank.
        var container = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 4_000);
        container.set(0, WATER, 2_000);
        tank.set(WATER, 63_500);
        var moved = tank.bucket(container, player);
        test.assertTrue(moved.getAmount() == 500 && tank.amount() == 64_000 && container.getAmountAsLong(0) == 1_500,
                "Only what fits goes in: " + moved.getAmount());
        moved = tank.bucket(container, player);
        test.assertTrue(moved.isEmpty() && tank.amount() == 64_000 && container.getAmountAsLong(0) == 1_500,
                "A full tank does not fill the container instead: " + container.getAmountAsLong(0));
        // An empty container draws one bucket.
        var empty = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 4_000);
        moved = tank.bucket(empty, player);
        test.assertTrue(moved.getAmount() == 1_000 && tank.amount() == 63_000, "An empty container draws one bucket: " + moved.getAmount());
        test.succeed();
    }

    /** Saved and loaded in place, it keeps its liquid; a damaged save never gives it a missing slot or more than 64 B. */
    public static void saveAndLoad(GameTestHelper test) {
        var tank = tank(test);
        var registries = test.getLevel().registryAccess();
        tank.set(WATER, 21_500);
        var tag = tank.saveWithFullMetadata(registries);
        tank.set(WATER, 0);
        tank.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
        test.assertTrue(tank.liquid().equals(WATER) && tank.amount() == 21_500, "The water comes back: " + tank.amount());
        // The client is sent the liquid too, to draw its height.
        var update = tank.getUpdateTag(registries);
        tank.set(WATER, 0);
        tank.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, update));
        test.assertTrue(tank.amount() == 21_500, "The update for the client holds the water: " + tank.amount());

        // A save with more than fits: it holds 64 B.
        var big = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 200_000);
        big.set(0, WATER, 100_000);
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, registries);
        big.serialize(out.child("liquid"));
        tank.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, out.buildResult()));
        test.assertTrue(tank.amount() == 64_000, "More than fits is cut to 64 B: " + tank.amount());
        // A save with no slot at all: empty, and still one slot to pour into.
        var none = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(0, 1_000);
        out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, registries);
        none.serialize(out.child("liquid"));
        tank.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, out.buildResult()));
        test.assertTrue(tank.amount() == 0 && tank.tank().size() == 1, "No slot saved: empty, one slot");
        var player = player(test, GameType.SURVIVAL);
        click(test, player, AT, Direction.SOUTH, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(tank.amount() == 1_000, "It still takes a bucket");
        test.succeed();
    }

    /** Other mods' pipes fill and drain it on every face: one liquid, 64 B at most. */
    public static void pipes(GameTestHelper test) {
        var tank = tank(test);
        var pos = test.absolutePos(AT);
        for (var face : Direction.values()) {
            var pipe = test.getLevel().getCapability(Capabilities.Fluid.BLOCK, pos, face);
            test.assertTrue(pipe != null, "A pipe reaches it on the " + face + " face");
        }
        var pipe = test.getLevel().getCapability(Capabilities.Fluid.BLOCK, pos, Direction.NORTH);
        try (var tx = Transaction.openRoot()) {
            int in = pipe.insert(WATER, 100_000, tx);
            int lava = pipe.insert(LAVA, 1_000, tx);
            tx.commit();
            test.assertTrue(in == 64_000 && lava == 0, "64 B of water go in, and no lava: " + in + ", " + lava);
        }
        try (var tx = Transaction.openRoot()) {
            int out = pipe.extract(WATER, 10_000, tx);
            tx.commit();
            test.assertTrue(out == 10_000 && tank.amount() == 54_000, "A pipe drains it: " + tank.amount());
        }
        test.succeed();
    }

    /** Whether a tank's drop is there to be found (an item in a chunk whose entities are not loaded yet is found later). */
    private static void waitForDrop(GameTestHelper test) {
        test.assertTrue(!drops(test).isEmpty(), "The tank drops");
    }
    private static java.util.List<ItemEntity> drops(GameTestHelper test) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(AT)).inflate(6),
                item -> item.getItem().is(ModItems.LIQUID_TANK.get()));
    }
    private static ItemStack dropped(GameTestHelper test) {
        var items = drops(test);
        test.assertTrue(items.size() == 1, "The tank drops once: " + items.size());
        var stack = items.getFirst().getItem().copy();
        items.getFirst().discard();
        return stack;
    }

    /** Broken in survival, the item keeps 21,500 mB of water and shows a bar; placed again, the tank holds the same. */
    public static void keepsLiquid(GameTestHelper test) {
        tank(test).set(WATER, 21_500);
        var player = player(test, GameType.SURVIVAL);
        test.getLevel().destroyBlock(test.absolutePos(AT), true, player);
        test.startSequence()
                .thenWaitUntil(() -> waitForDrop(test))
                .thenExecute(() -> {
                    var stack = dropped(test);
                    var held = LiquidTankItem.content(stack);
                    test.assertTrue(held.getAmount() == 21_500 && held.copy().getFluid() == Fluids.WATER, "The item keeps the water: " + held.getAmount());
                    test.assertTrue(stack.isBarVisible() && stack.getBarWidth() == 4, "A bar shows it: " + stack.getBarWidth());
                    click(test, player, FLOOR, Direction.UP, stack);
                    test.assertTrue(test.getBlockState(AT).is(ModBlocks.LIQUID_TANK.get()), "The tank is placed again");
                    var tank = test.getBlockEntity(AT, LiquidTankBlockEntity.class);
                    test.assertTrue(tank.liquid().equals(WATER) && tank.amount() == 21_500, "It holds the same water: " + tank.amount());
                    tank.set(WATER, 0);
                    test.getLevel().destroyBlock(test.absolutePos(AT), true, player);
                })
                .thenWaitUntil(() -> waitForDrop(test))
                .thenExecute(() -> {
                    var empty = dropped(test);
                    test.assertTrue(!empty.has(ModItems.LIQUID.get()) && !empty.isBarVisible(), "An empty tank drops a plain item");
                    test.assertTrue(empty.getMaxStackSize() == 64, "Empty tanks stack: " + empty.getMaxStackSize());
                })
                .thenSucceed();
    }

    /** Broken in creative, a tank with liquid still drops itself with it, like a shulker box. */
    public static void creativeKeepsLiquid(GameTestHelper test) {
        tank(test).set(LAVA, 3_000);
        var player = player(test, GameType.CREATIVE);
        player.gameMode.destroyBlock(test.absolutePos(AT));
        test.assertTrue(test.getBlockState(AT).isAir(), "The tank is gone");
        test.startSequence()
                .thenWaitUntil(() -> waitForDrop(test))
                .thenExecute(() -> {
                    var held = LiquidTankItem.content(dropped(test));
                    test.assertTrue(held.getAmount() == 3_000 && held.copy().getFluid() == Fluids.LAVA, "The dropped tank keeps its lava");
                })
                .thenSucceed();
    }

    /** Blown up, a tank always drops, with its liquid. */
    public static void explosionKeepsLiquid(GameTestHelper test) {
        tank(test).set(WATER, 1_000);
        var at = test.absoluteVec(AT.getCenter());
        test.getLevel().explode(null, at.x, at.y, at.z, 3, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(test.getBlockState(AT).isAir(), "The blast breaks the tank"))
                .thenWaitUntil(() -> waitForDrop(test))
                .thenExecute(() -> test.assertTrue(LiquidTankItem.content(dropped(test)).getAmount() == 1_000, "The dropped tank keeps its water"))
                .thenSucceed();
    }
}
