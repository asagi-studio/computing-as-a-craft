package com.asagistudio.caac.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.KeyEvent;
import com.asagistudio.caac.network.topology.CableKind;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/**
 * The look shared by CaaC screens: a framed panel with a lit top-left and shaded bottom-right, recessed slots and
 * wells that group controls, dark lists sunk into the panel, and a lamp on the title row for a device's state.
 * Labels are drawn without shadow so they stay sharp on the light panel.
 */
final class CaacGui {
    static final int PANEL = 0xffbdcbc9;

    /**
     * Gives a key to the focused edit box, so that typing in it never reaches the container screen: there "e" is
     * the inventory key, which closes it, and the digits and "q" move or drop items. Escape still closes the screen
     * and Tab still moves the focus. Call first from a screen's {@code keyPressed}; true means the key is taken.
     */
    static boolean typing(GuiEventListener focused, KeyEvent event) {
        if (!(focused instanceof EditBox box) || !box.canConsumeInput() || !fieldKeeps(event)) return false;
        box.keyPressed(event);
        return true;
    }
    /** Whether a focused edit box keeps a key: every key but Escape (close) and Tab (next field). */
    static boolean fieldKeeps(KeyEvent event) { return !event.isEscape() && !event.isCycleFocus(); }
    static final int EDGE = 0xff1f2b2c;
    static final int HILITE = 0xffedf3f2;
    static final int SHADE = 0xff8fa3a4;
    static final int SLOT_FILL = 0xff8fa3a4;
    static final int SLOT_DARK = 0xff4f6365;
    static final int WELL = 0xffb0c0be;
    static final int TEXT = 0xff253537;
    static final int MUTED = 0xff4d5f61;
    static final int LIST = 0xff2b3a3c;
    static final int LIST_RULE = 0xff3f5254;
    static final int LAMP_ON = 0xff3fa34a;
    static final int LAMP_ON_TEXT = 0xff2f6b35;
    static final int LAMP_OFF = 0xffc98a1e;
    static final int LAMP_OFF_TEXT = 0xff7a4f0c;

    /** Every device and application screen is this wide: the route table's and the diagnostics' width. */
    static final int W = com.asagistudio.caac.menu.DeviceMenu.SCREEN_WIDTH;
    /** Wells end here; right-aligned labels, lamps and buttons end at {@link #RIGHT}, the title row's at {@link #TITLE_RIGHT}. */
    static final int WELL_RIGHT = W - 7, RIGHT = W - 11, TITLE_RIGHT = W - 8;
    /** Every IPv4 field is this wide, so "255.255.255.255" fits; the port is a field of its own, {@link #PORT_GAP} to the right. */
    static final int IP_W = 104, PORT_W = 30, PORT_GAP = 6;
    /** A host's address row: the field, then Set and Auto IP beside it. */
    static final int IP_X = 8, SET_X = 116, SET_W = 50, AUTO_X = 170, AUTO_W = 70;
    /** The Set button on the right of an "IP : port" row. */
    static final int ROW_SET_W = 57, ROW_SET_X = RIGHT - ROW_SET_W;

    private CaacGui() {}

    /** The panel of {@code w} x {@code h} at screen position {@code x, y}. */
    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
        g.fill(x + 1, y + 1, x + w - 2, y + 3, HILITE);
        g.fill(x + 1, y + 1, x + 3, y + h - 2, HILITE);
        g.fill(x + 3, y + h - 3, x + w - 1, y + h - 1, SHADE);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, SHADE);
    }

    /** A recessed slot whose item sits at {@code x, y}. */
    static void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, HILITE);
        g.fill(x - 1, y - 1, x + 16, y + 16, SLOT_DARK);
        g.fill(x, y, x + 16, y + 16, SLOT_FILL);
    }

    /** A shallow recessed area that groups related controls. */
    static void well(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        g.fill(x0, y0, x1, y1, HILITE);
        g.fill(x0, y0, x1 - 1, y1 - 1, SHADE);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, WELL);
    }

    /** The bevel around a dark list whose content area is {@code x0, y0} to {@code x1, y1}. */
    static void inset(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, HILITE);
        g.fill(x0 - 1, y0 - 1, x1, y1, SLOT_DARK);
        g.fill(x0, y0, x1, y1, LIST);
    }

    /** A 5x5 lamp whose top-left is {@code x, y}. */
    static void lamp(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x, y, x + 5, y + 5, color);
    }

    /** A lamp and its word, right-aligned to {@code right} on the title row (label coordinates). */
    static void status(GuiGraphicsExtractor g, Font font, int right, Component label, boolean on) {
        int x = right - font.width(label);
        lamp(g, x - 8, 7, on ? LAMP_ON : LAMP_OFF);
        g.text(font, label, x, 6, on ? LAMP_ON_TEXT : LAMP_OFF_TEXT, false);
    }

    /** The name of a Basic Router NIC named by its key face: LAN, or WAN for the side its fiber optic cable joins. */
    static Component nicName(Direction key) {
        return Component.translatable(CableKind.ofKey(key) == CableKind.FIBER ? "caac.nic.wan" : "caac.nic.lan");
    }

    static void centered(GuiGraphicsExtractor g, Font font, Component text, int centerX, int y, int color) {
        g.text(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    /** The mouse, on the screen and relative to the panel at {@code left, top}, where labels are drawn. */
    record Mouse(int x, int y, int left, int top) {
        boolean over(int labelX, int labelY, int w, int h) {
            int mx = x - left, my = y - top;
            return mx >= labelX && mx < labelX + w && my >= labelY && my < labelY + h;
        }
    }
    /** {@code text} on one line within {@code width}: cut with "…" when it is longer, the whole text shown on hover. */
    static void fitted(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int width, int color, Mouse mouse) {
        if (font.width(text) <= width) {
            g.text(font, text, x, y, color, false);
            return;
        }
        g.text(font, cut(font, text, width), x, y, color, false);
        hover(g, font, text, x, y - 1, width, font.lineHeight + 1, mouse);
    }
    /** The head of {@code text} that fits {@code width} with "…" after it. */
    static Component cut(Font font, Component text, int width) {
        return Component.literal(font.substrByWidth(text, width - font.width(ELLIPSIS)).getString() + ELLIPSIS);
    }
    /** Shows {@code text} as a tooltip while the mouse is over the area at {@code x, y} (label coordinates). */
    static void hover(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int w, int h, Mouse mouse) {
        if (mouse.over(x, y, w, h)) g.setTooltipForNextFrame(font, text, mouse.x(), mouse.y());
    }
    static final String ELLIPSIS = "…";
}
