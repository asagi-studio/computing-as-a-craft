package com.asagistudio.caac.block;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.block.cable.fiber.FiberCableBlock;
import com.asagistudio.caac.block.cable.lan.LanCableBlock;
import com.asagistudio.caac.block.cable.lan.CableConnections;
import com.asagistudio.caac.block.computer.pc.*;
import com.asagistudio.caac.block.terminal.*;
import com.asagistudio.caac.block.router.*;
import com.asagistudio.caac.block.generator.GeneratorBlock;
import com.asagistudio.caac.block.generator.GeneratorBlockEntity;
import com.asagistudio.caac.block.battery.BatteryBlock;
import com.asagistudio.caac.block.battery.BatteryBlockEntity;
import com.asagistudio.caac.block.transport.exporter.ItemExporterBlock;
import com.asagistudio.caac.block.transport.exporter.ItemExporterBlockEntity;
import com.asagistudio.caac.block.transport.importer.ItemImporterBlock;
import com.asagistudio.caac.block.transport.importer.ItemImporterBlockEntity;
import com.asagistudio.caac.block.transport.liquid.LiquidExporterBlock;
import com.asagistudio.caac.block.transport.liquid.LiquidExporterBlockEntity;
import com.asagistudio.caac.block.transport.liquid.LiquidImporterBlock;
import com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import java.util.function.Supplier;
import com.asagistudio.caac.block.machine.hand.HandMachineBlock;
import com.asagistudio.caac.block.machine.hand.HandMachineBlockEntity;
import com.asagistudio.caac.block.machine.hand.HandWork;

