package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.LiquidGameTest.LAVA;
import static com.asagistudio.caac.block.transport.LiquidGameTest.WATER;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.item.liquid.LiquidSample;
import com.asagistudio.caac.item.liquid.SimpleLiquidTank;
import com.asagistudio.caac.menu.LiquidStorageMenu;
import com.asagistudio.caac.menu.TransporterMenu;
import com.asagistudio.caac.network.payload.ConfigAction;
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
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

/**
 * A player keeps liquids in a Simple Liquid Storage: through a terminal they pour in a water bucket and a full tank
 * of lava and draw them out again, fill the tank at a pool, and set a transporter's filter with a water bucket so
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
    /** Clicks liquid storage slot {@code slot} holding {@code held}; answers what the cursor holds after. */
    private static ItemStack click(ServerPlayer player, LiquidStorageMenu menu, int slot, ItemStack held) {
        menu.setCarried(held);
        menu.edit(player, "slot", "", slot);
        return menu.getCarried();
    }
    private static ItemStack tank(FluidStack liquid) {
        var tank = new ItemStack(ModItems.LIQUID_TANK.get());
        tank.set(ModItems.LIQUID.get(), SimpleFluidContent.copyOf(liquid));
        return tank;
    }

    /** Buckets and the tank, poured in and drawn out through the terminal, and the tank used on a pool. */
    public static void bucketsAndTank(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var player = bench.player;
        var pc = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.LIQUID_STORAGE_CARD.get()));
        test.setBlock(new BlockPos(3, 1, 1), ModBlocks.TERMINAL.get());
        var terminal = test.getBlockEntity(new BlockPos(3, 1, 1), TerminalBlockEntity.class);
        var storage = pc.liquids(0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc, terminal), "The router powers the PC and the terminal"))
                .thenExecute(() -> {
                    open(player, terminal, Direction.SOUTH);
                    act(player, Direction.SOUTH, "set", "192.168.1.30", 0);
                    act(player, Direction.SOUTH, "connect", "192.168.1.10", 0);
                    test.assertTrue(player.containerMenu instanceof LiquidStorageMenu, "The terminal opens the liquid storage");
                    var menu = (LiquidStorageMenu) player.containerMenu;

                    // A water bucket into slot 4, then the empty bucket draws it back.
                    var after = click(player, menu, 4, new ItemStack(Items.WATER_BUCKET));
                    test.assertTrue(after.is(Items.BUCKET) && storage.amount(4) == 1_000 && storage.liquid(4).equals(WATER),
                            "The bucket pours 1,000 mB of water into the clicked slot");
                    after = click(player, menu, 4, after);
                    test.assertTrue(after.is(Items.WATER_BUCKET) && storage.isEmpty(), "The empty bucket draws it back");

                    // A full tank of lava (64 B) fills one slot; an empty bucket on it takes one bucket.
                    after = click(player, menu, 0, tank(new FluidStack(Fluids.LAVA, SimpleLiquidTank.CAPACITY_MB)));
                    test.assertTrue(SimpleLiquidTank.content(after).isEmpty() && storage.amount(0) == 64_000 && storage.liquid(0).equals(LAVA),
                            "The tank empties into slot 1: " + storage.amount(0));
                    test.assertTrue(click(player, menu, 0, new ItemStack(Items.BUCKET)).is(Items.LAVA_BUCKET) && storage.amount(0) == 63_000,
                            "A bucket takes one bucket of lava");
                    after = click(player, menu, 0, after);
                    test.assertTrue(SimpleLiquidTank.content(after).getAmount() == 63_000 && storage.isEmpty(), "The empty tank draws the rest");

                    // Water poured onto the lava's slot goes into the next empty slot.
                    after = click(player, menu, 0, tank(new FluidStack(Fluids.LAVA, 1_000)));
                    click(player, menu, 0, new ItemStack(Items.WATER_BUCKET));
                    test.assertTrue(storage.liquid(0).equals(LAVA) && storage.liquid(1).equals(WATER), "One liquid per slot");

                    // A stack of two empty buckets draws one bucket: one fills, one stays in the cursor.
                    after = click(player, menu, 1, new ItemStack(Items.BUCKET, 2));
                    test.assertTrue(storage.amount(1) == 0, "Two stacked buckets draw the water: " + storage.amount(1));
                    test.assertTrue(after.is(Items.BUCKET) && after.getCount() == 1 && player.getInventory().contains(new ItemStack(Items.WATER_BUCKET)),
                            "One bucket stays in the cursor and the water bucket goes to the inventory: " + after);
                    menu.setCarried(ItemStack.EMPTY);
                    player.closeContainer();

                    // At a pool the tank takes one bucket; sneaking, it places one back.
                    var pool = new BlockPos(1, 1, 7);
                    test.setBlock(pool.below(), Blocks.STONE);
                    test.setBlock(pool, Blocks.WATER);
                    var eye = test.absoluteVec(pool.getCenter().add(0, 1.2, 0));
                    player.snapTo(eye.x, eye.y - player.getEyeHeight(), eye.z, 0, 90);
                    var held = tank(FluidStack.EMPTY);
                    player.setItemInHand(InteractionHand.MAIN_HAND, held);
                    player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    var used = player.gameMode.useItem(player, test.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
                    var filled = SimpleLiquidTank.content(player.getItemInHand(InteractionHand.MAIN_HAND));
                    test.assertTrue(filled.getAmount() == 1_000 && test.getBlockState(pool).isAir(), "The tank takes the source: " + filled.getAmount() + " " + used + " at " + player.position() + " looking " + player.getXRot() + " pool " + test.absolutePos(pool) + " " + test.getBlockState(pool));
                    player.setShiftKeyDown(true);
                    player.gameMode.useItem(player, test.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
                    player.setShiftKeyDown(false);
                    test.assertTrue(SimpleLiquidTank.content(player.getItemInHand(InteractionHand.MAIN_HAND)).isEmpty()
                            && test.getBlockState(pool).is(Blocks.WATER), "Sneaking, the tank places it back");

                    // Onto that same water source, placing changes nothing, and the tank keeps its water.
                    player.setItemInHand(InteractionHand.MAIN_HAND, tank(new FluidStack(Fluids.WATER, 1_000)));
                    player.setShiftKeyDown(true);
                    player.gameMode.useItem(player, test.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
                    player.setShiftKeyDown(false);
                    test.assertTrue(SimpleLiquidTank.content(player.getItemInHand(InteractionHand.MAIN_HAND)).getAmount() == 1_000,
                            "Placing onto a source of the same water keeps the tank's water: "
                                    + SimpleLiquidTank.content(player.getItemInHand(InteractionHand.MAIN_HAND)).getAmount());

                    // Onto a slab, as with a bucket, the water goes into the slab itself, not above it; lava goes above.
                    var slab = new BlockPos(3, 1, 7);
                    test.setBlock(slab, Blocks.STONE_SLAB);
                    var over = test.absoluteVec(slab.getCenter().add(0, 1.2, 0));
                    player.snapTo(over.x, over.y - player.getEyeHeight(), over.z, 0, 90);
                    player.setItemInHand(InteractionHand.MAIN_HAND, tank(new FluidStack(Fluids.WATER, 2_000)));
                    player.setShiftKeyDown(true);
                    player.gameMode.useItem(player, test.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
                    player.setShiftKeyDown(false);
                    test.assertTrue(test.getBlockState(slab).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                            && test.getBlockState(slab.above()).isAir()
                            && SimpleLiquidTank.content(player.getItemInHand(InteractionHand.MAIN_HAND)).getAmount() == 1_000,
                            "The slab takes the water: " + test.getBlockState(slab) + ", above " + test.getBlockState(slab.above()));
                    test.setBlock(slab, Blocks.STONE_SLAB);
                    player.setItemInHand(InteractionHand.MAIN_HAND, tank(new FluidStack(Fluids.LAVA, 1_000)));
                    player.setShiftKeyDown(true);
                    player.gameMode.useItem(player, test.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
                    player.setShiftKeyDown(false);
                    test.assertTrue(test.getBlockState(slab.above()).is(Blocks.LAVA)
                            && !test.getBlockState(slab).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED),
                            "Lava does not go into the slab, but above it: " + test.getBlockState(slab.above()));
                    test.setBlock(slab.above(), Blocks.AIR);

                    // On top of the world, where no block can go, placing keeps the liquid in the tank.
                    var level = test.getLevel();
                    var top = new BlockPos(test.absolutePos(pool).getX(), level.getMaxY(), test.absolutePos(pool).getZ());
                    level.setBlock(top, Blocks.STONE.defaultBlockState(), 3);
                    player.snapTo(top.getX() + 0.5, top.getY() + 1.2 - player.getEyeHeight() + 1, top.getZ() + 0.5, 0, 90);
                    player.setItemInHand(InteractionHand.MAIN_HAND, tank(new FluidStack(Fluids.LAVA, 1_000)));
                    player.setShiftKeyDown(true);
                    player.gameMode.useItem(player, level, player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
                    player.setShiftKeyDown(false);
                    level.setBlock(top, Blocks.AIR.defaultBlockState(), 3);
                    test.assertTrue(SimpleLiquidTank.content(player.getItemInHand(InteractionHand.MAIN_HAND)).getAmount() == 1_000,
                            "Above the build height the lava stays in the tank");
                })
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
