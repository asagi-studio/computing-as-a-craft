package com.asagistudio.caac.block.transport;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.TestPower;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.transport.exporter.ItemExporterBlockEntity;
import com.asagistudio.caac.block.transport.importer.ItemImporterBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * A LAN for item transport tests: a LAN cable along x at z = 2, a Simple Router on 192.168.1.0/24 at its west end
 * (charged), PCs north of the cable, and plates south of it, each stuck to the block at z = 4.
 */
public final class TransportBench {
    public static final int CABLE_Z = 2;
    public final GameTestHelper test;
    public final ServerPlayer player;
    public final RouterBlockEntity router;

    public TransportBench(GameTestHelper test, int length, boolean charged) {
        this.test = test;
        this.player = GameTestPlayers.player(test);
        for (int x = 0; x <= length; x++) test.setBlock(new BlockPos(x, 1, CABLE_Z), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(0, 1, 1), ModBlocks.ROUTER.get());
        router = test.getBlockEntity(new BlockPos(0, 1, 1), RouterBlockEntity.class);
        near(router);
        router.configure(player, Direction.SOUTH, "192.168.1.1/24");
        if (charged) TestPower.charge(router);
    }
    public TransportBench(GameTestHelper test, int length) { this(test, length, true); }

    public static Ipv4Address ip(String text) { return Ipv4Address.parse(text).orElseThrow(); }
    /** Puts the test player next to {@code device}, so its screens stay open. */
    public void near(NetworkDeviceEntity device) { player.setPos(device.getBlockPos().getCenter()); }

    /** A PC (or High-Spec PC) north of the cable at {@code x}, with {@code ip} and cards in its ports. */
    public PcBlockEntity pc(int x, boolean highSpec, String ip, ItemStack... cards) {
        var pos = new BlockPos(x, 1, 1);
        test.setBlock(pos, highSpec ? ModBlocks.HIGH_SPEC_PC.get() : ModBlocks.PC.get());
        var pc = test.getBlockEntity(pos, PcBlockEntity.class);
        pc.assign(player, Direction.SOUTH, Optional.of(ip(ip)));
        for (int port = 0; port < cards.length; port++) pc.card().setItem(port, cards[port]);
        return pc;
    }
    /** A plate south of the cable at {@code x}, stuck to {@code behind} at z = 4 (air for nothing). */
    public <T extends TransportPlateEntity> T plate(Block plate, Class<T> type, int x, String ip, Block behind) {
        test.setBlock(new BlockPos(x, 1, 4), behind);
        var pos = new BlockPos(x, 1, 3);
        test.setBlock(pos, plate.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        var entity = test.getBlockEntity(pos, type);
        if (ip != null) entity.assign(player, Direction.NORTH, Optional.of(ip(ip)));
        return entity;
    }
    public ItemImporterBlockEntity importer(int x, String ip, Block behind) {
        return plate(ModBlocks.IMPORTER.get(), ItemImporterBlockEntity.class, x, ip, behind);
    }
    public ItemExporterBlockEntity exporter(int x, String ip, Block behind) {
        return plate(ModBlocks.EXPORTER.get(), ItemExporterBlockEntity.class, x, ip, behind);
    }
    public com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity liquidImporter(int x, String ip, Block behind) {
        return plate(ModBlocks.LIQUID_IMPORTER.get(), com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.class, x, ip, behind);
    }
    public com.asagistudio.caac.block.transport.liquid.LiquidExporterBlockEntity liquidExporter(int x, String ip, Block behind) {
        return plate(ModBlocks.LIQUID_EXPORTER.get(), com.asagistudio.caac.block.transport.liquid.LiquidExporterBlockEntity.class, x, ip, behind);
    }
    /** The block a plate at {@code x} sticks to. */
    public BlockPos behind(int x) { return new BlockPos(x, 1, 4); }
    public static Block air() { return Blocks.AIR; }

    public static boolean lit(NetworkDeviceEntity... devices) {
        for (var device : devices) if (!device.getBlockState().getValue(NetworkDeviceBlock.LIT)) return false;
        return true;
    }
}
