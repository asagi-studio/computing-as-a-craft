package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.item.liquid.LiquidSample;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/** Liquid drawn on a screen: a slot filled with the liquid's still texture in its own colour, and the sample's droplet. */
final class LiquidRender {
    private LiquidRender() {}

    /** Fills {@code w} by {@code h} at {@code x, y} with {@code fluid}'s still texture, tinted as it is in the world. */
    static void fill(GuiGraphicsExtractor g, Fluid fluid, int x, int y, int w, int h) {
        var model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());
        if (model == null) return;
        var tint = model.fluidTintSource();
        int color = tint == null ? -1 : tint.colorAsStack(new FluidStack(fluid, 1_000)) | 0xFF000000;
        g.blitSprite(RenderPipelines.GUI_TEXTURED, model.stillMaterial().sprite(), x, y, w, h, color);
    }

    /** The white droplet in a slot's top right corner that marks a liquid sample. */
    static void droplet(GuiGraphicsExtractor g, int x, int y) {
        // A pointed top, a round body three pixels wide, and a dark shadow so it shows on light liquids too.
        drop(g, x + 12, y + 1, 0xFF2A3A4A);
        drop(g, x + 11, y, 0xFFFFFFFF);
    }
    private static void drop(GuiGraphicsExtractor g, int left, int top, int color) {
        g.fill(left + 1, top, left + 2, top + 1, color);
        g.fill(left, top + 1, left + 3, top + 4, color);
        g.fill(left + 1, top + 4, left + 2, top + 5, color);
    }

    /**
     * Draws a liquid sample in a slot: its liquid and the droplet. Answers false for any other stack, which the slot
     * draws as usual.
     */
    static boolean sample(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        var liquid = LiquidSample.liquid(stack);
        if (liquid.isEmpty()) return false;
        fill(g, liquid.get().getFluid(), x, y, 16, 16);
        droplet(g, x, y);
        return true;
    }

    /** What hovering a liquid sample tells: "Water", that it is a liquid, and that Shift places the container itself. */
    static List<Component> sampleTooltip(ItemStack stack) {
        return List.of(stack.getHoverName(), Component.translatable("caac.liquid.sample").withStyle(net.minecraft.ChatFormatting.GRAY),
                Component.translatable("caac.liquid.sample_shift").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }
}
