package com.asagistudio.caac.client.screen;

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
            case FULL, NOT_RECEIVER -> Component.translatable(key,
                    service.isPresent() ? service(service) : Component.translatable("caac.transfer.destination"));
            default -> Component.translatable(key);
        };
    }

    /** A lamp and {@code text}, wrapped to {@code width}, at label position {@code x, y}; answers the next free row. */
    static int lampLine(GuiGraphicsExtractor g, Font font, int x, int y, int width, Component text, boolean fine) {
        CaacGui.lamp(g, x, y + 1, fine ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF);
        for (var line : font.split(text, width - 9)) {
            g.text(font, line, x + 9, y, fine ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT, false);
            y += font.lineHeight + 1;
        }
        return y;
    }

    /** {@code text} right-aligned to {@code right}. */
    static void right(GuiGraphicsExtractor g, Font font, Component text, int right, int y, int color) {
        g.text(font, text, right - font.width(text), y, color, false);
    }
}
