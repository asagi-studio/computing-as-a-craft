package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.LiquidGameTest.LAVA;
import static com.asagistudio.caac.block.transport.LiquidGameTest.WATER;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.item.liquid.LiquidSample;
import com.asagistudio.caac.block.tank.LiquidTankBlockEntity;
import com.asagistudio.caac.menu.LiquidStorageMenu;
import com.asagistudio.caac.menu.TransporterMenu;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.network.payload.StorageClick;
import com.asagistudio.caac.network.transfer.FilterMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/**
 * A player keeps liquids in a Simple Liquid Storage: through a terminal they pour in a water bucket and draw it out
 * again, fill a placed tank with buckets for a liquid importer to send on, and set a transporter's filter with a water bucket so
 * that only the water flows on to a liquid exporter, while the lava stays.
 */
public final class LiquidAcceptance {
    private LiquidAcceptance() {}

    private static void act(ServerPlayer player, Direction face, String action, String ip, int port) {
        new ConfigAction(player.containerMenu.containerId, face, action, ip, port).apply(player);
    }
    private static void open(ServerPlayer player, NetworkDeviceEntity device, Direction face) {
        player.setPos(device.getBlockPos().getCenter());
        device.open(player, face);
    }
    /** Clicks the liquid storage grid on {@code clicked} (empty off a liquid) holding {@code held}; answers what the cursor holds after. */
    private static ItemStack click(ServerPlayer player, LiquidStorageMenu menu, FluidResource clicked, ItemStack held) {
        menu.setCarried(held);
        menu.storageClick(player, 0, false, ItemStack.EMPTY, clicked.isEmpty() ? net.neoforged.neoforge.fluids.FluidStack.EMPTY : clicked.toStack(1));
        return menu.getCarried();
    }
    /** The player clicks the block at {@code pos} on its {@code face} with what is in their main hand. */
    private static void use(GameTestHelper test, ServerPlayer player, BlockPos pos, Direction face) {
        var at = test.absolutePos(pos);
        var hit = new BlockHitResult(at.getCenter().relative(face, 0.5), face, at, false);
        player.gameMode.useItemOn(player, test.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND, hit);
    }

