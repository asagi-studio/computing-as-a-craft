package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.network.naming.NameNote;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The words the item movers' screens share: application names and what a mover is doing, with its lamp. */
final class TransferText {
    private TransferText() {}

    /** An application's name with its tier ("Simple Storage"), or "empty". */
    static Component service(Optional<Service> service) {
        return Component.translatable(service.map(s -> "caac.service." + s.name().toLowerCase(Locale.ROOT)).orElse("caac.service.none"));
    }

    /** What the status says: {@code rate} fills "Sending %s/s"; {@code service} names what is full. */
    static Component status(TransferStatus status, Optional<Service> service, String rate) {
        var key = "caac.transfer.status." + status.name().toLowerCase(Locale.ROOT);
        return switch (status) {
            case SENDING -> Component.translatable(key, rate);
            case FULL, NOT_RECEIVER, NO_ITEMS, NO_LIQUIDS -> Component.translatable(key,
                    service.isPresent() ? service(service) : Component.translatable("caac.transfer.destination"));
            default -> Component.translatable(key);
        };
    }

    /**
     * A lamp and {@code text} at label position {@code x, y}, wrapped to {@code width} on at most {@code maxLines} lines.
     * A longer text ends in "…" and shows whole on hover. Answers the next free row.
     */
    static int lampLine(GuiGraphicsExtractor g, Font font, int x, int y, int width, Component text, boolean fine, int maxLines, CaacGui.Mouse mouse) {
        int color = fine ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT;
        CaacGui.lamp(g, x, y + 1, fine ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF);
        int textWidth = width - 9, top = y;
        var lines = font.split(text, textWidth);
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
            if (i == maxLines - 1 && lines.size() > maxLines) {
                var rest = new StringBuilder();
                lines.get(i).accept((index, style, codePoint) -> { rest.appendCodePoint(codePoint); return true; });
                var last = font.plainSubstrByWidth(rest.toString(), textWidth - font.width(CaacGui.ELLIPSIS)) + CaacGui.ELLIPSIS;
                g.text(font, Component.literal(last), x + 9, y, color, false);
                CaacGui.hover(g, font, text, x, top - 1, width, (i + 1) * (font.lineHeight + 1), mouse);
            } else {
                g.text(font, lines.get(i), x + 9, y, color, false);
            }
            y += font.lineHeight + 1;
        }
        return y;
    }

    /**
     * What a field's saved name stands for now: "kiln1.local is 192.168.20.7", or why it stands for nothing ("No
     * kiln9.local in this LAN"). Empty for a field that holds an address.
     */
    static Optional<Component> nameNote(String saved, NameNote note) {
        if (note.resolvedNow()) return Optional.of(Component.translatable("caac.name.resolved", saved, note.address().toString()));
        return note.problem().map(problem -> Component.translatable("caac." + problem.key(), saved));
    }
    /** The colour of a {@link #nameNote}: muted when the name stands for an address, the lamp's orange when not. */
    static int nameNoteColor(NameNote note) { return note.resolvedNow() ? CaacGui.MUTED : CaacGui.LAMP_OFF_TEXT; }

    /** {@code text} right-aligned to {@code right}. */
    static void right(GuiGraphicsExtractor g, Font font, Component text, int right, int y, int color) {
        g.text(font, text, right - font.width(text), y, color, false);
    }
}
