package com.asagistudio.caac.block.router;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.cable.lan.LanCableBlock;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.address.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class RouterGameTest {
    public static void run(GameTestHelper test) {
        var origin = new BlockPos(2, 1, 2);
        test.setBlock(origin, ModBlocks.ROUTER.get());
        test.setBlock(origin.east(), ModBlocks.CABLE.get());
        test.setBlock(origin.west(), ModBlocks.CABLE.get());
        test.setBlock(origin.east(2), ModBlocks.PC.get());
        test.setBlock(origin.west(2), ModBlocks.TERMINAL.get());
        var router = test.getBlockEntity(origin, RouterBlockEntity.class);
        var pc = test.getBlockEntity(origin.east(2), PcBlockEntity.class);
        var terminal = test.getBlockEntity(origin.west(2), TerminalBlockEntity.class);
        var player = com.asagistudio.caac.GameTestPlayers.player(test);
        player.setPos(terminal.getBlockPos().getCenter());
        var west = Direction.WEST;
        var east = Direction.EAST;
        router.configure(player, west, "192.168.0.0/24");
        test.assertTrue(router.address(west).equals(Ipv4Address.parse("192.168.0.1")), "First host is gateway");
        router.configure(player, east, "192.168.0.128/25");
        test.assertTrue(router.subnet(east).isEmpty(), "Reject overlapping NIC");
        router.configure(player, east, "192.168.1.252/30");
        for (String reserved : new String[]{"192.168.0.0", "192.168.0.1", "192.168.0.255", "192.168.1.20"}) {
            terminal.assign(player, east, Ipv4Address.parse(reserved));
            test.assertTrue(terminal.address(east).isEmpty(), "Reject invalid host " + reserved);
        }
        terminal.assign(player, east, Ipv4Address.parse("192.168.0.2"));
        pc.assign(player, west, Ipv4Address.parse("192.168.1.254"));
        test.assertTrue(terminal.address(east).equals(Ipv4Address.parse("192.168.0.2")), "Host inside the router subnet");
        test.assertTrue(pc.address(west).equals(Ipv4Address.parse("192.168.1.254")), "Only /30 host");
        test.setBlock(origin.east().above(), ModBlocks.PC.get());
        var extra = test.getBlockEntity(origin.east().above(), PcBlockEntity.class);
        extra.assign(player, Direction.DOWN, Ipv4Address.parse("192.168.1.254"));
        test.assertTrue(extra.address(Direction.DOWN).isEmpty(), "The only /30 host is already taken");
        router.configure(player, west, "192.168.0.7/24");
        router.configure(player, west, "192.168.0.0/31");
        test.assertTrue(router.subnet(west).equals(Ipv4Subnet.parse("192.168.0.0/24")), "Invalid edits retain previous subnet");
        pc.card().setItem(0, new ItemStack(ModItems.CARD.get()));
        terminal.connect(player, east, pc.address(west).orElseThrow(), 0);
        test.assertTrue(player.containerMenu instanceof ChestMenu && player.containerMenu.stillValid(player), "Routed application access");
        var registries = test.getLevel().registryAccess();
        var restored = (RouterBlockEntity) BlockEntity.loadStatic(router.getBlockPos(), router.getBlockState(),
                router.saveWithFullMetadata(registries), registries);
        test.assertTrue(restored != null && restored.subnet(west).equals(router.subnet(west))
                && restored.subnet(east).equals(router.subnet(east)), "NIC persistence");
        BlockPos first = origin.west().north();
        BlockPos second = origin.north();
        test.setBlock(first, ModBlocks.CABLE.get());
        test.setBlock(second, ModBlocks.CABLE.get());
        test.setBlock(origin.east().north(), ModBlocks.CABLE.get());
        test.assertFalse(player.containerMenu.stillValid(player), "Bridge joins both gateway LANs");
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, new ItemStack(ModItems.WRENCH.get()));
        var middle = test.absolutePos(second);
        var shape = test.getBlockState(second).getShape(test.getLevel(), middle, net.minecraft.world.phys.shapes.CollisionContext.of(player));
        test.assertTrue(shape == net.minecraft.world.phys.shapes.Shapes.block(), "Wrench targets the full cable block");
        java.util.function.DoubleConsumer click = x -> {
            var point = middle.getCenter().add(x, 0.5, 0.36);
            var hit = new net.minecraft.world.phys.BlockHitResult(point, Direction.UP, middle, false);
            ModItems.WRENCH.get().useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
        };
        click.accept(-0.4);
        test.assertTrue(player.containerMenu.stillValid(player), "Cut bridge isolates adjacent cables");
        test.assertTrue(LanCableBlock.end(test.getBlockState(first), east) == LanCableBlock.End.CUT
                && LanCableBlock.end(test.getBlockState(second), west) == LanCableBlock.End.CUT, "Cut caps on both facing ends");
        test.assertTrue(LanCableBlock.end(test.getBlockState(second), east) != LanCableBlock.End.CUT, "Right branch untouched");
        click.accept(0.4);
        test.assertTrue(LanCableBlock.end(test.getBlockState(second), east) == LanCableBlock.End.CUT, "Right half cuts right branch");
        click.accept(0.4);
        click.accept(-0.4);
        test.assertFalse(player.containerMenu.stillValid(player), "Clicking the same half again reconnects");
        test.assertTrue(LanCableBlock.end(test.getBlockState(first), east) == LanCableBlock.End.LINKED
                && LanCableBlock.end(test.getBlockState(second), west) == LanCableBlock.End.LINKED, "Both full arms restored");
        test.setBlock(second, Blocks.AIR);
        test.assertTrue(player.containerMenu.stillValid(player), "Deleting bridge restores route");
        test.setBlock(origin.east(), Blocks.AIR);
        test.assertFalse(player.containerMenu.stillValid(player), "Route invalidated after cable removal");
        test.succeed();
    }
}
