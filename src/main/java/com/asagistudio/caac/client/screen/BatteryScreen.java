package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.BatteryMenu;
import com.asagistudio.caac.power.BatteryForecast;
import com.asagistudio.caac.power.SimpleBatteryCore;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * A Simple Battery's screen. The title row has a lamp for what it does (charging, discharging, full, empty or idle).
 * One well shows the charge in percent, as a bar and in FE, what comes in from how many generators and goes out to how
 * many routers, and how long until it is full or empty at that rate. There is nothing to set and no inventory.
 */
public final class BatteryScreen extends AbstractContainerScreen<BatteryMenu> {
    /** The well, and the rows in it, in label coordinates. */
    static final int WELL_TOP = 18, STORED_Y = 22, BAR_Y = 34, AMOUNT_Y = 44, IN_Y = 58, OUT_Y = 69, FORECAST_Y = 84,
            WELL_BOTTOM = 97, HEIGHT = WELL_BOTTOM + 7;
    /** The rate column starts at least here, and the generators or routers it names {@link #WHO_GAP} after it. */
    static final int VALUE_X = 40, WHO_GAP = 48;
    private static final int IDLE_LAMP = 0xff8a9899;

    BatteryScreen(BatteryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CaacGui.W, HEIGHT);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        CaacGui.panel(g, leftPos, topPos, imageWidth, imageHeight);
        CaacGui.well(g, leftPos + 7, topPos + WELL_TOP, leftPos + CaacGui.WELL_RIGHT, topPos + WELL_BOTTOM);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        var mouse = new CaacGui.Mouse(x, y, leftPos, topPos);
        var state = menu.state();
        var word = Component.translatable("caac.battery.state." + state.name().toLowerCase(Locale.ROOT));
        int wordX = CaacGui.TITLE_RIGHT - font.width(word);
        CaacGui.fitted(g, font, title, titleLabelX, titleLabelY, wordX - 8 - 4 - titleLabelX, CaacGui.TEXT, mouse);
        CaacGui.lamp(g, wordX - 8, 7, lamp(state));
        g.text(font, word, wordX, 6, text(state), false);

        int stored = menu.stored(), capacity = menu.capacity();
        g.text(font, Component.translatable("caac.battery.stored"), 11, STORED_Y, CaacGui.TEXT, false);
        var percent = Component.translatable("caac.battery.percent", Integer.toString((int)(stored * 100L / capacity)));
        g.text(font, percent, CaacGui.RIGHT - font.width(percent), STORED_Y, CaacGui.TEXT, false);
        CaacGui.inset(g, 11, BAR_Y, CaacGui.RIGHT, BAR_Y + 6);
        int filled = (int)Math.round((CaacGui.RIGHT - 11) * Math.min(1.0, (double)stored / capacity));
        boolean low = state == SimpleBatteryCore.State.DISCHARGING || state == SimpleBatteryCore.State.EMPTY;
        g.fill(11, BAR_Y, 11 + filled, BAR_Y + 6, low ? CaacGui.LAMP_OFF : CaacGui.LAMP_ON);
        g.text(font, Component.translatable("caac.battery.amount", DeviceScreen.number(stored), DeviceScreen.number(capacity)),
                11, AMOUNT_Y, CaacGui.MUTED, false);

        Component[][] rows = {
                {Component.translatable("caac.battery.in"), Component.translatable("caac.battery.in_rate", DeviceScreen.number(menu.in())),
                        count(menu.generators(), "caac.battery.from")},
                {Component.translatable("caac.battery.out"), Component.translatable("caac.power.rate", DeviceScreen.number(menu.out())),
                        count(menu.routers(), "caac.battery.to")}};
        int valueX = VALUE_X;
        for (var row : rows) valueX = Math.max(valueX, 15 + font.width(row[0]));
        int[] ys = {IN_Y, OUT_Y};
        for (int i = 0; i < rows.length; i++) {
            g.text(font, rows[i][0], 11, ys[i], CaacGui.MUTED, false);
            g.text(font, rows[i][1], valueX, ys[i], CaacGui.TEXT, false);
            CaacGui.fitted(g, font, rows[i][2], valueX + WHO_GAP, ys[i], CaacGui.RIGHT - valueX - WHO_GAP, CaacGui.MUTED, mouse);
        }
        forecast(state, stored, capacity, menu.in(), menu.out()).ifPresent(line ->
                CaacGui.fitted(g, font, line, 11, FORECAST_Y, CaacGui.RIGHT - 11,
                        state == SimpleBatteryCore.State.CHARGING ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT, mouse));
    }

    /** "from 1 generator", "to 2 routers", or none. */
    private static Component count(int n, String key) {
        if (n == 0) return Component.translatable(key + "_none");
        return n == 1 ? Component.translatable(key + "_one") : Component.translatable(key, Integer.toString(n));
    }
    /** How long until full while charging, or how long it lasts while discharging; why nothing comes when empty. */
    static Optional<Component> forecast(SimpleBatteryCore.State state, int stored, int capacity, int in, int out) {
        return switch (state) {
            case CHARGING -> BatteryForecast.minutesToFull(stored, capacity, in - out).stream().boxed().findFirst()
                    .map(minutes -> Component.translatable("caac.battery.full_in", duration(minutes)));
            case DISCHARGING -> BatteryForecast.minutesLeft(stored, out - in).stream().boxed().findFirst()
                    .map(minutes -> Component.translatable("caac.battery.lasts", duration(minutes), DeviceScreen.number(out - in)));
            case EMPTY -> Optional.of(Component.translatable("caac.battery.empty_note"));
            default -> Optional.empty();
        };
    }
    /** "13 min", or "2 h 5 min" from an hour on. */
    static Component duration(int minutes) {
        if (minutes < 60) return Component.translatable("caac.battery.minutes", Integer.toString(minutes));
        return Component.translatable("caac.battery.hours", Integer.toString(minutes / 60), Integer.toString(minutes % 60));
    }
    private static int lamp(SimpleBatteryCore.State state) {
        return switch (state) {
            case CHARGING, FULL -> CaacGui.LAMP_ON;
            case DISCHARGING, EMPTY -> CaacGui.LAMP_OFF;
            case IDLE -> IDLE_LAMP;
        };
    }
    private static int text(SimpleBatteryCore.State state) {
        return switch (state) {
            case CHARGING, FULL -> CaacGui.LAMP_ON_TEXT;
            case DISCHARGING, EMPTY -> CaacGui.LAMP_OFF_TEXT;
            case IDLE -> CaacGui.MUTED;
        };
    }
}
