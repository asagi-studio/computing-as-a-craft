package com.asagistudio.caac.menu;

import com.asagistudio.caac.network.diagnostics.DeviceReport;
import com.asagistudio.caac.network.diagnostics.LanReport;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * A network tester report: either one LAN, found from a cable, or a device with a LAN report per cabled face.
 * It is a snapshot; button 0 asks the server for a fresh one.
 */
public final class DiagnosticsMenu extends AbstractContainerMenu {
    private final Optional<DeviceReport> device;
    private final Optional<LanReport> lan;
    private final BlockEntity target;
    private final Consumer<ServerPlayer> refresh;

    DiagnosticsMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, buf.readBoolean() ? Optional.of(DeviceReport.read(buf)) : Optional.empty(),
                buf.readBoolean() ? Optional.of(LanReport.read(buf)) : Optional.empty(), null, player -> {});
    }
    private DiagnosticsMenu(int id, Optional<DeviceReport> device, Optional<LanReport> lan, BlockEntity target,
                            Consumer<ServerPlayer> refresh) {
        super(DeviceMenu.DIAGNOSTICS.get(), id);
        this.device = device;
        this.lan = lan;
        this.target = target;
        this.refresh = refresh;
    }

    /** Shows a report about {@code target}, which must stay within reach. {@code refresh} reopens with a new report. */
    public static OptionalInt open(ServerPlayer player, BlockEntity target, Component title,
                                   Optional<DeviceReport> device, Optional<LanReport> lan, Consumer<ServerPlayer> refresh) {
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new DiagnosticsMenu(id, device, lan, target, refresh), title), buf -> {
            buf.writeBoolean(device.isPresent());
            device.ifPresent(report -> DeviceReport.write(buf, report));
            buf.writeBoolean(lan.isPresent());
            lan.ifPresent(report -> LanReport.write(buf, report));
        });
    }

    /** Present when the tester was used on a device. */
    public Optional<DeviceReport> device() { return device; }
    /** Present when the tester was used on a cable. */
    public Optional<LanReport> lan() { return lan; }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (button != 0 || !(player instanceof ServerPlayer server) || !stillValid(player)) return false;
        refresh.accept(server);
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int slotIndex) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) { return target == null || Container.stillValidBlockEntity(target, player); }
}
