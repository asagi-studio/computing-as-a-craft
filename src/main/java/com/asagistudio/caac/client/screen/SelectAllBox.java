package com.asagistudio.caac.client.screen;

import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** A checkbox whose state is read from the model each frame, so it follows edits made row by row. */
final class SelectAllBox extends AbstractWidget {
    private static final Identifier CHECKED = Identifier.withDefaultNamespace("widget/checkbox_selected");
    private static final Identifier CHECKED_HOVER = Identifier.withDefaultNamespace("widget/checkbox_selected_highlighted");
    private static final Identifier UNCHECKED = Identifier.withDefaultNamespace("widget/checkbox");
    private static final Identifier UNCHECKED_HOVER = Identifier.withDefaultNamespace("widget/checkbox_highlighted");
    private final Font font;
    private final BooleanSupplier selected;
    private final Runnable toggle;

    SelectAllBox(int x, int y, Font font, Component label, BooleanSupplier selected, Runnable toggle) {
        super(x, y, Checkbox.getBoxSize(font) + 4 + font.width(label), Checkbox.getBoxSize(font), label);
        this.font = font;
        this.selected = selected;
        this.toggle = toggle;
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        int box = Checkbox.getBoxSize(font);
        boolean on = selected.getAsBoolean();
        var sprite = isHovered() ? (on ? CHECKED_HOVER : UNCHECKED_HOVER) : (on ? CHECKED : UNCHECKED);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, getX(), getY(), box, box);
        g.text(font, getMessage(), getX() + box + 4, getY() + (box - font.lineHeight) / 2 + 1, 0xff253537, false);
    }

    @Override public void onClick(MouseButtonEvent event, boolean doubleClick) { toggle.run(); }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
