package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.LoadBalancerMenu;
import com.asagistudio.caac.network.transfer.TransferStatus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * A Simple Load Balancer: its eight destinations, each "IP or name : port" with Set and Configure, and on the right
 * how many items it passed on (green) or why it is passed over (orange). Under them, whether it shares items out.
 * Wider than the other screens ({@link #W}), so a row has room for its fields, both buttons and its count.
 */
final class LoadBalancerScreen extends AppScreen<LoadBalancerMenu> {
    /** The panel's width, and where right-aligned text ends. */
    static final int W = 330, RIGHT = W - 11, WELL_RIGHT = W - 7;
    /** A row: its lamp, the fields, Set, Configure, then the count up to {@link #RIGHT}. */
    static final int ROWS_Y = 46, ROW_STEP = 17, LAMP_X = 12, FIELD_X = 20, PORT_X = FIELD_X + CaacGui.IP_W + CaacGui.PORT_GAP,
            SET_X = 164, SET_W = 26, CONFIGURE_X = 193, CONFIGURE_W = 57, COUNT_LEFT = CONFIGURE_X + CONFIGURE_W + 4;
    static final int WELL_BOTTOM = ROWS_Y + LoadBalancerMenu.ROWS * ROW_STEP + 2, STATUS_Y = WELL_BOTTOM + 6, HEIGHT = STATUS_Y + 18;

    private final Fields[] rows = new Fields[LoadBalancerMenu.ROWS];
    private final Button[] configure = new Button[LoadBalancerMenu.ROWS];

    LoadBalancerScreen(LoadBalancerMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, W, HEIGHT); }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < LoadBalancerMenu.ROWS; i++) {
            int y = ROWS_Y + i * ROW_STEP, row = i;
            var fields = rows[i] = fields(FIELD_X, y + 1, 14, CaacGui.PORT_W, menu.destinations[i], (typed, port) -> menu.rowShows(row, typed, port));
            button(SET_X, y + 1, SET_W, 14, Component.translatable("caac.set"), () -> send("dest" + row, fields));
            configure[i] = button(CONFIGURE_X, y + 1, CONFIGURE_W, 14, Component.translatable("caac.balancer.configure"),
                    () -> send("cfg" + row, "", 0));
        }
        containerTick();
    }
    /** An empty row's Configure stays in place, greyed out like any button that cannot be pressed. */
    @Override protected void containerTick() {
        super.containerTick();
        for (int i = 0; i < LoadBalancerMenu.ROWS; i++) if (configure[i] != null) configure[i].active = menu.rowSet(i);
    }

    @Override void decorate(GuiGraphicsExtractor g) {
        CaacGui.well(g, leftPos + 7, topPos + 20, leftPos + WELL_RIGHT, topPos + WELL_BOTTOM);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        var mouse = mouse(x, y);
        heading(g, mouse);
        g.text(font, Component.translatable("caac.balancer.destinations"), 11, 24, CaacGui.TEXT, false);
        TransferText.right(g, font, Component.translatable("caac.balancer.even"), RIGHT, 24, CaacGui.MUTED);
        g.text(font, Component.translatable("caac.balancer.address"), FIELD_X, 35, CaacGui.MUTED, false);
        g.text(font, Component.translatable("caac.balancer.port"), PORT_X, 35, CaacGui.MUTED, false);
        TransferText.right(g, font, Component.translatable("caac.balancer.sent"), RIGHT, 35, CaacGui.MUTED);
        int set = 0, serving = 0;
        for (int i = 0; i < LoadBalancerMenu.ROWS; i++) {
            int rowY = ROWS_Y + i * ROW_STEP;
            var field = rows[i];
            if (field.showsSaved()) TransferText.nameNote(field.savedText(), menu.rowNote(i)).ifPresent(text -> fieldHover(g, field, text, mouse));
            if (!menu.rowSet(i)) continue;
            set++;
            var reason = menu.reason(i);
            if (reason.isEmpty()) serving++;
            CaacGui.lamp(g, LAMP_X, rowY + 5, reason.isEmpty() ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF);
            var word = reason.map(LoadBalancerScreen::reasonWord).orElse(Component.literal(Integer.toString(menu.sent(i))));
            int width = Math.min(font.width(word), RIGHT - COUNT_LEFT);
            CaacGui.fitted(g, font, word, RIGHT - width, rowY + 4, width, reason.isEmpty() ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT, mouse);
            // Hovering the count tells it in full: what reaches there, why it is passed over, and how many went.
            var app = AppScreen.app(menu.rowApp(i));
            var sent = Component.translatable("caac.balancer.sent_count", Integer.toString(menu.sent(i)));
            var detail = reason.isPresent()
                    ? Component.empty().append(TransferText.status(reason.get(), AppMenu.service(menu.rowApp(i)), "")).append(" / ").append(sent)
                    : Component.empty().append(app).append(" / ").append(sent);
            CaacGui.hover(g, font, detail, COUNT_LEFT, rowY + 3, RIGHT - COUNT_LEFT, 10, mouse);
        }
        var status = set == 0 ? Component.translatable("caac.transfer.status.no_target")
                : serving == 0 ? Component.translatable("caac.balancer.all_refused")
                : Component.translatable("caac.balancer.sending", Integer.toString(serving), Integer.toString(set));
        TransferText.lampLine(g, font, 8, STATUS_Y, W - 16, status, serving > 0, 1, mouse);
    }

    /** The short word a row shows for why it is passed over. */
    static Component reasonWord(TransferStatus status) { return Component.translatable("caac.balancer.reason." + reasonKey(status)); }
    static String reasonKey(TransferStatus status) {
        return switch (status) {
            case FULL -> "full";
            case NAME_NOT_FOUND, NAME_UNRESOLVED -> "no_name";
            case NO_APP -> "no_app";
            case NETWORK_DOWN, NO_POWER -> "no_power";
            case NOT_RECEIVER, NOT_STORAGE, NOT_QUEUE -> "not_used";
            case CLAIMED -> "claimed";
            case LOOP -> "loop";
            case TOO_DEEP -> "too_deep";
            default -> "unreachable";
        };
    }
    /** Every word {@link #reasonKey} gives, for the tests that check they fit. */
    static final java.util.List<String> REASONS = java.util.List.of("full", "no_name", "no_app", "no_power", "not_used", "claimed", "loop", "too_deep", "unreachable");
}