public final class ModBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CaaC.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CaaC.MOD_ID);
    /** A device glows faintly while it has power. */
    private static BlockBehaviour.Properties device(BlockBehaviour.Properties p) {
        return p.strength(2).lightLevel(ModBlocks::glow);
    }
    private static int glow(BlockState state) {
        return state.hasProperty(NetworkDeviceBlock.LIT) && state.getValue(NetworkDeviceBlock.LIT) ? NetworkDeviceBlock.GLOW : 0;
    }
    public static final DeferredBlock<PcBlock> PC = BLOCKS.registerBlock("pc", PcBlock::new, ModBlocks::device);
    public static final DeferredBlock<PcBlock> HIGH_SPEC_PC = BLOCKS.registerBlock("high_spec_pc", PcBlock::new, ModBlocks::device);
    public static final DeferredBlock<RouterBlock> ROUTER = BLOCKS.registerBlock("simple_router", RouterBlock::new, ModBlocks::device);
    public static final Supplier<BlockEntityType<RouterBlockEntity>> ROUTER_ENTITY = ENTITIES.register("simple_router", () -> new BlockEntityType<>(RouterBlockEntity::new, ROUTER.get()));
    public static final DeferredBlock<BasicRouterBlock> BASIC_ROUTER = BLOCKS.registerBlock("basic_router", BasicRouterBlock::new, ModBlocks::device);
    public static final Supplier<BlockEntityType<BasicRouterBlockEntity>> BASIC_ROUTER_ENTITY = ENTITIES.register("basic_router", () -> new BlockEntityType<>(BasicRouterBlockEntity::new, BASIC_ROUTER.get()));
    public static final DeferredBlock<TerminalBlock> TERMINAL = BLOCKS.registerBlock("terminal_interface", TerminalBlock::new, p -> device(p).noOcclusion());
    public static final DeferredBlock<LanCableBlock> CABLE = BLOCKS.registerBlock("lan_cable", LanCableBlock::new, p -> p.strength(0.4F).noOcclusion());
    public static final DeferredBlock<FiberCableBlock> FIBER_CABLE = BLOCKS.registerBlock("fiber_cable", FiberCableBlock::new, p -> p.strength(0.4F).noOcclusion());
    public static final Supplier<BlockEntityType<CableConnections>> CABLE_CONNECTIONS = ENTITIES.register("cable_connections", () -> new BlockEntityType<>(CableConnections::new, CABLE.get(), FIBER_CABLE.get()));
    public static final Supplier<BlockEntityType<PcBlockEntity>> PC_ENTITY = ENTITIES.register("pc", () -> new BlockEntityType<>(PcBlockEntity::new, PC.get(), HIGH_SPEC_PC.get()));
    public static final Supplier<BlockEntityType<TerminalBlockEntity>> TERMINAL_ENTITY = ENTITIES.register("terminal_interface", () -> new BlockEntityType<>(TerminalBlockEntity::new, TERMINAL.get()));

    public static final DeferredBlock<GeneratorBlock> GENERATOR = BLOCKS.registerBlock("simple_generator", GeneratorBlock::new,
            p -> p.strength(3.5F).lightLevel(state -> state.getValue(NetworkDeviceBlock.LIT) ? GeneratorBlock.FIRE_LIGHT : 0));
    public static final Supplier<BlockEntityType<GeneratorBlockEntity>> GENERATOR_ENTITY = ENTITIES.register("simple_generator",
            () -> new BlockEntityType<>(GeneratorBlockEntity::new, GENERATOR.get()));

    public static final DeferredBlock<BatteryBlock> BATTERY = BLOCKS.registerBlock("simple_battery", BatteryBlock::new, p -> p.strength(3.5F));
    public static final Supplier<BlockEntityType<BatteryBlockEntity>> BATTERY_ENTITY = ENTITIES.register("simple_battery",
            () -> new BlockEntityType<>(BatteryBlockEntity::new, BATTERY.get()));

    public static final DeferredBlock<ItemImporterBlock> IMPORTER = BLOCKS.registerBlock("simple_item_importer", ItemImporterBlock::new, p -> device(p).noOcclusion());
    public static final Supplier<BlockEntityType<ItemImporterBlockEntity>> IMPORTER_ENTITY = ENTITIES.register("simple_item_importer",
            () -> new BlockEntityType<>(ItemImporterBlockEntity::new, IMPORTER.get()));
    public static final DeferredBlock<ItemExporterBlock> EXPORTER = BLOCKS.registerBlock("simple_item_exporter", ItemExporterBlock::new, p -> device(p).noOcclusion());
    public static final Supplier<BlockEntityType<ItemExporterBlockEntity>> EXPORTER_ENTITY = ENTITIES.register("simple_item_exporter",
            () -> new BlockEntityType<>(ItemExporterBlockEntity::new, EXPORTER.get()));
    public static final DeferredBlock<LiquidImporterBlock> LIQUID_IMPORTER = BLOCKS.registerBlock("simple_liquid_importer", LiquidImporterBlock::new, p -> device(p).noOcclusion());
    public static final Supplier<BlockEntityType<LiquidImporterBlockEntity>> LIQUID_IMPORTER_ENTITY = ENTITIES.register("simple_liquid_importer",
            () -> new BlockEntityType<>(LiquidImporterBlockEntity::new, LIQUID_IMPORTER.get()));
    public static final DeferredBlock<LiquidExporterBlock> LIQUID_EXPORTER = BLOCKS.registerBlock("simple_liquid_exporter", LiquidExporterBlock::new, p -> device(p).noOcclusion());
    public static final Supplier<BlockEntityType<LiquidExporterBlockEntity>> LIQUID_EXPORTER_ENTITY = ENTITIES.register("simple_liquid_exporter",
            () -> new BlockEntityType<>(LiquidExporterBlockEntity::new, LIQUID_EXPORTER.get()));
    /** The Simple Liquid Tank: a glass-sided case of one liquid, filled and emptied by buckets, pipes and liquid plates. */
    public static final DeferredBlock<com.asagistudio.caac.block.tank.LiquidTankBlock> LIQUID_TANK = BLOCKS.registerBlock("simple_liquid_tank",
            com.asagistudio.caac.block.tank.LiquidTankBlock::new, p -> p.strength(2.5F).noOcclusion().sound(net.minecraft.world.level.block.SoundType.METAL)
                    .isRedstoneConductor((s, l, q) -> false).isSuffocating((s, l, q) -> false).isViewBlocking((s, l, q) -> false));
    public static final Supplier<BlockEntityType<com.asagistudio.caac.block.tank.LiquidTankBlockEntity>> LIQUID_TANK_ENTITY = ENTITIES.register("simple_liquid_tank",
            () -> new BlockEntityType<>(com.asagistudio.caac.block.tank.LiquidTankBlockEntity::new, LIQUID_TANK.get()));

    /** Simple FA machines: they work items themselves, and send the results on over the network. */
    public static final DeferredBlock<com.asagistudio.caac.block.machine.MachineBlock> PRESS = BLOCKS.registerBlock("simple_press",
            p -> new com.asagistudio.caac.block.machine.MachineBlock(p, com.asagistudio.caac.block.machine.press.PressBlockEntity::new), p -> device(p).strength(3.5F));
    public static final Supplier<BlockEntityType<com.asagistudio.caac.block.machine.press.PressBlockEntity>> PRESS_ENTITY = ENTITIES.register("simple_press",
            () -> new BlockEntityType<>(com.asagistudio.caac.block.machine.press.PressBlockEntity::new, PRESS.get()));
    public static final DeferredBlock<com.asagistudio.caac.block.machine.MachineBlock> CRUSHER = BLOCKS.registerBlock("simple_crusher",
            p -> new com.asagistudio.caac.block.machine.MachineBlock(p, com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity::new), p -> device(p).strength(3.5F));
    public static final Supplier<BlockEntityType<com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity>> CRUSHER_ENTITY = ENTITIES.register("simple_crusher",
            () -> new BlockEntityType<>(com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity::new, CRUSHER.get()));
    public static final DeferredBlock<com.asagistudio.caac.block.machine.MachineBlock> CRYSTALLIZER = BLOCKS.registerBlock("simple_crystallizer",
            p -> new com.asagistudio.caac.block.machine.MachineBlock(p, com.asagistudio.caac.block.machine.crystallizer.CrystallizerBlockEntity::new), p -> device(p).strength(3.5F));
    public static final Supplier<BlockEntityType<com.asagistudio.caac.block.machine.crystallizer.CrystallizerBlockEntity>> CRYSTALLIZER_ENTITY = ENTITIES.register("simple_crystallizer",
            () -> new BlockEntityType<>(com.asagistudio.caac.block.machine.crystallizer.CrystallizerBlockEntity::new, CRYSTALLIZER.get()));
    public static final DeferredBlock<com.asagistudio.caac.block.machine.MachineBlock> EXPOSURE = BLOCKS.registerBlock("simple_exposure_machine",
            p -> new com.asagistudio.caac.block.machine.MachineBlock(p, com.asagistudio.caac.block.machine.exposure.ExposureBlockEntity::new), p -> device(p).strength(3.5F));
    public static final Supplier<BlockEntityType<com.asagistudio.caac.block.machine.exposure.ExposureBlockEntity>> EXPOSURE_ENTITY = ENTITIES.register("simple_exposure_machine",
            () -> new BlockEntityType<>(com.asagistudio.caac.block.machine.exposure.ExposureBlockEntity::new, EXPOSURE.get()));

    /** The hand machines: no power and no network, turned by a player. */
    public static final DeferredBlock<HandMachineBlock> HAND_CRUSHER = hand("hand_crusher", HandWork.CRUSHER);
    public static final DeferredBlock<HandMachineBlock> HAND_PRESS = hand("hand_press", HandWork.PRESS);
    public static final DeferredBlock<HandMachineBlock> HAND_WIRE_DRAWER = hand("hand_wire_drawer", HandWork.WIRE_DRAWER);
    public static final Supplier<BlockEntityType<HandMachineBlockEntity>> HAND_MACHINE_ENTITY = ENTITIES.register("hand_machine",
            () -> new BlockEntityType<>(HandMachineBlockEntity::new, HAND_CRUSHER.get(), HAND_PRESS.get(), HAND_WIRE_DRAWER.get()));
    private static DeferredBlock<HandMachineBlock> hand(String name, HandWork work) {
        return BLOCKS.registerBlock(name, p -> new HandMachineBlock(work, p),
                p -> p.strength(2.5F).noOcclusion().sound(net.minecraft.world.level.block.SoundType.STONE));
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
    }
}
