package com.asagistudio.caac.client.render;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.hand.HandMachineBlock;
import com.asagistudio.caac.block.machine.hand.HandMachineBlockEntity;
import com.asagistudio.caac.block.machine.hand.HandWork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import org.jspecify.annotations.Nullable;

/**
 * Draws a hand machine's moving parts and what is in it. The crank turns a quarter round each turn, smoothly over the
 * turn's ticks. A press's head comes down a step each turn and goes back up on the last, and the ingot (or the plate
 * it made) lies on its bed. A wire drawer's drum turns with its crank, the copper plate lies on its die, a strand runs
 * from the die to the drum while it works, and the coil on the drum grows with the wire in the result slot.
 */
@EventBusSubscriber(modid = CaaC.MOD_ID, value = Dist.CLIENT)
public final class HandMachineRenderer implements BlockEntityRenderer<HandMachineBlockEntity, HandMachineRenderer.State> {
    private static final StandaloneModelKey<BlockStateModelPart> CRUSHER_CRANK = key("hand_crusher_crank"), PRESS_CRANK = key("hand_press_crank"),
            PRESS_HEAD = key("hand_press_head"), DRUM = key("hand_wire_drawer_drum"), STRAND = key("hand_wire_drawer_strand");
    private static final List<StandaloneModelKey<BlockStateModelPart>> COILS = List.of(key("hand_wire_drawer_coil_1"),
            key("hand_wire_drawer_coil_2"), key("hand_wire_drawer_coil_3"));
    /** How far a press's head travels, and where a wire drawer's drum turns (in sixteenths of a block). */
    static final float HEAD_TRAVEL = 2.5F, DRUM_X = 11.5F, DRUM_Y = 7.5F;

