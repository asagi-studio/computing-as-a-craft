package com.asagistudio.caac.client.render;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.tank.LiquidTankBlockEntity;
import com.asagistudio.caac.block.tank.TankGauge;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jspecify.annotations.Nullable;

/**
 * Draws the liquid in a Simple Liquid Tank: a box of the liquid's own still texture, in its own colour, from the tank's
 * floor up to how full it is, seen through the glass sides. Liquid that gives light (lava) glows.
 */
@EventBusSubscriber(modid = CaaC.MOD_ID, value = Dist.CLIENT)
public final class LiquidTankRenderer implements BlockEntityRenderer<LiquidTankBlockEntity, LiquidTankRenderer.State> {
    /** The liquid keeps a sixteenth off the glass on every side, inside the frame. */
    private static final float INSET = 1F / 16;

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlocks.LIQUID_TANK_ENTITY.get(), LiquidTankRenderer::new);
    }

    /** What one frame draws: nothing when the sprite is null. */
    public static final class State extends BlockEntityRenderState {
        @Nullable TextureAtlasSprite sprite;
        int color = -1;
        float top;
        int light;
    }

    public LiquidTankRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(LiquidTankBlockEntity tank, State state, float partialTicks, Vec3 camera,
                                             ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(tank, state, partialTicks, camera, breakProgress);
        state.sprite = null;
        var liquid = tank.liquid();
        int amount = tank.amount();
        if (liquid.isEmpty() || amount <= 0) return;
        var fluid = liquid.getFluid();
        var model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());
        if (model == null) return;
        state.sprite = model.stillMaterial().sprite();
        var tint = model.fluidTintSource();
        var level = Minecraft.getInstance().level;
        var stack = liquid.toStack(amount);
        // Plain water takes the biome's colour where the tank stands, as the water block there would; every other liquid
        // (another mod's, or one whose components set its colour) its own colour as a stack, which reads no block.
        boolean water = fluid.isSame(net.minecraft.world.level.material.Fluids.WATER) && stack.getComponentsPatch().isEmpty();
        int color = tint == null ? -1 : level == null || !water ? tint.colorAsStack(stack)
                : tint.colorInWorld(fluid.defaultFluidState(), fluid.defaultFluidState().createLegacyBlock(), level, tank.getBlockPos());
        state.color = opaqueUnlessSet(color);
        state.top = TankGauge.top(amount, LiquidTankBlockEntity.CAPACITY_MB);
        state.light = glowing(state.lightCoords, fluid.getFluidType().getLightLevel(stack));
    }
    /** A colour with no alpha is drawn opaque (the texture's own alpha still shows); one that sets its alpha keeps it. */
    static int opaqueUnlessSet(int color) { return (color >>> 24) == 0 ? color | 0xFF000000 : color; }
    /** The packed light, with the block light raised to what the liquid gives off. */
    static int glowing(int packed, int emitted) {
        int block = (packed & 0xFFFF) >> 4;
        if (emitted <= block) return packed;
        return (packed & 0xFFFF0000) | (Math.min(15, emitted) << 4);
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var sprite = state.sprite;
        if (sprite == null) return;
        collector.submitCustomGeometry(pose, Sheets.translucentBlockSheet(), (at, buffer) -> box(at, buffer, sprite, state));
    }

    private static void box(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, State state) {
        float lo = INSET, hi = 1 - INSET, bottom = TankGauge.FLOOR, top = state.top;
        // The texture is not stretched: the sides show as much of it as the liquid is tall.
        float u0 = sprite.getU(lo), u1 = sprite.getU(hi), vTop = sprite.getV(1 - top), vBottom = sprite.getV(1 - bottom);
        // Top, seen from above.
        quad(pose, buffer, state, 0, 1, 0,
                lo, top, lo, u0, sprite.getV(lo),
                lo, top, hi, u0, sprite.getV(hi),
                hi, top, hi, u1, sprite.getV(hi),
                hi, top, lo, u1, sprite.getV(lo));
        // North (z low), south, west (x low), east: each wound to face out.
        quad(pose, buffer, state, 0, 0, -1,
                hi, top, lo, u0, vTop,  hi, bottom, lo, u0, vBottom,  lo, bottom, lo, u1, vBottom,  lo, top, lo, u1, vTop);
        quad(pose, buffer, state, 0, 0, 1,
                lo, top, hi, u0, vTop,  lo, bottom, hi, u0, vBottom,  hi, bottom, hi, u1, vBottom,  hi, top, hi, u1, vTop);
        quad(pose, buffer, state, -1, 0, 0,
                lo, top, lo, u0, vTop,  lo, bottom, lo, u0, vBottom,  lo, bottom, hi, u1, vBottom,  lo, top, hi, u1, vTop);
        quad(pose, buffer, state, 1, 0, 0,
                hi, top, hi, u0, vTop,  hi, bottom, hi, u0, vBottom,  hi, bottom, lo, u1, vBottom,  hi, top, lo, u1, vTop);
    }
    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, State state, float nx, float ny, float nz, float... v) {
        for (int i = 0; i < 20; i += 5)
            buffer.addVertex(pose, v[i], v[i + 1], v[i + 2]).setColor(state.color).setUv(v[i + 3], v[i + 4])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(state.light).setNormal(pose, nx, ny, nz);
    }
}
