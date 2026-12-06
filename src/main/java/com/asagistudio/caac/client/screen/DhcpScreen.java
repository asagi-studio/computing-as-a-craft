package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.HostName;
import com.asagistudio.caac.network.payload.DhcpNameEdit;
import com.asagistudio.caac.network.payload.DhcpScopeEdit;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Chooses which hosts of the router subnet the DHCP server leases (one checkbox per address, plus Select All), and
 * names them: clicking a row selects it, and the well below gives the selected address its {@code .local} name.
 */
final class DhcpScreen extends AbstractContainerScreen<DhcpMenu> {
    private static final int TEXT = CaacGui.TEXT;
    static final int HEIGHT = 234, LIST_Y = 52, LIST_BOTTOM = 172;
    /** The naming well, its name field with ".local" after it, and Set and Clear. */
    static final int WELL_TOP = 178, WELL_BOTTOM = 226, NAME_X = 11, NAME_Y = 193, SUFFIX_X = 118,
            SET_X = 148, CLEAR_X = 193, NAME_BUTTON_W = 44, NOTE_Y = 214;
    static final int ERROR = 0xffb3261e;
    private DhcpScopeList list;
    private EditBox name;
    private Button set, clear;
    private Ipv4Address selected;
    /** Why the last name was refused, shown on the note line until the name is edited. */
    private Component refusal;
    /** What the screen last put in the name field, so a name the server sends never overwrites what the player is typing. */
    private String shown = "";