    private static StandaloneModelKey<BlockStateModelPart> key(String name) { return new StandaloneModelKey<>(() -> CaaC.MOD_ID + ":" + name); }
    private static Identifier model(StandaloneModelKey<?> key) { return Identifier.parse(key.getName().replace(":", ":block/")); }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterStandalone event) {
        for (var key : List.of(CRUSHER_CRANK, PRESS_CRANK, PRESS_HEAD, DRUM, STRAND)) event.register(key, SimpleUnbakedStandaloneModel.simpleModelWrapper(model(key)));
        for (var key : COILS) event.register(key, SimpleUnbakedStandaloneModel.simpleModelWrapper(model(key)));
    }
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlocks.HAND_MACHINE_ENTITY.get(), HandMachineRenderer::new);
    }

    /** What one frame draws. */
    public static final class State extends BlockEntityRenderState {
        HandWork work = HandWork.CRUSHER;
        Direction facing = Direction.NORTH;
        float angle, depth;
        /** What lies on a press's bed or a wire drawer's die. */
        final ItemStackRenderState lying = new ItemStackRenderState();
        int coil;
        boolean strand;
    }

    private final ItemModelResolver items;

    public HandMachineRenderer(BlockEntityRendererProvider.Context context) { items = context.itemModelResolver(); }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(HandMachineBlockEntity machine, State state, float partialTicks, Vec3 camera,
                                             ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(machine, state, partialTicks, camera, breakProgress);
        var level = machine.getLevel();
        // In double: a long world time plus a float would be rounded to a float, and a long-run world loses the tick's part.
        double time = (level == null ? 0 : level.getGameTime()) + (double) partialTicks;
        var crank = machine.crank();
        state.work = machine.work();
        var blockState = machine.getBlockState();
        state.facing = blockState.hasProperty(HandMachineBlock.FACING) ? blockState.getValue(HandMachineBlock.FACING) : Direction.NORTH;
        state.angle = crank.angle(time);
        state.depth = crank.depth(time);
        int seed = (int) machine.getBlockPos().asLong();
        ItemStack material = machine.getItem(HandMachineBlockEntity.MATERIAL), result = machine.getItem(HandMachineBlockEntity.RESULT);
        var shown = switch (lying(machine.work(), !material.isEmpty(), !result.isEmpty(), !machine.worked().isEmpty(), crank.finished(), crank.progress(time))) {
            case MATERIAL -> material;
            case WORKED -> machine.worked();
            case RESULT -> result;
            case NOTHING -> ItemStack.EMPTY;
        };
        items.updateForTopItem(state.lying, shown, ItemDisplayContext.FIXED, level, null, seed);
        state.coil = coil(result.getCount());
        // The server works the last one as the turn begins; the client draws it being worked until the turn is done.
        state.strand = !material.isEmpty() && crank.turns() > 0 || crank.progress(time) < 1 && !machine.worked().isEmpty();
    }
    /**
     * What lies on a press's bed or a wire drawer's die. The turn that finishes has already taken the material and
     * made the result, so while it goes, the material it worked ({@code worked}) is drawn: on a press until its head
     * reaches the bottom, on a wire drawer until the turn ends. A press shows what it made as its head goes back up, and
     * after that while nothing is left to press.
     */
    static Lying lying(HandWork work, boolean material, boolean result, boolean worked, boolean finished, float progress) {
        boolean working = finished && worked && progress < (work == HandWork.PRESS ? 0.5F : 1F);
        if (working) return Lying.WORKED;
        if (work == HandWork.PRESS && finished && result && progress < 1) return Lying.RESULT;
        if (material) return Lying.MATERIAL;
        return work == HandWork.PRESS ? Lying.RESULT : Lying.NOTHING;
    }
    enum Lying { MATERIAL, WORKED, RESULT, NOTHING }
    /** The coil on a wire drawer's drum: none, then thicker at 1, 17 and 49 wires. */
    static int coil(int wires) { return wires <= 0 ? 0 : wires <= 16 ? 1 : wires <= 48 ? 2 : 3; }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var models = Minecraft.getInstance().getModelManager();
        pose.pushPose();
        // The models face north; turn them as the block faces, about its centre.
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot() + 180));
        pose.translate(-0.5F, 0, -0.5F);
        switch (state.work) {
            case CRUSHER -> turned(pose, collector, state, models.getStandaloneModel(CRUSHER_CRANK), 0);
            case PRESS -> {
                turned(pose, collector, state, models.getStandaloneModel(PRESS_CRANK), 0);
                turned(pose, collector, state, models.getStandaloneModel(PRESS_HEAD), -state.depth * HEAD_TRAVEL / 16);
                lying(pose, collector, state, state.lying, 0.5F, 6.05F / 16, 0.5F, 0.4F);
            }
            case WIRE_DRAWER -> {
                pose.pushPose();
                pose.translate(DRUM_X / 16, DRUM_Y / 16, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(state.angle));
                pose.translate(-DRUM_X / 16, -DRUM_Y / 16, 0);
                part(pose, collector, state, models.getStandaloneModel(DRUM));
                if (state.coil > 0) part(pose, collector, state, models.getStandaloneModel(COILS.get(state.coil - 1)));
                pose.popPose();
                if (state.strand) part(pose, collector, state, models.getStandaloneModel(STRAND));
                lying(pose, collector, state, state.lying, 3.5F / 16, 10.05F / 16, 0.5F, 0.3F);
            }
        }
        pose.popPose();
    }
    /** A part that turns about the block's upright centre line, lowered by {@code down} blocks. */
    private static void turned(PoseStack pose, SubmitNodeCollector collector, State state, @Nullable BlockStateModelPart part, float down) {
        pose.pushPose();
        pose.translate(0.5F, down, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.angle));
        pose.translate(-0.5F, 0, -0.5F);
        part(pose, collector, state, part);
        pose.popPose();
    }
    private static void part(PoseStack pose, SubmitNodeCollector collector, State state, @Nullable BlockStateModelPart part) {
        if (part == null) return;
        collector.submitBlockModel(pose, Sheets.cutoutBlockSheet(), List.of(part), BlockModelRenderState.EMPTY_TINTS, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
    }
    /** An item lying flat with its middle at {@code x, y, z}. */
    private static void lying(PoseStack pose, SubmitNodeCollector collector, State state, ItemStackRenderState item, float x, float y, float z, float size) {
        if (item.isEmpty()) return;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(size, size, size);
        item.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
