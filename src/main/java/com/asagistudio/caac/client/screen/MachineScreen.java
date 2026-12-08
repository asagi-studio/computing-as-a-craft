package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.MachineMenu;
import com.asagistudio.caac.network.payload.MachineAction;
import com.asagistudio.caac.network.transfer.TransferSpeed;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * A Simple FA machine's screen. The address comes first, as on every device; then one well per port: where its
 * results go ("IP : port" and Set), its tool and materials, the arrow that fills as a piece is worked, its results,
 * and how sending them on goes.
 */
public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final Identifier ARROW = Identifier.withDefaultNamespace("container/furnace/burn_progress");
    /** Inside a port's well: "Port n", then on the same row its destination "IP : port" and Set. */
    static final int LABEL_Y = 8, FIELD_X = 52, FIELD_Y = 4, PORT_X = FIELD_X + CaacGui.IP_W + CaacGui.PORT_GAP, SET_X = 195, SET_W = 42;
    private EditBox address;
    private final EditBox[] targets;
    private final EditBox[] ports;
    private String lastAddress;
    private CaacGui.Mouse mouse = new CaacGui.Mouse(0, 0, 0, 0);

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CaacGui.W, height(menu.layout));
        inventoryLabelY = MachineMenu.inventoryY(menu.layout) - 11;
        targets = new EditBox[menu.layout.ports()];
        ports = new EditBox[menu.layout.ports()];
    }

    static int height(com.asagistudio.caac.block.machine.MachineBlockEntity.Layout layout) { return MachineMenu.inventoryY(layout) + 82; }

    @Override protected void init() {
        super.init();
        address = new EditBox(font, leftPos + CaacGui.IP_X, topPos + 33, CaacGui.IP_W, 16, Component.translatable("caac.ip"));
        address.setHint(Component.translatable("caac.ip"));
        address.setMaxLength(15);
        address.setFilter(s -> s.matches("[0-9.]*"));
        addRenderableWidget(address);
        button(CaacGui.SET_X, 32, CaacGui.SET_W, Component.translatable("caac.set"), () -> send("set", -1, address.getValue(), 0));
        button(CaacGui.AUTO_X, 32, CaacGui.AUTO_W, Component.translatable("caac.auto"), () -> send("auto", -1, "", 0));
        for (int port = 0; port < menu.layout.ports(); port++) {
            int top = MachineMenu.portTop(port), p = port;
            var target = AppScreen.destinationBox(font, leftPos + FIELD_X, topPos + top + FIELD_Y, CaacGui.IP_W, 16);
            target.setValue(menu.targets[port]);
            targets[port] = addRenderableWidget(target);
            var appPort = new EditBox(font, leftPos + PORT_X, topPos + top + FIELD_Y, CaacGui.PORT_W, 16, Component.translatable("caac.app_port"));
            appPort.setMaxLength(5);
            appPort.setFilter(s -> s.matches("[0-9]*"));
            appPort.setHint(Component.translatable("caac.port_hint"));
            appPort.setValue(menu.targets[port].isEmpty() ? "" : Integer.toString(menu.targetPorts[port]));
            ports[port] = addRenderableWidget(appPort);
            button(SET_X, top + FIELD_Y - 1, SET_W, Component.translatable("caac.set"), () -> {
                if (targets[p].getValue().isBlank()) send("clear", p, "", 0);
                else send("send", p, targets[p].getValue(), ports[p].getValue().isEmpty() ? 0 : Integer.parseInt(ports[p].getValue()));
            });
        }
        showAddress();
    }
    private void button(int x, int y, int w, Component label, Runnable action) {
        addRenderableWidget(Button.builder(label, b -> action.run()).bounds(leftPos + x, topPos + y, w, 18).build());
    }
    private void send(String action, int port, String text, int appPort) {
        ClientPacketDistributor.sendToServer(new MachineAction(menu.containerId, action, port, text, appPort));
    }
    private void showAddress() {
        lastAddress = menu.address();
        address.setValue(lastAddress);
    }
    @Override protected void containerTick() {
        super.containerTick();
        if (!menu.address().equals(lastAddress)) showAddress();
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        int x = leftPos, y = topPos;
        CaacGui.panel(g, x, y, imageWidth, imageHeight);
        for (int port = 0; port < menu.layout.ports(); port++) {
            int top = y + MachineMenu.portTop(port);
            CaacGui.well(g, x + 7, top, x + CaacGui.WELL_RIGHT, top + MachineMenu.PORT_STEP - 3);
            // The arrow from materials to results: a dark track, filled as the piece comes along.
            int arrowX = x + MachineMenu.arrowX(menu.layout), arrowY = top + MachineMenu.SLOT_ROW;
            CaacGui.inset(g, arrowX, arrowY + 6, arrowX + 22, arrowY + 10);
            int filled = Math.round(menu.progress(port) / 1000F * 24);
            if (filled > 0) g.blitSprite(RenderPipelines.GUI_TEXTURED, ARROW, 24, 16, 0, 0, arrowX, arrowY, filled, 16);
        }
        for (var slot : menu.slots) CaacGui.slot(g, x + slot.x, y + slot.y);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        mouse = new CaacGui.Mouse(x, y, leftPos, topPos);
        var cable = Component.translatable(menu.cabled() ? "caac.link" : "caac.offline");
        int lampX = CaacGui.TITLE_RIGHT - font.width(cable) - 8;
        CaacGui.fitted(g, font, title, titleLabelX, titleLabelY, lampX - 4 - titleLabelX, CaacGui.TEXT, mouse);
        CaacGui.status(g, font, CaacGui.TITLE_RIGHT, cable, menu.cabled());
        g.text(font, Component.translatable("caac.ip"), 8, 22, CaacGui.TEXT, false);
        lanLabel().ifPresent(lan -> g.text(font, lan, 8, 54, CaacGui.MUTED, false));
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
        for (int port = 0; port < menu.layout.ports(); port++) portLabels(g, port);
    }
    private Optional<Component> lanLabel() {
        if (!menu.cabled() || !menu.lanCabled()) return Optional.empty();
        return Optional.of(menu.lanSubnet().<Component>map(subnet -> Component.translatable("caac.lan", subnet.toString()))
                .orElseGet(() -> Component.translatable("caac.lan_no_router")));
    }
    /** A port's name before its destination, the ":" of its fields, and how sending its results on goes. */
    private void portLabels(GuiGraphicsExtractor g, int port) {
        int top = MachineMenu.portTop(port);
        g.text(font, Component.translatable("caac.machine.port", Integer.toString(port)), 11, top + LABEL_Y, CaacGui.TEXT, false);
        g.text(font, Component.literal(":"), FIELD_X + CaacGui.IP_W + 2, top + LABEL_Y, CaacGui.TEXT, false);
        // Beside the results: two lines at most, a longer reason ending in "…" and whole on hover.
        int left = statusX(menu.layout), width = CaacGui.RIGHT - left;
        var status = menu.status(port);
        if (status == TransferStatus.NO_TARGET) {
            var lines = font.split(Component.translatable("caac.machine.no_target"), width);
            for (int i = 0; i < Math.min(2, lines.size()); i++)
                g.text(font, lines.get(i), left, top + MachineMenu.SLOT_ROW + i * (font.lineHeight + 1), CaacGui.MUTED, false);
            return;
        }
        TransferText.lampLine(g, font, left, top + MachineMenu.SLOT_ROW, width,
                TransferText.status(status, menu.service(port), TransferSpeed.SIMPLE_MAX.perSecond()), status.fine(), 2, mouse);
    }
    /** Where a port's state starts: after its last result slot. */
    static int statusX(com.asagistudio.caac.block.machine.MachineBlockEntity.Layout layout) {
        return MachineMenu.outputX(layout, layout.outputs() - 1) + 22;
    }
}
