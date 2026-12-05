package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.RoutesMenu.Entry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A Basic Router's static routes as columns: a lamp for whether the next hop answers, the destination and the next
 * hop. A route whose next hop does not answer gets its reason on a second line. Clicking a route picks it; the
 * route that the entry fields hold is lit.
 */
final class RouteList extends AbstractScrollArea {
    /** Where the destination and next hop columns start, from the list's left edge. */
    static final int DESTINATION_X = 13;
    static final int NEXT_HOP_X = 108;
    private static final int LINE = 10;
    private static final int ROW = 12;
    private static final int PLAIN = 0xffe6eeed;
    private static final int DETAIL = 0xffa9bcba;
    private static final int BAD = 0xffff8a80;
    private record Laid(Entry entry, List<FormattedCharSequence> problem, int top, int height) {}
    private final Font font;
    private final List<Laid> rows = new ArrayList<>();
    private final Predicate<Entry> selected;
    private final Consumer<Entry> pick;
    private final int content;

    RouteList(int x, int y, int width, int height, Font font, List<Entry> entries, Predicate<Entry> selected, Consumer<Entry> pick) {
        super(x, y, width, height, Component.translatable("caac.routes.static"), AbstractScrollArea.defaultSettings(ROW * 2));
        this.font = font;
        this.selected = selected;
        this.pick = pick;
        int top = 2;
        for (var entry : entries) {
            List<FormattedCharSequence> problem = entry.problem().isEmpty() ? List.of()
                    : font.split(Component.translatable("caac.diag.route_problem." + entry.problem(), entry.route().nextHop().toString()),
                        width - SCROLLBAR_WIDTH - DESTINATION_X - 2);
            int rowHeight = ROW + problem.size() * LINE;
            rows.add(new Laid(entry, problem, top, rowHeight));
            top += rowHeight + 1;
        }
        content = Math.max(top, ROW);
    }

    @Override protected int contentHeight() { return content; }

    private Laid rowAt(double mouseY) {
        double y = mouseY - getY() + scrollAmount();
        for (var row : rows) if (y >= row.top() - 2 && y < row.top() + row.height() - 1) return row;
        return null;
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        var hovered = isMouseOver(mouseX, mouseY) && mouseX < scrollBarX() ? rowAt(mouseY) : null;
        int scroll = (int)scrollAmount();
        int left = getX();
        g.enableScissor(left, getY(), getRight(), getBottom());
        if (rows.isEmpty()) g.text(font, Component.translatable("caac.routes.none"), left + DESTINATION_X, getY() + 2, DETAIL, false);
        for (var row : rows) {
            int y = getY() + row.top() - scroll;
            if (y + row.height() <= getY()) continue;
            if (y >= getBottom()) break;
            boolean lit = selected.test(row.entry());
            if (lit || row == hovered) g.fill(left, y - 2, scrollBarX(), y + row.height() - 2, lit ? 0x33ffffff : 0x1affffff);
            boolean ok = row.entry().problem().isEmpty();
            CaacGui.lamp(g, left + 4, y + 1, ok ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF);
            var route = row.entry().route();
            g.text(font, Component.literal(route.destination().toString()), left + DESTINATION_X, y, PLAIN, false);
            g.text(font, Component.literal(route.nextHop().toString()), left + NEXT_HOP_X, y, PLAIN, false);
            int lineY = y + LINE;
            for (var line : row.problem()) {
                g.text(font, line, left + DESTINATION_X, lineY, BAD, false);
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
        if (row != null) {
            playDownSound(Minecraft.getInstance().getSoundManager());
            pick.accept(row.entry());
        }
        return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }
}
