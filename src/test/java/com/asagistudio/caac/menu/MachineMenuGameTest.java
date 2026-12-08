package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.exposure.ExposureBlockEntity;
import com.asagistudio.caac.item.ModItems;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/** The machine screen's menu as the client builds it: from the opening packet, with no items of the machine's own. */
public final class MachineMenuGameTest {
    private MachineMenuGameTest() {}

    /**
     * The client's slots follow the machine's rules with the mask the screen shows: copper wire goes to an I/O mask's
     * additive slot, never the wafer slot, so a shift-click shows where the server puts it.
     */
    public static void clientSlotsKnowTheRules(GameTestHelper test) {
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, ModBlocks.EXPOSURE.get());
        var exposure = test.getBlockEntity(pos, ExposureBlockEntity.class);
        var layout = exposure.layout();
        var player = com.asagistudio.caac.GameTestPlayers.player(test);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), test.getLevel().registryAccess());
        buf.writeBlockPos(exposure.getBlockPos());
        buf.writeVarInt(layout.ports());
        buf.writeVarInt(layout.tools());
        buf.writeVarInt(layout.inputs());
        buf.writeVarInt(layout.outputs());
        for (int port = 0; port < layout.ports(); port++) {
            buf.writeUtf("");
            buf.writeVarInt(0);
        }
        var menu = new MachineMenu(0, player.getInventory(), buf);
        var wire = new ItemStack(ModItems.COPPER_WIRE.get());
        test.assertTrue(slot(menu, layout.tool(0)).mayPlace(new ItemStack(ModItems.IO_MASK.get())), "A mask goes in the mask slot");
        test.assertTrue(!slot(menu, layout.tool(0)).mayPlace(wire), "Wire is no mask");
        slot(menu, layout.tool(0)).set(new ItemStack(ModItems.IO_MASK.get()));
        test.assertTrue(!slot(menu, layout.input(0, 0)).mayPlace(wire), "Wire is no wafer");
        test.assertTrue(slot(menu, layout.input(0, 1)).mayPlace(wire), "Wire is the I/O mask's additive");
        test.assertTrue(!slot(menu, layout.input(1, 1)).mayPlace(wire), "Port 1 has no mask: it takes no additive");
        test.succeed();
    }

    private static net.minecraft.world.inventory.Slot slot(MachineMenu menu, int containerSlot) {
        for (var slot : menu.slots) if (!(slot.container instanceof net.minecraft.world.entity.player.Inventory) && slot.getContainerSlot() == containerSlot) return slot;
        throw new IllegalStateException("No slot " + containerSlot);
    }
}
