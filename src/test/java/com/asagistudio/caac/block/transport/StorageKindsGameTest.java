package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.LiquidGameTest.LAVA;
import static com.asagistudio.caac.block.transport.LiquidGameTest.WATER;
import static com.asagistudio.caac.block.transport.TransportBench.ip;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.KindOrder;
import com.asagistudio.caac.menu.StorageMenu;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.network.payload.StorageClick;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.FilterMode;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * The Simple Storage counted by kind (54 kinds, 6,912 items), and the Simple Data Transporter taking kinds in turn
 * (items and liquid).
 */
public final class StorageKindsGameTest {
    private StorageKindsGameTest() {}

    private static ItemStack named(Item item, int n) {
        var stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(item + " " + n));
        return stack;
    }
    private static ItemStack card(Item card) { return new ItemStack(card); }

    /**
     * A kind is an item down to its components: unworn swords are one kind, a worn one and an enchanted one each a
     * kind of their own. Items that stack to 1 count up in one kind. The kinds survive saving, and a broken PC drops
     * them in stacks of their own size.
     */
    public static void kindsByComponents(GameTestHelper test) {
        var bench = new TransportBench(test, 2);
        var pc = bench.pc(1, false, "192.168.1.10", card(ModItems.CARD.get()));
        var storage = pc.storage(0);
        storage.insert(new ItemStack(Items.DIAMOND_SWORD));
        storage.insert(new ItemStack(Items.DIAMOND_SWORD));
        test.assertTrue(storage.kinds() == 1 && storage.count(0) == 2, "Two unworn diamond swords are one kind of two");
        var worn = new ItemStack(Items.DIAMOND_SWORD);
        worn.setDamageValue(100);
        storage.insert(worn);
        var sharp = new ItemStack(Items.DIAMOND_SWORD);
        sharp.enchant(test.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 1);
        storage.insert(sharp);
        storage.insert(sharp.copy());
        test.assertTrue(storage.kinds() == 3 && storage.countOf(ItemResource.of(worn)) == 1 && storage.countOf(ItemResource.of(sharp)) == 2,
                "A worn sword and an enchanted sword are kinds of their own");
        storage.insert(new ItemStack(Items.WATER_BUCKET));
        storage.insert(new ItemStack(Items.WATER_BUCKET));
        storage.insert(new ItemStack(Items.COBBLESTONE, 64));
        storage.insert(new ItemStack(Items.COBBLESTONE, 66));
        test.assertTrue(storage.countOf(ItemResource.of(new ItemStack(Items.WATER_BUCKET))) == 2 && storage.kinds() == 5
                && storage.countOf(ItemResource.of(new ItemStack(Items.COBBLESTONE))) == 130, "Buckets and cobblestone count up, one kind each");

        var registries = test.getLevel().registryAccess();
        var saved = (PcBlockEntity) BlockEntity.loadStatic(pc.getBlockPos(), pc.getBlockState(), pc.saveWithFullMetadata(registries), registries);
        test.assertTrue(saved != null && saved.storage(0).kinds() == 5 && saved.storage(0).total() == storage.total()
                && saved.storage(0).countOf(ItemResource.of(sharp)) == 2, "The kinds survive saving");

        test.destroyBlock(new BlockPos(1, 1, 1));
        var drops = test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(new BlockPos(1, 1, 1))).inflate(2));
        var cobble = new ArrayList<Integer>();
        int swords = 0, buckets = 0;
        for (var drop : drops) {
            var stack = drop.getItem();
            if (stack.is(Items.COBBLESTONE)) cobble.add(stack.getCount());
            if (stack.is(Items.DIAMOND_SWORD)) {
                test.assertTrue(stack.getCount() == 1, "A sword drops one to a stack");
                swords++;
            }
            if (stack.is(Items.WATER_BUCKET)) buckets += stack.getCount();
        }
        cobble.sort(null);
        test.assertTrue(cobble.equals(java.util.List.of(2, 64, 64)), "130 cobblestone drop as 64, 64 and 2: " + cobble);
        test.assertTrue(swords == 5 && buckets == 2, "Five swords and two water buckets drop: " + swords + ", " + buckets);
        test.succeed();
    }

    /**
     * An importer sends cobblestone to a storage one item short of 6,912: one goes in, the rest stays in the chest. A
     * storage holding 54 kinds takes no 55th kind, though it has room.
     */
    public static void fullAndKindsFullStayWithSender(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", card(ModItems.CARD.get()), card(ModItems.CARD.get()));
        pc.storage(0).setItem(0, new ItemStack(Items.STONE, TransferSettings.STORAGE_CAPACITY - 1));
        for (int kind = 0; kind < TransferSettings.STORAGE_KINDS; kind++) pc.storage(1).insert(named(Items.STONE, kind));
        var importer = bench.importer(2, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 3));
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.FULL, "Then the storage is full: " + importer.status()))
                .thenExecute(() -> {
                    test.assertTrue(pc.storage(0).total() == TransferSettings.STORAGE_CAPACITY && chest.getItem(0).getCount() == 2,
                            "One cobblestone fits, two stay in the chest: " + pc.storage(0).total());
                    importer.setTarget(bench.player, ip("192.168.1.10"), 1);
                })
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.FULL, "54 kinds: a 55th is full: " + importer.status()))
                .thenIdle(20)
                .thenExecute(() -> test.assertTrue(chest.getItem(0).getCount() == 2 && pc.storage(1).kinds() == TransferSettings.STORAGE_KINDS
                        && pc.storage(1).total() == TransferSettings.STORAGE_KINDS, "The cobblestone stays in the chest"))
                .thenSucceed();
    }

    /** A transporter whose filter names charcoal and oak log takes them in turn, though charcoal is held by the hundred. */
    public static void transporterTakesKindsInTurn(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", card(ModItems.CARD.get()), card(ModItems.TRANSPORTER_CARD.get()), card(ModItems.CARD.get()));
        pc.storage(0).insert(new ItemStack(Items.CHARCOAL, 640));
        pc.storage(0).insert(new ItemStack(Items.OAK_LOG, 5));
        pc.storage(0).insert(new ItemStack(Items.DIRT, 64));
        var transporter = pc.transporter(1);
        transporter.filter().setItem(0, new ItemStack(Items.CHARCOAL));
        transporter.filter().setItem(1, new ItemStack(Items.OAK_LOG));
        transporter.setFilterMode(FilterMode.LISTED);
        transporter.setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        transporter.setTo(Endpoint.of(ip("192.168.1.10"), 2));
        var out = pc.storage(2);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(out.total() >= 4, "Four sent"))
                .thenExecute(() -> test.assertTrue(out.countOf(ItemResource.of(Items.CHARCOAL)) == 2 && out.countOf(ItemResource.of(Items.OAK_LOG)) == 2
                        && out.countOf(ItemResource.of(Items.DIRT)) == 0, "Charcoal, oak log, charcoal, oak log: " + out.getItem(0) + " " + out.getItem(1)))
                .thenSucceed();
    }

    /**
     * The destination holds 54 kinds, charcoal among them but no oak log: the transporter passes the refused oak log
     * over (first in the storage) and goes on sending charcoal.
     */
    public static void transporterPassesARefusedKind(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", card(ModItems.CARD.get()), card(ModItems.TRANSPORTER_CARD.get()), card(ModItems.CARD.get()));
        pc.storage(0).insert(new ItemStack(Items.OAK_LOG, 5));
        pc.storage(0).insert(new ItemStack(Items.CHARCOAL, 10));
        var out = pc.storage(2);
        out.insert(new ItemStack(Items.CHARCOAL));
        for (int kind = 1; kind < TransferSettings.STORAGE_KINDS; kind++) out.insert(named(Items.STONE, kind));
        var transporter = pc.transporter(1);
        transporter.setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        transporter.setTo(Endpoint.of(ip("192.168.1.10"), 2));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(out.countOf(ItemResource.of(Items.CHARCOAL)) >= 4, "Charcoal goes on"))
                .thenExecute(() -> test.assertTrue(pc.storage(0).countOf(ItemResource.of(Items.OAK_LOG)) == 5
                        && transporter.status() == TransferStatus.SENDING, "The oak log stays: " + transporter.status()))
                .thenWaitUntil(() -> test.assertTrue(pc.storage(0).countOf(ItemResource.of(Items.CHARCOAL)) == 0, "All the charcoal goes"))
                .thenWaitUntil(() -> test.assertTrue(transporter.status() == TransferStatus.FULL, "Then only the oak log is left, refused: " + transporter.status()))
                .thenSucceed();
    }

    /** Liquid too: water and lava leave a liquid storage in turn, a bucket at a time. */
    public static void liquidTakesKindsInTurn(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", card(ModItems.LIQUID_STORAGE_CARD.get()), card(ModItems.TRANSPORTER_CARD.get()),
                card(ModItems.LIQUID_STORAGE_CARD.get()));
        pc.liquids(0).fill(WATER, 20_000);
        pc.liquids(0).fill(LAVA, 3_000);
        var transporter = pc.transporter(1);
        transporter.setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        transporter.setTo(Endpoint.of(ip("192.168.1.10"), 2));
        var out = pc.liquids(2);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(out.total() >= 4_000, "Four buckets sent"))
                .thenExecute(() -> test.assertTrue(out.amountOf(WATER) == 2_000 && out.amountOf(LAVA) == 2_000,
                        "Water, lava, water, lava: " + out.amountOf(WATER) + " / " + out.amountOf(LAVA)))
                .thenSucceed();
    }

    /**
     * The player opens a Simple Storage from a terminal, puts items in with Shift, finds the iron by searching for
     * "iron", takes a stack, half a stack and a stack into the inventory, puts what is in the cursor back (it joins its
     * kind wherever it is clicked), and keeps an item in the cursor once the storage is full.
     */
    public static void terminalSearchAndTake(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var player = bench.player;
        var pc = bench.pc(1, false, "192.168.1.10", card(ModItems.CARD.get()));
        test.setBlock(new BlockPos(3, 1, 1), ModBlocks.TERMINAL.get());
        var terminal = test.getBlockEntity(new BlockPos(3, 1, 1), TerminalBlockEntity.class);
        var storage = pc.storage(0);
        storage.insert(new ItemStack(Items.COBBLESTONE, 3_000));
        storage.insert(new ItemStack(Items.IRON_INGOT, 24));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc, terminal), "The router powers the PC and the terminal"))
                .thenExecute(() -> {
                    player.setPos(terminal.getBlockPos().getCenter());
                    terminal.open(player, Direction.SOUTH);
                    new ConfigAction(player.containerMenu.containerId, Direction.SOUTH, "set", "192.168.1.30", 0).apply(player);
                    new ConfigAction(player.containerMenu.containerId, Direction.SOUTH, "connect", "192.168.1.10", 0).apply(player);
                    test.assertTrue(player.containerMenu instanceof StorageMenu, "The terminal opens the storage");
                    var menu = (StorageMenu) player.containerMenu;

                    // Shift-click 96 raw iron from the inventory: a new kind.
                    player.getInventory().setItem(9, new ItemStack(Items.RAW_IRON, 64));
                    player.getInventory().setItem(10, new ItemStack(Items.RAW_IRON, 32));
                    menu.quickMoveStack(player, 0);
                    menu.quickMoveStack(player, 1);
                    menu.broadcastChanges();
                    test.assertTrue(menu.shown().size() == 3 && storage.countOf(ItemResource.of(Items.RAW_IRON)) == 96
                            && player.getInventory().getItem(9).isEmpty(), "96 raw iron go in as one kind");

                    // The screen searches "iron": raw iron and the iron ingot, most first.
                    var names = new ArrayList<String>();
                    var amounts = new ArrayList<Long>();
                    for (var entry : menu.shown()) {
                        names.add(entry.kind().getHoverName().getString());
                        amounts.add((long) entry.count());
                    }
                    var found = KindOrder.shown(names, amounts, "iron", false);
                    test.assertTrue(found.size() == 2 && menu.shown().get(found.get(0)).kind().is(Items.RAW_IRON)
                            && menu.shown().get(found.get(1)).kind().is(Items.IRON_INGOT), "The search finds the two irons: " + names);
                    var rawIron = menu.shown().get(found.get(0)).kind();

                    // A click takes a stack (64), a right click half of a stack (the 32 left: 16).
                    new StorageClick(menu.containerId, 0, false, ItemStack.EMPTY, rawIron, FluidStack.EMPTY).apply(player);
                    test.assertTrue(menu.getCarried().is(Items.RAW_IRON) && menu.getCarried().getCount() == 64, "A click takes a stack");
                    // A second take sent before the cursor came back (the server already has raw iron in the cursor)
                    // is dropped: it neither puts the raw iron back nor takes more.
                    new StorageClick(menu.containerId, 0, false, ItemStack.EMPTY, rawIron, FluidStack.EMPTY).apply(player);
                    test.assertTrue(menu.getCarried().getCount() == 64 && storage.countOf(ItemResource.of(Items.RAW_IRON)) == 32,
                            "A click meant to take, with the cursor full on the server, does nothing");
                    // Clicking on the cobblestone with raw iron in the cursor puts it back with the raw iron.
                    new StorageClick(menu.containerId, 0, false, menu.getCarried().copy(), menu.shown().get(0).kind(), FluidStack.EMPTY).apply(player);
                    test.assertTrue(menu.getCarried().isEmpty() && storage.countOf(ItemResource.of(Items.RAW_IRON)) == 96 && storage.kinds() == 3,
                            "Put back, it joins its own kind");
                    new StorageClick(menu.containerId, 0, false, ItemStack.EMPTY, rawIron, FluidStack.EMPTY).apply(player);
                    new StorageClick(menu.containerId, 1, false, menu.getCarried().copy(), ItemStack.EMPTY, FluidStack.EMPTY).apply(player);
                    test.assertTrue(menu.getCarried().getCount() == 63 && storage.countOf(ItemResource.of(Items.RAW_IRON)) == 33,
                            "A right click with the cursor puts one in");
                    new StorageClick(menu.containerId, 0, false, menu.getCarried().copy(), ItemStack.EMPTY, FluidStack.EMPTY).apply(player);
                    new StorageClick(menu.containerId, 1, false, ItemStack.EMPTY, rawIron, FluidStack.EMPTY).apply(player);
                    test.assertTrue(menu.getCarried().getCount() == 32 && storage.countOf(ItemResource.of(Items.RAW_IRON)) == 64,
                            "A right click takes half a stack: " + menu.getCarried().getCount());
                    new StorageClick(menu.containerId, 0, false, menu.getCarried().copy(), ItemStack.EMPTY, FluidStack.EMPTY).apply(player);

                    // Shift and a click: a stack into the inventory.
                    new StorageClick(menu.containerId, 0, true, ItemStack.EMPTY, rawIron, FluidStack.EMPTY).apply(player);
                    test.assertTrue(storage.countOf(ItemResource.of(Items.RAW_IRON)) == 32 && player.getInventory().countItem(Items.RAW_IRON) == 64,
                            "Shift-click moves a stack to the inventory");

                    // Full: what is in the cursor stays there.
                    storage.insert(new ItemStack(Items.COBBLESTONE, TransferSettings.STORAGE_CAPACITY));
                    menu.setCarried(new ItemStack(Items.SAND, 16));
                    new StorageClick(menu.containerId, 0, false, menu.getCarried().copy(), ItemStack.EMPTY, FluidStack.EMPTY).apply(player);
                    test.assertTrue(menu.getCarried().getCount() == 16 && storage.total() == TransferSettings.STORAGE_CAPACITY,
                            "A full storage leaves the sand in the cursor");
                    test.assertTrue(menu.clickMenuButton(player, 0) && !(player.containerMenu instanceof StorageMenu), "Back returns to the terminal");
                })
                .thenSucceed();
    }
}
