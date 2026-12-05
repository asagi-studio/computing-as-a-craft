package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.TransporterMenu;
import com.asagistudio.caac.network.transfer.FilterMode;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferSpeed;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A Simple Data Transporter: From and To as "IP : port", the filter, the speed with "-" and "+", and its state. */
final class TransporterScreen extends AppScreen<TransporterMenu> {
    private static final int FROM_Y = 21, TO_Y = 51, FILTER_TOP = 88, SPEED_Y = 131, STATUS_Y = 152;
    private Button modeButton;
    private Fields from, to;

    TransporterScreen(TransporterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, TransporterMenu.INVENTORY_Y + 80);
        inventoryLabelY = TransporterMenu.INVENTORY_Y - 11;
    }

    @Override protected void init() {
        super.init();
        from = fields(11, FROM_Y + 10, 16, CaacGui.PORT_W, menu.from, menu::fromShows);
        button(CaacGui.ROW_SET_X, FROM_Y + 9, CaacGui.ROW_SET_W, 18, Component.translatable("caac.set"), () -> send("from", from));
        to = fields(11, TO_Y + 10, 16, CaacGui.PORT_W, menu.to, menu::toShows);
        button(CaacGui.ROW_SET_X, TO_Y + 9, CaacGui.ROW_SET_W, 18, Component.translatable("caac.set"), () -> send("to", to));
        modeButton = button(CaacGui.RIGHT - MODE_W, FILTER_TOP + 1, MODE_W, 14, modeLabel(), () -> send("mode", "", 0));
        button(60, SPEED_Y - 4, 18, 16, Component.literal("−"), () -> send("slower", "", 0));
        button(146, SPEED_Y - 4, 18, 16, Component.literal("+"), () -> send("faster", "", 0));
    }
    /** The filter mode button: wide enough for "Filter items only" in every language. */
    static final int MODE_W = 100;

    /** The button names the mode in use: "Send everything" or "Filter items only". */
    private Component modeLabel() {
        return Component.translatable(menu.filterMode() == FilterMode.ALL ? "caac.transporter.mode.all" : "caac.transporter.mode.listed");
    }
    @Override protected void containerTick() {
        super.containerTick();
        if (modeButton != null) modeButton.setMessage(modeLabel());
    }

    @Override void decorate(GuiGraphicsExtractor g) {
        CaacGui.well(g, leftPos + 7, topPos + 18, leftPos + CaacGui.WELL_RIGHT, topPos + 84);
        CaacGui.well(g, leftPos + 7, topPos + FILTER_TOP, leftPos + CaacGui.WELL_RIGHT, topPos + 148);
    }
    /** In "send everything" the filter is not used: its slots are dimmed over their items, which are kept. */
    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        if (menu.filterMode() == FilterMode.ALL) {
            int last = 12 + (TransferSettings.FILTER_SLOTS - 1) * TransporterMenu.FILTER_STEP;
            g.fill(11, TransporterMenu.FILTER_Y - 1, last + 17, TransporterMenu.FILTER_Y + 17, 0x99404A4A);
        }
        var mouse = mouse(x, y);
        heading(g, mouse);
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.transporter.from"), 11, FROM_Y, CaacGui.TEXT, false);
        fieldState(g, from, menu.fromApp(), menu.fromNote(), 70, FROM_Y, mouse);
        g.text(font, Component.translatable("caac.transporter.to"), 11, TO_Y, CaacGui.TEXT, false);
        fieldState(g, to, menu.toApp(), menu.toNote(), 70, TO_Y, mouse);
        g.text(font, Component.translatable("caac.transporter.filter"), 11, FILTER_TOP + 4, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.transporter.speed"), 11, SPEED_Y, CaacGui.TEXT, false);
        CaacGui.centered(g, font, Component.translatable("caac.transporter.rate", menu.speed().perSecond()), 112, SPEED_Y, CaacGui.TEXT);
        var max = Component.translatable("caac.transporter.max", TransferSpeed.SIMPLE_MAX.perSecond());
        TransferText.right(g, font, max, CaacGui.RIGHT, SPEED_Y, CaacGui.MUTED);
        var status = menu.status();
        TransferText.lampLine(g, font, 8, STATUS_Y, CaacGui.W - 16,
                TransferText.status(status, AppMenu.service(menu.statusService()), menu.speed().perSecond()), status.fine(), 1, mouse);
    }
}
