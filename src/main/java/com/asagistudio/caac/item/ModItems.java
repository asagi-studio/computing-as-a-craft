package com.asagistudio.caac.item;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.item.tool.NetworkTester;
import com.asagistudio.caac.item.tool.WiringWrench;
import com.asagistudio.caac.item.liquid.LiquidSample;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import java.util.function.Supplier;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.item.application.DhcpServerCard;
import com.asagistudio.caac.item.application.SimpleStorageCard;
import com.asagistudio.caac.item.application.SimpleApplicationCard;
import com.asagistudio.caac.network.service.Service;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CaaC.MOD_ID);
    private static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPES = DeferredRegister.create(Registries.RECIPE_SERIALIZER, CaaC.MOD_ID);
    /** Shaped recipes that use their crafting tools up (the hand machines' recipes). */
    public static final Supplier<net.minecraft.world.item.crafting.RecipeSerializer<com.asagistudio.caac.item.material.ToolConsumingRecipe>> TOOL_CONSUMING_RECIPE =
            RECIPES.register("crafting_shaped_tools_used", () -> com.asagistudio.caac.item.material.ToolConsumingRecipe.SERIALIZER);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CaaC.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, CaaC.MOD_ID);
    // Keep the old selection component readable on wrenches saved before single-click targeting.
    public static final Supplier<DataComponentType<GlobalPos>> WRENCH_SELECTION = COMPONENTS.register("wrench_selection",
            () -> DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC).build());
    /** The power a Simple Battery item holds, in FE: kept when the battery is broken, given back when it is placed. */
    public static final Supplier<DataComponentType<Integer>> STORED_ENERGY = COMPONENTS.register("stored_energy",
            () -> DataComponentType.<Integer>builder().persistent(net.minecraft.util.ExtraCodecs.NON_NEGATIVE_INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    public static final DeferredItem<WiringWrench> WRENCH = ITEMS.registerItem("wiring_wrench", WiringWrench::new, p -> p.stacksTo(1));
    public static final DeferredItem<NetworkTester> TESTER = ITEMS.registerItem("network_tester", NetworkTester::new, p -> p.stacksTo(1));
    public static final DeferredItem<SimpleStorageCard> CARD = ITEMS.registerItem("simple_storage_card", SimpleStorageCard::new, p -> p.stacksTo(1));
    public static final DeferredItem<DhcpServerCard> DHCP_CARD = ITEMS.registerItem("dhcp_server_card", DhcpServerCard::new, p -> p.stacksTo(1));
    public static final DeferredItem<SimpleApplicationCard> TRANSPORTER_CARD = ITEMS.registerItem("simple_data_transporter_card",
            p -> new SimpleApplicationCard(p, Service.TRANSPORTER), p -> p.stacksTo(1));
    public static final DeferredItem<SimpleApplicationCard> CRAFTMQ_CARD = ITEMS.registerItem("simple_craftmq_card",
            p -> new SimpleApplicationCard(p, Service.CRAFTMQ), p -> p.stacksTo(1));
    public static final DeferredItem<SimpleApplicationCard> CONSUMER_CARD = ITEMS.registerItem("simple_consumer_card",
            p -> new SimpleApplicationCard(p, Service.CONSUMER), p -> p.stacksTo(1));
    public static final DeferredItem<SimpleApplicationCard> BALANCER_CARD = ITEMS.registerItem("simple_load_balancer_card",
            p -> new SimpleApplicationCard(p, Service.BALANCER), p -> p.stacksTo(1));
    public static final DeferredItem<SimpleApplicationCard> LIQUID_STORAGE_CARD = ITEMS.registerItem("simple_liquid_storage_card",
            p -> new SimpleApplicationCard(p, Service.LIQUID_STORAGE), p -> p.stacksTo(1));
    /** The liquid a Simple Liquid Tank item keeps, or a filter's liquid sample names. */
    public static final Supplier<DataComponentType<SimpleFluidContent>> LIQUID = COMPONENTS.register("liquid",
            () -> DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC).build());
    /** The Simple Liquid Tank, for placing: its liquid stays in the item when it is broken. */
    public static final DeferredItem<com.asagistudio.caac.block.tank.LiquidTankItem> LIQUID_TANK = ITEMS.registerItem("simple_liquid_tank",
            p -> new com.asagistudio.caac.block.tank.LiquidTankItem(ModBlocks.LIQUID_TANK.get(), p), p -> p.useBlockDescriptionPrefix());
    /** Simple materials: the tools that make plates and wire, the plates and wire, the circuit board, the blank card. */
    public static final DeferredItem<com.asagistudio.caac.item.material.CraftingTool> FORGE_HAMMER = ITEMS.registerItem("forge_hammer",
            com.asagistudio.caac.item.material.CraftingTool::new, p -> p.durability(128).setNoCombineRepair());
    public static final DeferredItem<com.asagistudio.caac.item.material.CraftingTool> WIRE_CUTTER = ITEMS.registerItem("wire_cutter",
            com.asagistudio.caac.item.material.CraftingTool::new, p -> p.durability(128).setNoCombineRepair());
    public static final DeferredItem<net.minecraft.world.item.Item> IRON_PLATE = ITEMS.registerSimpleItem("iron_plate");
    public static final DeferredItem<net.minecraft.world.item.Item> COPPER_PLATE = ITEMS.registerSimpleItem("copper_plate");
    public static final DeferredItem<net.minecraft.world.item.Item> COPPER_WIRE = ITEMS.registerSimpleItem("copper_wire");
    public static final DeferredItem<net.minecraft.world.item.Item> SIMPLE_CIRCUIT_BOARD = ITEMS.registerSimpleItem("simple_circuit_board");
    public static final DeferredItem<net.minecraft.world.item.Item> BLANK_CARD = ITEMS.registerSimpleItem("blank_card");
    /** The Simple Press's molds: the port a mold sits in presses with it. They do not wear. */
    public static final DeferredItem<net.minecraft.world.item.Item> PLATE_MOLD = ITEMS.registerSimpleItem("plate_mold", p -> p.stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.Item> WIRE_MOLD = ITEMS.registerSimpleItem("wire_mold", p -> p.stacksTo(1));
    /** Dusts from the Simple Crusher: two from a raw metal or an ore, each smelted into an ingot. */
    public static final DeferredItem<net.minecraft.world.item.Item> IRON_DUST = ITEMS.registerSimpleItem("iron_dust");
    public static final DeferredItem<net.minecraft.world.item.Item> COPPER_DUST = ITEMS.registerSimpleItem("copper_dust");
    public static final DeferredItem<net.minecraft.world.item.Item> GOLD_DUST = ITEMS.registerSimpleItem("gold_dust");
    /** Chips, the step from Simple to Basic: silicon grows into wafers, and a mask exposes a wafer into chips. */
    public static final DeferredItem<net.minecraft.world.item.Item> SILICON = ITEMS.registerSimpleItem("silicon");
    public static final DeferredItem<net.minecraft.world.item.Item> SILICON_WAFER = ITEMS.registerSimpleItem("silicon_wafer");
    public static final DeferredItem<net.minecraft.world.item.Item> LOGIC_CHIP = ITEMS.registerSimpleItem("logic_chip");
    public static final DeferredItem<net.minecraft.world.item.Item> MEMORY_CHIP = ITEMS.registerSimpleItem("memory_chip");
    public static final DeferredItem<net.minecraft.world.item.Item> IO_CHIP = ITEMS.registerSimpleItem("io_chip");
    public static final DeferredItem<net.minecraft.world.item.Item> DEFECTIVE_CHIP = ITEMS.registerSimpleItem("defective_chip");
    /** The Simple Exposure Machine's masks: the port a mask sits in makes its chip. They do not wear. */
    public static final DeferredItem<net.minecraft.world.item.Item> LOGIC_MASK = ITEMS.registerSimpleItem("logic_mask", p -> p.stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.Item> MEMORY_MASK = ITEMS.registerSimpleItem("memory_mask", p -> p.stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.Item> IO_MASK = ITEMS.registerSimpleItem("io_mask", p -> p.stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.Item> BASIC_CIRCUIT_BOARD = ITEMS.registerSimpleItem("basic_circuit_board");
    public static final DeferredItem<LiquidSample> LIQUID_SAMPLE = ITEMS.registerItem("liquid_sample", LiquidSample::new, p -> p.stacksTo(1));

    public static void register(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(ModBlocks.PC);
        ITEMS.registerSimpleBlockItem(ModBlocks.ROUTER);
        ITEMS.registerSimpleBlockItem(ModBlocks.BASIC_ROUTER);
        ITEMS.registerSimpleBlockItem(ModBlocks.HIGH_SPEC_PC);
        ITEMS.registerSimpleBlockItem(ModBlocks.TERMINAL);
        ITEMS.registerSimpleBlockItem(ModBlocks.CABLE);
        ITEMS.registerSimpleBlockItem(ModBlocks.FIBER_CABLE);
        ITEMS.registerSimpleBlockItem(ModBlocks.GENERATOR);
        ITEMS.registerItem("simple_battery", p -> new com.asagistudio.caac.block.battery.BatteryItem(ModBlocks.BATTERY.get(), p), p -> p.useBlockDescriptionPrefix());
        ITEMS.registerSimpleBlockItem(ModBlocks.IMPORTER);
        ITEMS.registerSimpleBlockItem(ModBlocks.EXPORTER);
        ITEMS.registerSimpleBlockItem(ModBlocks.LIQUID_IMPORTER);
        ITEMS.registerSimpleBlockItem(ModBlocks.LIQUID_EXPORTER);
        ITEMS.registerSimpleBlockItem(ModBlocks.PRESS);
        ITEMS.registerSimpleBlockItem(ModBlocks.CRUSHER);
        ITEMS.registerSimpleBlockItem(ModBlocks.CRYSTALLIZER);
        ITEMS.registerSimpleBlockItem(ModBlocks.EXPOSURE);
        ITEMS.registerSimpleBlockItem(ModBlocks.HAND_CRUSHER);
        ITEMS.registerSimpleBlockItem(ModBlocks.HAND_PRESS);
        ITEMS.registerSimpleBlockItem(ModBlocks.HAND_WIRE_DRAWER);
        COMPONENTS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        RECIPES.register(bus);
    }
    /** The mod's own tab in the creative inventory: every CaaC block and item, the devices first, then the materials and the tools. */
    public static final Supplier<CreativeModeTab> TAB = TABS.register("caac", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.caac"))
            .icon(() -> new ItemStack(ModBlocks.PC.get()))
            .displayItems((parameters, output) -> creative(output))
            .build());

    /** What the tab shows, in order. */
    private static void creative(CreativeModeTab.Output output) {
        output.accept(ModBlocks.PC.get());
        output.accept(ModBlocks.ROUTER.get());
        output.accept(ModBlocks.BASIC_ROUTER.get());
        output.accept(ModBlocks.HIGH_SPEC_PC.get());
        output.accept(ModBlocks.CABLE.get());
        output.accept(ModBlocks.FIBER_CABLE.get());
        output.accept(ModBlocks.GENERATOR.get());
        output.accept(ModBlocks.BATTERY.get());
        output.accept(ModBlocks.TERMINAL.get());
        output.accept(ModBlocks.IMPORTER.get());
        output.accept(ModBlocks.EXPORTER.get());
        output.accept(ModBlocks.LIQUID_IMPORTER.get());
        output.accept(ModBlocks.LIQUID_EXPORTER.get());
        output.accept(LIQUID_TANK.get());
        output.accept(ModBlocks.PRESS.get());
        output.accept(ModBlocks.CRUSHER.get());
        output.accept(ModBlocks.CRYSTALLIZER.get());
        output.accept(ModBlocks.EXPOSURE.get());
        output.accept(ModBlocks.HAND_CRUSHER.get());
        output.accept(ModBlocks.HAND_PRESS.get());
        output.accept(ModBlocks.HAND_WIRE_DRAWER.get());
        output.accept(CARD.get());
        output.accept(DHCP_CARD.get());
        output.accept(TRANSPORTER_CARD.get());
        output.accept(CRAFTMQ_CARD.get());
        output.accept(CONSUMER_CARD.get());
        output.accept(BALANCER_CARD.get());
        output.accept(LIQUID_STORAGE_CARD.get());
        output.accept(WRENCH.get());
        output.accept(TESTER.get());
        output.accept(IRON_PLATE.get());
        output.accept(COPPER_PLATE.get());
        output.accept(COPPER_WIRE.get());
        output.accept(SIMPLE_CIRCUIT_BOARD.get());
        output.accept(BLANK_CARD.get());
        output.accept(PLATE_MOLD.get());
        output.accept(WIRE_MOLD.get());
        output.accept(IRON_DUST.get());
        output.accept(COPPER_DUST.get());
        output.accept(GOLD_DUST.get());
        output.accept(SILICON.get());
        output.accept(SILICON_WAFER.get());
        output.accept(LOGIC_CHIP.get());
        output.accept(MEMORY_CHIP.get());
        output.accept(IO_CHIP.get());
        output.accept(DEFECTIVE_CHIP.get());
        output.accept(LOGIC_MASK.get());
        output.accept(MEMORY_MASK.get());
        output.accept(IO_MASK.get());
        output.accept(BASIC_CIRCUIT_BOARD.get());
        output.accept(FORGE_HAMMER.get());
        output.accept(WIRE_CUTTER.get());
    }
}
