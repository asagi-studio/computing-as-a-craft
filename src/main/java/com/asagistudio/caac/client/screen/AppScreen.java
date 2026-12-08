package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.SavedField;
import com.asagistudio.caac.network.naming.NameNote;
import com.asagistudio.caac.network.payload.AppEdit;
import com.asagistudio.caac.network.transfer.Endpoint;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** What the application screens share: the panel, Back, "IP : port" fields with Set, and the application names. */
abstract class AppScreen<M extends AppMenu> extends AbstractContainerScreen<M> {
    /** The ":" between each pair of fields, drawn with the labels. */
    private final List<int[]> colons = new ArrayList<>();

    AppScreen(M menu, Inventory inventory, Component title, int height) { this(menu, inventory, title, CaacGui.W, height); }
    /** A screen wider than the others' {@link CaacGui#W}: the load balancer's rows need the room. */
    AppScreen(M menu, Inventory inventory, Component title, int width, int height) {
        super(menu, inventory, title, width, height);
        inventoryLabelX = 8;
    }

    @Override protected void init() {
        super.init();
        colons.clear();
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
            .bounds(leftPos + imageWidth - 48, topPos + 3, 42, 14).build());
    }

    /** How a screen asks its menu whether fields holding an address text and a port name what the server has saved. */
    @FunctionalInterface interface SavedNow { boolean shows(String typed, int port); }
    /** An "address : port" pair of fields; {@code saved} tells whether they name what the server has saved now. */
    record Fields(EditBox ip, EditBox port, SavedNow saved) {
        String address() { return ip.getValue(); }
        int portNumber() { return SavedField.port(port.getValue()); }
        /**
         * Whether the fields name what the server has saved, also just after a Set, so what the server tells about
         * it fits. "kiln1" names what was saved as "kiln1.local".
         */
        boolean showsSaved() { return saved.shows(address(), portNumber()); }
        /** The address as the server saves it: "kiln1" reads "kiln1.local". */
        String savedText() { return Endpoint.parse(address(), portNumber()).text(); }
    }
    /**
     * An "address : port" pair at {@code x, y}, {@code h} tall, showing {@code saved}: the address field is
     * {@link CaacGui#IP_W} wide and takes an IPv4 address or a name, the port {@code portWidth} wide {@link CaacGui#PORT_GAP} to its right. An unset
     * endpoint leaves both empty with a faint hint.
     */
    Fields fields(int x, int y, int h, int portWidth, Endpoint saved, SavedNow savedNow) {
        int ipWidth = CaacGui.IP_W;
        colons.add(new int[] {x + ipWidth + 2, y + (h - 8) / 2});
        var ip = destinationBox(font, leftPos + x, topPos + y, ipWidth, h);
        ip.setValue(saved.text());
        addRenderableWidget(ip);
        var port = new EditBox(font, leftPos + x + ipWidth + CaacGui.PORT_GAP, topPos + y, portWidth, h, Component.translatable("caac.app_port"));
        port.setMaxLength(5);
        port.setFilter(s -> s.matches("[0-9]*"));
        port.setHint(Component.translatable("caac.port_hint"));
        port.setValue(saved.set() ? Integer.toString(saved.port()) : "");
        addRenderableWidget(port);
        return new Fields(ip, port, savedNow);
    }
    /** A field for another device's address: an IPv4 address or a name, such as {@code kiln1.local}. */
    static EditBox destinationBox(net.minecraft.client.gui.Font font, int x, int y, int w, int h) {
        var box = new EditBox(font, x, y, w, h, Component.translatable("caac.target_ip"));
        box.setHint(Component.translatable("caac.target_hint"));
        box.setMaxLength(AppMenu.FIELD_MAX);
        box.setFilter(s -> s.matches("[0-9A-Za-z.-]*"));
        return box;
    }
    Button button(int x, int y, int w, int h, Component label, Runnable action) {
        return addRenderableWidget(Button.builder(label, b -> action.run()).bounds(leftPos + x, topPos + y, w, h).build());
    }
    void send(String action, String ip, int port) {
        ClientPacketDistributor.sendToServer(new AppEdit(menu.containerId, action, ip, port));
    }
    void send(String action, Fields fields) { send(action, fields.address(), fields.portNumber()); }

    /** What runs at a field's saved address, as {@link AppMenu#probe} coded it, or nothing. */
    static Component app(int code) {
        if (code == AppMenu.DEVICE) return Component.translatable("caac.transfer.device");
        return code == 0 ? Component.empty() : TransferText.service(AppMenu.service(code));
    }

    /** The mouse for labels, from the screen coordinates {@code extractLabels} gets. */
    CaacGui.Mouse mouse(int mouseX, int mouseY) { return new CaacGui.Mouse(mouseX, mouseY, leftPos, topPos); }
    /** The title, cut with "…" before it reaches Back, and the ":" of each "IP : port" pair. */
    void heading(GuiGraphicsExtractor g, CaacGui.Mouse mouse) {
        CaacGui.fitted(g, font, title, titleLabelX, titleLabelY, imageWidth - 48 - 4 - titleLabelX, CaacGui.TEXT, mouse);
        for (var colon : colons) g.text(font, Component.literal(":"), colon[0], colon[1], CaacGui.TEXT, false);
    }
    /** An application name right-aligned at {@code y}, cut with "…" when it would reach {@code left}. */
    void appName(GuiGraphicsExtractor g, Component name, int left, int y, CaacGui.Mouse mouse) {
        int width = Math.min(font.width(name), CaacGui.RIGHT - left);
        CaacGui.fitted(g, font, name, CaacGui.RIGHT - width, y, width, CaacGui.MUTED, mouse);
    }

    /**
     * What sits at the right of a field's label row at {@code y}: the application the saved endpoint reaches, or, when
     * its name stands for nothing now, why (in the lamp's orange). Hovering the address field shows what the name is.
     */
    void fieldState(GuiGraphicsExtractor g, Fields fields, int app, NameNote note, int left, int y, CaacGui.Mouse mouse) {
        if (!fields.showsSaved()) return;
        var said = TransferText.nameNote(fields.savedText(), note);
        if (said.isPresent() && !note.resolvedNow()) {
            int width = Math.min(font.width(said.get()), CaacGui.RIGHT - left);
            CaacGui.fitted(g, font, said.get(), CaacGui.RIGHT - width, y, width, CaacGui.LAMP_OFF_TEXT, mouse);
        } else {
            appName(g, app(app), left, y, mouse);
        }
        said.ifPresent(text -> fieldHover(g, fields, text, mouse));
    }
    /** Shows {@code text} while the mouse is over the address field of {@code fields}. */
    void fieldHover(GuiGraphicsExtractor g, Fields fields, Component text, CaacGui.Mouse mouse) {
        var box = fields.ip();
        CaacGui.hover(g, font, text, box.getX() - leftPos, box.getY() - topPos, box.getWidth(), box.getHeight(), mouse);
    }

    /** Wells, bars and graphs drawn on the panel, under the slots. */
    void decorate(GuiGraphicsExtractor g) {}

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        CaacGui.panel(g, leftPos, topPos, imageWidth, imageHeight);
        decorate(g);
        for (var slot : menu.slots) CaacGui.slot(g, leftPos + slot.x, topPos + slot.y);
    }

    /** A liquid sample shows its liquid and the droplet instead of the sample item. */
    @Override protected void renderSlotContents(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack,
                                                net.minecraft.world.inventory.Slot slot, String count) {
        if (!LiquidRender.sample(g, stack, slot.x, slot.y)) super.renderSlotContents(g, stack, slot, count);
    }
    @Override protected List<Component> getTooltipFromContainerItem(net.minecraft.world.item.ItemStack stack) {
        return com.asagistudio.caac.item.liquid.LiquidSample.liquid(stack).isPresent()
                ? LiquidRender.sampleTooltip(stack) : super.getTooltipFromContainerItem(stack);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return CaacGui.typing(getFocused(), event) || super.keyPressed(event);
    }
}
