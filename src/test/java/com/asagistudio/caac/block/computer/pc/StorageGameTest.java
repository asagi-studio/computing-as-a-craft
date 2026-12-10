package com.asagistudio.caac.block.computer.pc;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.service.Service;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import com.asagistudio.caac.menu.StorageMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class StorageGameTest {
    public static void run(GameTestHelper test) {
        BlockPos start = new BlockPos(1, 1, 1);
        test.setBlock(start, ModBlocks.PC.get());
        test.setBlock(start.east(), ModBlocks.CABLE.get());
        test.setBlock(start.east(2), ModBlocks.TERMINAL.get());
        // Power comes from a router on the cable; this one has no subnet, so addresses are typed freely.
        test.setBlock(start.east().north(), ModBlocks.ROUTER.get());
        com.asagistudio.caac.TestPower.charge(test.getBlockEntity(start.east().north(), com.asagistudio.caac.block.router.RouterBlockEntity.class));
        PcBlockEntity pc = test.getBlockEntity(start, PcBlockEntity.class);
        TerminalBlockEntity terminal = test.getBlockEntity(start.east(2), TerminalBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(terminal.getBlockPos().getCenter());
        test.assertTrue("no_dhcp".equals(pc.assign(player, Direction.EAST, Optional.empty()).error())
                && pc.address(Direction.EAST).isEmpty(), "Auto IP needs a DHCP server");
        pc.assign(player, Direction.EAST, Ipv4Address.parse("10.0.0.1"));
        var pcIp = pc.address(Direction.EAST);
        test.assertTrue(new DeviceMenu(1, player.getInventory(), pc).slots.size() == 37, "PC exposes only the card and player inventory");
        test.assertTrue(pcIp.equals(Ipv4Address.parse("10.0.0.1")), "Manual address on a LAN whose router has no subnet");
        terminal.assign(player, Direction.WEST, pcIp);
        test.assertTrue(terminal.address(Direction.WEST).isEmpty(), "Reject duplicate address");
        terminal.assign(player, Direction.WEST, Ipv4Address.parse("10.0.0.2"));
        test.assertTrue(terminal.address(Direction.WEST).equals(Ipv4Address.parse("10.0.0.2")), "Second manual address");
        terminal.connect(player, Direction.WEST, pcIp.orElseThrow(), 0);
        test.assertFalse(player.containerMenu instanceof StorageMenu, "Missing application card");

        pc.card().setItem(0, new ItemStack(ModItems.CARD.get()));
        terminal.connect(player, Direction.WEST, pcIp.orElseThrow(), 0);
        StorageMenu remote = (StorageMenu) player.containerMenu;
        test.assertTrue(remote.slots.size() == 36 && remote.stillValid(player), "Remote storage: only the inventory is slots");
        terminal.connect(player, Direction.WEST, Ipv4Address.parse("10.0.0.99").orElseThrow(), 0);
        player.closeContainer();
        terminal.open(player, Direction.NORTH);
        test.assertTrue(player.containerMenu.getType() == DeviceMenu.STORAGE.get(), "Reopen last successful connection on its saved face");
        remote = (StorageMenu) player.containerMenu;
        test.assertTrue(remote.clickMenuButton(player, 0) && player.containerMenu instanceof DeviceMenu, "Back opens terminal settings");
        terminal.open(player, Direction.NORTH);
        remote = (StorageMenu) player.containerMenu;
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND));
        remote.quickMoveStack(player, 0);
        test.assertTrue(pc.storage(0).getItem(0).is(Items.DIAMOND) && player.getInventory().getItem(9).isEmpty(), "Shift-click puts it in the PC");

        var registries = test.getLevel().registryAccess();
        var legacyTarget = terminal.saveWithFullMetadata(registries);
        legacyTarget.remove("target_port");
        var legacyTerminal = (TerminalBlockEntity) BlockEntity.loadStatic(terminal.getBlockPos(), terminal.getBlockState(), legacyTarget, registries);
        test.assertTrue(legacyTerminal != null && legacyTerminal.saveWithFullMetadata(registries).getIntOr("target_port", -1) == 0,
                "Existing terminals default to application port 0");
        var restored = (PcBlockEntity) BlockEntity.loadStatic(pc.getBlockPos(), pc.getBlockState(), pc.saveWithFullMetadata(registries), registries);
        test.assertTrue(restored != null && restored.service(0).orElse(null) == Service.STORAGE && restored.storage(0).getItem(0).is(Items.DIAMOND)
                && restored.address(Direction.EAST).equals(pcIp), "Restored inventory, card and port");

        test.setBlock(start.above(), ModBlocks.CABLE.get());
        test.assertTrue(pc.address(Direction.UP).equals(pcIp) && remote.stillValid(player),
                "A second cable on the PC joins the same LAN with the same address");
        var otherPos = start.above().east(2);
        test.setBlock(otherPos, ModBlocks.PC.get());
        test.setBlock(otherPos.above(), ModBlocks.CABLE.get());
        var other = test.getBlockEntity(otherPos, PcBlockEntity.class);
        other.assign(player, Direction.WEST, pcIp);
        test.assertTrue(other.address(Direction.UP).equals(pcIp) && remote.stillValid(player), "Isolated LANs can reuse an address");
        test.setBlock(start.above().east(), ModBlocks.CABLE.get());
        test.assertFalse(remote.stillValid(player), "Merged LAN address conflict");
        test.setBlock(start.above().east(), Blocks.AIR);
        test.assertTrue(remote.stillValid(player), "Separating LANs restores reachability");
        test.setBlock(otherPos, Blocks.AIR);

        pc.card().removeItem(0, 1);
        test.assertFalse(remote.stillValid(player), "Revoked access when card is removed");
        pc.card().setItem(0, new ItemStack(ModItems.CARD.get()));
        test.setBlock(start.east(), Blocks.AIR);
        test.assertFalse(remote.stillValid(player), "Revoked access on cable disconnect");
        test.assertTrue(pc.storage(0).getItem(0).is(Items.DIAMOND), "Retained inventory on disconnect");
        terminal.open(player, Direction.WEST);
        test.assertTrue(player.containerMenu instanceof DeviceMenu, "Unreachable saved destination opens settings");
        test.setBlock(start.east(), ModBlocks.CABLE.get());
        terminal.connect(player, Direction.WEST, pcIp.orElseThrow(), 1);
        test.assertTrue(player.containerMenu instanceof DeviceMenu, "Basic PC rejects port 1");
        test.setBlock(start, ModBlocks.HIGH_SPEC_PC.get());
        PcBlockEntity high = test.getBlockEntity(start, PcBlockEntity.class);
        high.assign(player, Direction.EAST, pcIp);
        DeviceMenu config = new DeviceMenu(1, player.getInventory(), high);
        test.assertTrue(config.cardSlots == 3 && config.slots.size() == 39, "Three card slots");
        test.assertTrue(config.getSlot(0).mayPlace(new ItemStack(ModItems.DHCP_CARD.get()))
                && !config.getSlot(0).mayPlace(new ItemStack(Items.DIAMOND)), "Card slots accept application cards only");
        for (int port = 0; port < 3; port++) {
            config.getSlot(port).set(new ItemStack(ModItems.CARD.get()));
            terminal.connect(player, Direction.WEST, pcIp.orElseThrow(), port);
            StorageMenu selected = (StorageMenu) player.containerMenu;
            test.assertTrue(high.storage(port).isEmpty() && selected.stillValid(player), "Independent inventory");
            high.storage(port).insert(new ItemStack(Items.EMERALD, port + 1));
        }
        var saved = (PcBlockEntity) BlockEntity.loadStatic(high.getBlockPos(), high.getBlockState(),
                high.saveWithFullMetadata(registries), registries);
        for (int port = 0; port < 3; port++) {
            test.assertTrue(saved.service(port).orElse(null) == Service.STORAGE && saved.storage(port).getItem(0).getCount() == port + 1, "Saved volume " + port);
        }
        player.closeContainer();
        terminal.connect(player, Direction.WEST, pcIp.orElseThrow(), 3);
        terminal.open(player, Direction.WEST);
        StorageMenu second = (StorageMenu) player.containerMenu;
        second.broadcastChanges();
        test.assertTrue(second.shown().size() == 1 && second.shown().get(0).count() == 3, "Failed connect retains port 2");
        high.card().removeItem(0, 1);
        test.assertTrue(second.stillValid(player), "Other ports remain available");
        high.card().removeItem(2, 1);
        test.assertFalse(second.stillValid(player), "Selected port requires its own card");
        high.card().setItem(2, new ItemStack(ModItems.DHCP_CARD.get()));
        test.assertFalse(second.stillValid(player), "A DHCP card does not serve storage");
        test.succeed();
    }
}
