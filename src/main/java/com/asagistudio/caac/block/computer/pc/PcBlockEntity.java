package com.asagistudio.caac.block.computer.pc;

import com.asagistudio.caac.block.*;
import com.asagistudio.caac.item.application.ApplicationCard;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.dhcp.DhcpHost;
import com.asagistudio.caac.network.dhcp.DhcpScope;
import com.asagistudio.caac.power.PowerSettings;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

public final class PcBlockEntity extends NetworkDeviceEntity implements ServiceHost, DhcpHost {
    private final SimpleContainer card;
    private final SimpleContainer[] volumes;
    private final DhcpScope[] dhcpScopes;

    public PcBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.PC_ENTITY.get(), pos, state);
        int slots = state.is(ModBlocks.HIGH_SPEC_PC.get()) ? 3 : 1;
        card = inventory(slots);
        volumes = new SimpleContainer[slots];
        for (int port = 0; port < slots; port++) volumes[port] = inventory(54);
        dhcpScopes = new DhcpScope[slots];
        Arrays.fill(dhcpScopes, DhcpScope.ALL);
    }

    private static String dhcpKey(int port) { return "dhcp_scope_" + port; }
    private static String volumeKey(int port) {
        return port == 0 ? "storage" : "storage_" + port;
    }
    private SimpleContainer inventory(int size) {
        return new SimpleContainer(size) {
            @Override public void setChanged() { PcBlockEntity.this.setChanged(); }
        };
    }
    @Override public Optional<Container> applicationCards() { return Optional.of(card); }
    @Override public int powerUse() {
        return getBlockState().is(ModBlocks.HIGH_SPEC_PC.get()) ? PowerSettings.HIGH_SPEC_PC_USE : PowerSettings.PC_USE;
    }
    public Container card() { return card; }
    public Container storage(int port) { return volumes[port]; }
    @Override public int servicePorts() { return card.getContainerSize(); }
    /** The application card in a slot decides what that port runs. */
    @Override public Optional<Service> service(int port) {
        if (port < 0 || port >= card.getContainerSize()) return Optional.empty();
        return card.getItem(port).getItem() instanceof ApplicationCard application
                ? Optional.of(application.service()) : Optional.empty();
    }
    /** Kept per application port like storage volumes, so removing the DHCP card keeps the scope. */
    @Override public DhcpScope dhcpScope(int port) { return dhcpScopes[port]; }
    @Override public void setDhcpScope(int port, DhcpScope scope) {
        dhcpScopes[port] = scope;
        setChanged();
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        ContainerHelper.saveAllItems(out.child("card"), card.getItems());
        for (int port = 0; port < volumes.length; port++) {
            ContainerHelper.saveAllItems(out.child(volumeKey(port)), volumes[port].getItems());
            if (!dhcpScopes[port].equals(DhcpScope.ALL)) {
                var scope = out.child(dhcpKey(port));
                scope.putBoolean("offer_by_default", dhcpScopes[port].offerByDefault());
                scope.putIntArray("exceptions", dhcpScopes[port].exceptions().stream().mapToInt(Ipv4Address::bits).toArray());
            }
        }
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        card.getItems().clear();
        ContainerHelper.loadAllItems(in.childOrEmpty("card"), card.getItems());
        for (int port = 0; port < volumes.length; port++) {
            volumes[port].getItems().clear();
            ContainerHelper.loadAllItems(in.childOrEmpty(volumeKey(port)), volumes[port].getItems());
            dhcpScopes[port] = in.child(dhcpKey(port)).map(PcBlockEntity::loadScope).orElse(DhcpScope.ALL);
        }
    }
    private static DhcpScope loadScope(ValueInput scope) {
        var exceptions = new HashSet<Ipv4Address>();
        for (int bits : scope.getIntArray("exceptions").orElse(new int[0])) {
            if (exceptions.size() == DhcpScope.MAX_EXCEPTIONS) break;
            exceptions.add(new Ipv4Address(bits));
        }
        return new DhcpScope(scope.getBooleanOr("offer_by_default", true), exceptions);
    }
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        Containers.dropContents(level, pos, card);
        for (var volume : volumes) Containers.dropContents(level, pos, volume);
    }
}
