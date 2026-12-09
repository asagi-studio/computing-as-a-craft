package com.asagistudio.caac;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.network.payload.Payloads;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

@Mod(CaaC.MOD_ID)
public final class CaaC {
    public static final String MOD_ID = "caac";

    public CaaC(IEventBus bus) {
        ModBlocks.register(bus);
        ModItems.register(bus);
        DeviceMenu.register(bus);
        bus.addListener(Payloads::register);
        bus.addListener(CaaC::capabilities);
    }

    /** Other mods' pipes put power into routers, on any face, and items and liquid into importers and out of exporters. */
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Energy.BLOCK, ModBlocks.ROUTER_ENTITY.get(), (router, side) -> router.energyInput());
        event.registerBlockEntity(Capabilities.Energy.BLOCK, ModBlocks.BASIC_ROUTER_ENTITY.get(), (router, side) -> router.energyInput());
        // Pipes and hoppers push into an importer's buffer and pull from an exporter's.
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlocks.PRESS_ENTITY.get(), com.asagistudio.caac.block.machine.MachineBlockEntity::pipes);
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlocks.CRUSHER_ENTITY.get(), com.asagistudio.caac.block.machine.MachineBlockEntity::pipes);
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlocks.CRYSTALLIZER_ENTITY.get(), com.asagistudio.caac.block.machine.MachineBlockEntity::pipes);
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlocks.EXPOSURE_ENTITY.get(), com.asagistudio.caac.block.machine.MachineBlockEntity::pipes);
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlocks.HAND_MACHINE_ENTITY.get(), com.asagistudio.caac.block.machine.hand.HandMachineBlockEntity::pipes);
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlocks.IMPORTER_ENTITY.get(), (plate, side) -> plate.pipeSlots(true));
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlocks.EXPORTER_ENTITY.get(), (plate, side) -> plate.pipeSlots(false));
        // Pipes pour into a liquid importer's buffer and drain a liquid exporter's.
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, ModBlocks.LIQUID_IMPORTER_ENTITY.get(), (plate, side) -> plate.pipeTank(true));
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, ModBlocks.LIQUID_EXPORTER_ENTITY.get(), (plate, side) -> plate.pipeTank(false));
        // The Simple Liquid Tank holds one liquid that other mods' machines can fill and empty.
        event.registerItem(Capabilities.Fluid.ITEM, (stack, access) -> new net.neoforged.neoforge.transfer.fluid.ItemAccessFluidHandler(access,
                com.asagistudio.caac.item.ModItems.LIQUID.get(), com.asagistudio.caac.item.liquid.SimpleLiquidTank.CAPACITY_MB), com.asagistudio.caac.item.ModItems.LIQUID_TANK.get());
    }
}
