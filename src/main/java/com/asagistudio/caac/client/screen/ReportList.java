package com.asagistudio.caac.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** A scrolling list of wrapped text rows; a row with an action highlights on hover and runs it when clicked. */
final class ReportList extends AbstractScrollArea {
    /** {@code detail} is an optional second, dimmer paragraph; {@code action} is null for plain rows. */
    record Row(Component text, Component detail, int color, Runnable action) {
        static Row plain(Component text, int color) { return new Row(text, null, color, null); }
    }
    private record Laid(Row row, List<FormattedCharSequence> lines, List<FormattedCharSequence> detail, int top, int height) {}
    private static final int LINE = 10;
    private static final int GAP = 3;
    private static final int DETAIL_COLOR = 0xffa9bcba;
    private final Font font;
    private final List<Laid> rows = new ArrayList<>();
    private final int content;

    ReportList(int x, int y, int width, int height, Font font, List<Row> rows) {
        super(x, y, width, height, Component.translatable("caac.diag.list"), AbstractScrollArea.defaultSettings(LINE * 3));
        this.font = font;
        int textWidth = width - SCROLLBAR_WIDTH - 10;
        int top = 2;
        for (var row : rows) {
            var lines = font.split(row.text(), textWidth);
            List<FormattedCharSequence> detail = row.detail() == null ? List.of() : font.split(row.detail(), textWidth - 8);
            int rowHeight = (lines.size() + detail.size()) * LINE + GAP;
            this.rows.add(new Laid(row, lines, detail, top, rowHeight));
            top += rowHeight;
        }
        content = top;
    }

    @Override protected int contentHeight() { return content; }

    private Laid rowAt(double mouseY) {
        double y = mouseY - getY() + scrollAmount();
        for (var row : rows) if (y >= row.top() && y < row.top() + row.height()) return row;
        return null;
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fill(getX(), getY(), getRight(), getBottom(), 0xff2b3a3c);
        var hovered = isMouseOver(mouseX, mouseY) && mouseX < scrollBarX() ? rowAt(mouseY) : null;
        int scroll = (int)scrollAmount();
        g.enableScissor(getX(), getY(), getRight(), getBottom());
        for (var row : rows) {
            int y = getY() + row.top() - scroll;
            if (y + row.height() <= getY()) continue;
            if (y >= getBottom()) break;
            if (row == hovered && row.row().action() != null) g.fill(getX(), y - 1, scrollBarX(), y + row.height() - 1, 0x33ffffff);
            int lineY = y;
            for (var line : row.lines()) {
                g.text(font, line, getX() + 4, lineY, row.row().color(), false);
                lineY += LINE;
            }
            for (var line : row.detail()) {
                g.text(font, line, getX() + 12, lineY, DETAIL_COLOR, false);
                lineY += LINE;
            }
        }
        g.disableScissor();
        extractScrollbar(g, mouseX, mouseY);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!isMouseOver(event.x(), event.y()) || !isValidClickButton(event.buttonInfo())) return false;
        if (updateScrolling(event)) return true;
        var row = rowAt(event.y());
        if (row != null && row.row().action() != null) {
            playDownSound(Minecraft.getInstance().getSoundManager());
            row.row().action().run();
        }
        return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }
}
