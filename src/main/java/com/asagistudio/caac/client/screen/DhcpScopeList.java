package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.naming.HostName;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * One row per host address of the subnet: a checkbox for whether DHCP may lease it, the address, its {@code .local}
 * name and whether it is in use. Clicking the checkbox toggles leasing; clicking elsewhere on the row selects it.
 * Rows are drawn from their index, so a large subnet costs no more than the rows on screen.
 */
final class DhcpScopeList extends AbstractScrollArea {
    static final int ROW = 12;
    /** Where a row's parts start: the checkbox (and what a click on it toggles), the address, the name. */
    static final int CHECK_X = 2, CHECK_HIT = 14, IP_X = 16, NAME_X = 92;
    static final int NAME_COLOR = 0xff8fd3e0, SELECTED = 0x44ffffff;
    /** Taller content scrolls proportionally, because scroll positions are ints. */
    private static final long MAX_CONTENT = 1_000_000_000L;
    private static final Identifier CHECKED = Identifier.withDefaultNamespace("widget/checkbox_selected");
    private static final Identifier UNCHECKED = Identifier.withDefaultNamespace("widget/checkbox");
    private static final Component SELF = Component.translatable("caac.dhcp.self");
    private static final Component IN_USE = Component.translatable("caac.dhcp.in_use");
    private final Font font;
    private final Ipv4Subnet subnet;
    private final DhcpMenu menu;
    private final Consumer<Ipv4Address> toggle;
    private final Supplier<Optional<Ipv4Address>> selected;
    private final Consumer<Ipv4Address> select;

    DhcpScopeList(int x, int y, int width, int height, Font font, Ipv4Subnet subnet, DhcpMenu menu, Consumer<Ipv4Address> toggle,
                  Supplier<Optional<Ipv4Address>> selected, Consumer<Ipv4Address> select) {
        super(x, y, width, height, Component.translatable("caac.dhcp.list"), AbstractScrollArea.defaultSettings(ROW * 3));
        this.font = font;
        this.subnet = subnet;
        this.menu = menu;
        this.toggle = toggle;
        this.selected = selected;
        this.select = select;
    }

    private long virtualHeight() { return subnet.hostCount() * ROW; }
    @Override protected int contentHeight() { return (int)Math.min(virtualHeight(), MAX_CONTENT); }

    /** The virtual pixel at the top edge of the list. */
    private long offset() {
        int max = maxScrollAmount();
        if (max == 0) return 0;
        if (virtualHeight() <= MAX_CONTENT) return (long)scrollAmount();
        return (long)(scrollAmount() / max * (virtualHeight() - height));
    }
    private long rowAt(double mouseY) {
        long row = (offset() + (long)(mouseY - getY())) / ROW;
        return row >= 0 && row < subnet.hostCount() ? row : -1;
    }
    private Component status(Ipv4Address ip) {
        if (ip.equals(menu.view().server())) return SELF;
        return menu.view().inUse().contains(ip) ? IN_USE : null;
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fill(getX(), getY(), getRight(), getBottom(), CaacGui.LIST);
        long offset = offset();
        long first = offset / ROW;
        int shift = (int)(offset % ROW);
        long hovered = isMouseOver(mouseX, mouseY) && mouseX < scrollBarX() ? rowAt(mouseY) : -1;
        var chosen = selected.get();
        g.enableScissor(getX(), getY(), getRight(), getBottom());
        for (long row = first; row < subnet.hostCount(); row++) {
            int y = getY() - shift + (int)((row - first) * ROW);
            if (y >= getBottom()) break;
            var ip = subnet.host(row);
            if (chosen.filter(ip::equals).isPresent()) g.fill(getX(), y, scrollBarX(), y + ROW, SELECTED);
            else if (row == hovered) g.fill(getX(), y, scrollBarX(), y + ROW, 0x33ffffff);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, menu.scope().offers(ip) ? CHECKED : UNCHECKED, getX() + CHECK_X, y + 1, 10, 10);
            g.text(font, ip.toString(), getX() + IP_X, y + 2, 0xffe6eeed, false);
            var status = status(ip);
            int statusX = scrollBarX() - 4 - (status == null ? 0 : font.width(status));
            if (status != null) g.text(font, status, statusX, y + 2, 0xffa9bcba, false);
            // The name ends before the status: a long one is cut with "…" and shown whole on hover.
            var label = menu.names().label(ip);
            if (label.isPresent()) {
                var name = Component.literal(label.get() + "." + HostName.LOCAL);
                int room = statusX - 4 - (getX() + NAME_X);
                if (font.width(name) <= room) {
                    g.text(font, name, getX() + NAME_X, y + 2, NAME_COLOR, false);
                } else if (room > font.width(CaacGui.ELLIPSIS)) {
                    g.text(font, CaacGui.cut(font, name, room), getX() + NAME_X, y + 2, NAME_COLOR, false);
                    if (row == hovered && mouseX >= getX() + NAME_X && mouseX < getX() + NAME_X + room)
                        g.setTooltipForNextFrame(font, name, mouseX, mouseY);
                }
            }
        }
        g.disableScissor();
        extractScrollbar(g, mouseX, mouseY);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!isMouseOver(event.x(), event.y()) || !isValidClickButton(event.buttonInfo())) return false;
        if (updateScrolling(event)) return true;
        long row = rowAt(event.y());
        if (row >= 0) {
            playDownSound(Minecraft.getInstance().getSoundManager());
            if (event.x() < getX() + CHECK_HIT) toggle.accept(subnet.host(row));
            else select.accept(subnet.host(row));
        }
        return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }
}