    DhcpScreen(DhcpMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CaacGui.W, HEIGHT);
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
            .bounds(leftPos + imageWidth - 48, topPos + 3, 42, 14).build());
        menu.view().subnet().ifPresent(subnet -> {
            addRenderableWidget(new SelectAllBox(leftPos + 8, topPos + 31, font, Component.translatable("caac.dhcp.select_all"),
                    () -> menu.scope().offersAll(subnet), this::toggleAll));
            list = addRenderableWidget(new DhcpScopeList(leftPos + 8, topPos + LIST_Y, imageWidth - 16, LIST_BOTTOM - LIST_Y,
                    font, subnet, menu, this::toggle, () -> Optional.ofNullable(selected), this::select));
            name = new EditBox(font, leftPos + NAME_X, topPos + NAME_Y, CaacGui.IP_W, 16, Component.translatable("caac.dhcp.name"));
            name.setMaxLength(HostName.MAX_LABEL);
            name.setFilter(s -> s.matches("[A-Za-z0-9-]*"));
            name.setResponder(value -> refusal = null);
            addRenderableWidget(name);
            set = addRenderableWidget(Button.builder(Component.translatable("caac.set"), button -> rename(name.getValue()))
                    .bounds(leftPos + SET_X, topPos + NAME_Y - 1, NAME_BUTTON_W, 18).build());
            clear = addRenderableWidget(Button.builder(Component.translatable("caac.clear"), button -> rename(""))
                    .bounds(leftPos + CLEAR_X, topPos + NAME_Y - 1, NAME_BUTTON_W, 18).build());
            select(selected);
        });
        menu.onSynced(this::synced);
    }

    private void toggle(Ipv4Address address) { send(DhcpMenu.Edit.TOGGLE, address); }
    /** Checks every host, or clears them all when every host is already checked. */
    private void toggleAll() {
        var subnet = menu.view().subnet().orElseThrow();
        send(menu.scope().offersAll(subnet) ? DhcpMenu.Edit.OFFER_NONE : DhcpMenu.Edit.OFFER_ALL, menu.view().server());
    }
    private void send(DhcpMenu.Edit edit, Ipv4Address address) {
        if (menu.edit(edit, address)) ClientPacketDistributor.sendToServer(new DhcpScopeEdit(menu.containerId, edit, address.bits()));
    }

    /** Selects a row: the field below shows its name, ready to change. */
    private void select(Ipv4Address address) {
        selected = address;
        boolean any = address != null;
        show(any ? menu.names().label(address).orElse("") : "");
        name.setEditable(any);
        name.active = any;
        set.active = any;
        clear.active = any;
        refusal = null;
    }
    /**
     * The server has answered a name: the list now shows the names it holds. A refused name stays in the field with
     * the reason under it, so it can be changed; an accepted one shows as the server keeps it.
     */
    private void synced(Optional<DhcpMenu.Refused> refused) {
        if (refused.isPresent()) {
            if (answers(refused.get(), selected, name.getValue())) {
                var why = refused.get().refusal();
                refusal = Component.translatable("caac." + why.error(), why.args().toArray());
            }
        } else if (selected != null && name != null && name.getValue().equals(shown)) {
            show(menu.names().label(selected).orElse(""));
        }
    }
    /**
     * Whether a refusal still answers what the screen shows: the row it was sent for is selected, and the field still
     * holds the name sent. A refusal that arrives after the player moved on is not shown under another row or name.
     */
    static boolean answers(DhcpMenu.Refused refused, Ipv4Address selected, String field) {
        return refused.address().equals(selected) && HostName.fold(field).equals(HostName.fold(refused.typed()));
    }
    /**
     * Names the selected address, or clears its name, unless this side already sees why the name cannot be. The
     * list changes at once; the server then sends the names it holds ({@link #synced}).
     */
    private void rename(String typed) {
        if (selected == null) return;
        var refused = menu.rename(selected, typed);
        if (refused.isPresent()) {
            refusal = Component.translatable("caac." + refused.get().error(), refused.get().args().toArray());
            return;
        }
        ClientPacketDistributor.sendToServer(new DhcpNameEdit(menu.containerId, selected.bits(), typed));
        show(menu.names().label(selected).orElse(""));
        refusal = null;
    }
    private void show(String label) {
        name.setValue(label);
        shown = label;
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (list != null && list.isMouseOver(x, y)) return list.mouseScrolled(x, y, scrollX, scrollY);
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        CaacGui.panel(g, leftPos, topPos, imageWidth, imageHeight);
        if (list != null) {
            CaacGui.inset(g, list.getX(), list.getY(), list.getRight(), list.getBottom());
            CaacGui.well(g, leftPos + 7, topPos + WELL_TOP, leftPos + CaacGui.WELL_RIGHT, topPos + WELL_BOTTOM);
        }
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        var mouse = new CaacGui.Mouse(x, y, leftPos, topPos);
        CaacGui.fitted(g, font, title, titleLabelX, titleLabelY, imageWidth - 48 - 4 - titleLabelX, TEXT, mouse);
        var subnet = menu.view().subnet();
        if (subnet.isEmpty()) {
            int lineY = 30;
            for (var line : font.split(Component.translatable("caac.dhcp_no_router"), imageWidth - 16)) {
                g.text(font, line, 8, lineY, TEXT, false);
                lineY += font.lineHeight + 1;
            }
            return;
        }
        var lan = subnet.get();
        g.text(font, Component.translatable("caac.dhcp.subnet", lan.hostRange()), 8, 20, CaacGui.MUTED, false);
        var count = Component.translatable("caac.dhcp.count", Long.toString(menu.scope().offeredHosts(lan)), Long.toString(lan.hostCount()));
        g.text(font, count, imageWidth - 8 - font.width(count), 36, TEXT, false);
        var heading = selected == null ? Component.translatable("caac.dhcp.pick") : Component.translatable("caac.dhcp.name_of", selected.toString());
        CaacGui.fitted(g, font, heading, NAME_X, WELL_TOP + 4, CaacGui.RIGHT - NAME_X, TEXT, mouse);
        g.text(font, Component.literal("." + HostName.LOCAL), SUFFIX_X, NAME_Y + 4, TEXT, false);
        if (refusal != null) CaacGui.fitted(g, font, refusal, NAME_X, NOTE_Y, CaacGui.RIGHT - NAME_X, ERROR, mouse);
        else CaacGui.fitted(g, font, Component.translatable("caac.name.hint", Integer.toString(HostName.MAX_LABEL)), NAME_X, NOTE_Y,
                CaacGui.RIGHT - NAME_X, CaacGui.MUTED, mouse);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return CaacGui.typing(getFocused(), event) || super.keyPressed(event);
    }
}