    /**
     * Buckets poured in and drawn out through the terminal; then a tank placed on the floor, filled with three water
     * buckets, and emptied over the network by a liquid importer stuck to it.
     */
    public static void bucketsAndTank(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var player = bench.player;
        var pc = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.LIQUID_STORAGE_CARD.get()));
        test.setBlock(new BlockPos(3, 1, 1), ModBlocks.TERMINAL.get());
        var terminal = test.getBlockEntity(new BlockPos(3, 1, 1), TerminalBlockEntity.class);
        var storage = pc.liquids(0);
        var importer = bench.liquidImporter(2, "192.168.1.20", TransportBench.air());
        var tankAt = bench.behind(2);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc, terminal), "The router powers the PC and the terminal"))
                .thenExecute(() -> {
                    open(player, terminal, Direction.SOUTH);
                    act(player, Direction.SOUTH, "set", "192.168.1.30", 0);
                    act(player, Direction.SOUTH, "connect", "192.168.1.10", 0);
                    test.assertTrue(player.containerMenu instanceof LiquidStorageMenu, "The terminal opens the liquid storage");
                    var menu = (LiquidStorageMenu) player.containerMenu;

                    // A water bucket onto an empty slot, then the empty bucket on the water draws it back.
                    var after = click(player, menu, FluidResource.EMPTY, new ItemStack(Items.WATER_BUCKET));
                    test.assertTrue(after.is(Items.BUCKET) && storage.amountOf(WATER) == 1_000 && storage.liquid(0).equals(WATER),
                            "The bucket pours 1,000 mB of water in");
                    after = click(player, menu, WATER, after);
                    test.assertTrue(after.is(Items.WATER_BUCKET) && storage.isEmpty(), "The empty bucket draws it back");

                    // Two clicks with an empty bucket before the cursor comes back: the second (still sent with the
                    // empty bucket the screen saw) does not pour the water just drawn back in.
                    storage.set(WATER, 3_000);
                    menu.setCarried(new ItemStack(Items.BUCKET));
                    var seen = new ItemStack(Items.BUCKET);
                    new StorageClick(menu.containerId, 0, false, seen, ItemStack.EMPTY, WATER.toStack(1)).apply(player);
                    new StorageClick(menu.containerId, 0, false, seen, ItemStack.EMPTY, WATER.toStack(1)).apply(player);
                    test.assertTrue(menu.getCarried().is(Items.WATER_BUCKET) && storage.amountOf(WATER) == 2_000,
                            "The second click, meant to draw, is dropped: " + storage.amountOf(WATER));
                    storage.set(WATER, 0);

                    // 64 B of lava: an empty bucket on it takes one bucket.
                    storage.set(LAVA, 64_000);
                    test.assertTrue(click(player, menu, LAVA, new ItemStack(Items.BUCKET)).is(Items.LAVA_BUCKET) && storage.amountOf(LAVA) == 63_000,
                            "A bucket takes one bucket of lava");

                    // Water poured onto the lava goes into its own kind.
                    click(player, menu, LAVA, new ItemStack(Items.WATER_BUCKET));
                    test.assertTrue(storage.liquid(0).equals(LAVA) && storage.liquid(1).equals(WATER) && storage.amountOf(LAVA) == 63_000, "One liquid per kind");
                    click(player, menu, FluidResource.EMPTY, new ItemStack(Items.WATER_BUCKET));
                    test.assertTrue(storage.kinds() == 2 && storage.amountOf(WATER) == 2_000, "More water joins the water, wherever it is poured");
                    click(player, menu, WATER, new ItemStack(Items.BUCKET));

                    // A stack of two empty buckets draws one bucket: one fills, one stays in the cursor.
                    after = click(player, menu, WATER, new ItemStack(Items.BUCKET, 2));
                    test.assertTrue(storage.amountOf(WATER) == 0, "Two stacked buckets draw the water: " + storage.amountOf(WATER));
                    test.assertTrue(after.is(Items.BUCKET) && after.getCount() == 1 && player.getInventory().contains(new ItemStack(Items.WATER_BUCKET)),
                            "One bucket stays in the cursor and the water bucket goes to the inventory: " + after);
                    menu.setCarried(ItemStack.EMPTY);
                    player.closeContainer();

                    // The player places a tank on the floor behind the importer, and pours in three water buckets.
                    player.getInventory().clearContent();
                    player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    test.setBlock(tankAt.below(), Blocks.STONE);
                    player.setPos(test.absoluteVec(tankAt.getCenter().add(0, 1, 2)));
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.LIQUID_TANK.get()));
                    use(test, player, tankAt.below(), Direction.UP);
                    test.assertTrue(test.getBlockState(tankAt).is(ModBlocks.LIQUID_TANK.get()), "The tank is placed: " + test.getBlockState(tankAt));
                    var tank = test.getBlockEntity(tankAt, LiquidTankBlockEntity.class);
                    for (int i = 0; i < 3; i++) {
                        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
                        use(test, player, tankAt, Direction.SOUTH);
                        test.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.BUCKET), "The bucket is emptied");
                    }
                    test.assertTrue(tank.liquid().equals(WATER) && tank.amount() == 3_000, "The tank holds three buckets: " + tank.amount());

                    // The importer stuck to it sends the water to the liquid storage.
                    importer.setTarget(player, TransportBench.ip("192.168.1.10"), 0);
                })
                .thenWaitUntil(() -> test.assertTrue(storage.total() == 66_000 && test.getBlockEntity(tankAt, LiquidTankBlockEntity.class).amount() == 0,
                        "The importer empties the tank into the storage (63 B of lava stay): " + storage.total()))
                .thenSucceed();
    }


    /** A water bucket in the transporter's filter sends only water; Shift names the bucket item instead. */
    public static void filterWater(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var player = bench.player;
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.LIQUID_STORAGE_CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()));
        test.setBlock(new BlockPos(3, 1, 1), ModBlocks.TERMINAL.get());
        var terminal = test.getBlockEntity(new BlockPos(3, 1, 1), TerminalBlockEntity.class);
        var exporter = bench.liquidExporter(4, "192.168.1.21", Blocks.CAULDRON);
        var storage = pc.liquids(0);
        storage.set(0, LAVA, 3_000);
        storage.set(1, WATER, 3_000);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc, terminal), "The router powers the PC and the terminal"))
                .thenExecute(() -> {
                    open(player, terminal, Direction.SOUTH);
                    act(player, Direction.SOUTH, "set", "192.168.1.30", 0);
                    act(player, Direction.SOUTH, "connect", "192.168.1.10", 1);
                    test.assertTrue(player.containerMenu instanceof TransporterMenu, "The terminal opens the transporter");
                    var menu = (TransporterMenu) player.containerMenu;
                    menu.edit(player, "mode", "", 0);
                    test.assertTrue(pc.transporter(1).filterMode() == FilterMode.LISTED, "Filter items only");

                    // A click with the water bucket names water; Shift names the bucket itself.
                    menu.setCarried(new ItemStack(Items.WATER_BUCKET));
                    menu.clicked(0, 0, ContainerInput.PICKUP, player);
                    menu.clicked(1, 0, ContainerInput.QUICK_MOVE, player);
                    var filter = pc.transporter(1).filter();
                    test.assertTrue(LiquidSample.liquid(filter.getItem(0)).equals(java.util.Optional.of(WATER)), "Slot 1 is water: " + filter.getItem(0));
                    test.assertTrue(filter.getItem(1).is(Items.WATER_BUCKET), "Slot 2 is the bucket item: " + filter.getItem(1));
                    test.assertTrue(menu.getCarried().is(Items.WATER_BUCKET), "A filter only names: the bucket stays in hand");
                    menu.setCarried(ItemStack.EMPTY);
                    menu.clicked(1, 0, ContainerInput.PICKUP, player);
                    test.assertTrue(filter.getItem(1).isEmpty(), "An empty hand clears a slot");

                    menu.edit(player, "from", "192.168.1.10", 0);
                    menu.edit(player, "to", "192.168.1.21", 0);
                    player.closeContainer();
                })
                .thenWaitUntil(() -> test.assertTrue(LiquidGameTest.fullOfWater(test, bench.behind(4)) && exporter.bufferAmount() == 2_000,
                        "All the water reaches the exporter: " + exporter.bufferAmount()))
                .thenIdle(20)
                .thenExecute(() -> test.assertTrue(storage.liquid(0).equals(LAVA) && storage.amount(0) == 3_000 && storage.total() == 3_000,
                        "The lava stays: " + storage.total()))
                .thenSucceed();
    }
}
