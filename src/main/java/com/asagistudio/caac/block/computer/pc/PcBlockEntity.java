package com.asagistudio.caac.block.computer.pc;

import com.asagistudio.caac.block.*;
import com.asagistudio.caac.item.application.ApplicationCard;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.dhcp.DhcpHost;
import com.asagistudio.caac.network.dhcp.DhcpScope;
import com.asagistudio.caac.network.naming.HostName;
import com.asagistudio.caac.network.naming.NameTable;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.application.CraftMq;
import com.asagistudio.caac.application.DataTransporter;
import com.asagistudio.caac.application.QueueConsumer;
import com.asagistudio.caac.application.LoadBalancer;
import com.asagistudio.caac.network.balance.BalancedTransfer;
import com.asagistudio.caac.network.balance.Balancer;
import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.asagistudio.caac.network.transfer.DataReceiver;
import net.minecraft.world.item.ItemStack;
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
    /** Each port's DHCP names, kept like the scope when the card is out. */
    private final NameTable[] dhcpNames;
    /** Each port's Simple Data Transporter, CraftMQ and Consumer, kept like the storage when the card is out. */
    private final DataTransporter[] transporters;
    private final CraftMq[] queues;
    private final QueueConsumer[] consumers;
    /** Each port's Simple Load Balancer: its destinations stay when the card is out. */
    private final LoadBalancer[] balancers;
    /** Each port's Simple Liquid Storage: kept when the card is out, lost when the PC breaks (liquid cannot drop). */
    private final com.asagistudio.caac.application.LiquidStorage[] liquids;

    public PcBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.PC_ENTITY.get(), pos, state);
        int slots = state.is(ModBlocks.HIGH_SPEC_PC.get()) ? 3 : 1;
        card = inventory(slots);
        volumes = new SimpleContainer[slots];
        for (int port = 0; port < slots; port++) volumes[port] = inventory(54);
        dhcpScopes = new DhcpScope[slots];
        Arrays.fill(dhcpScopes, DhcpScope.ALL);
        dhcpNames = new NameTable[slots];
        Arrays.fill(dhcpNames, NameTable.EMPTY);
        transporters = new DataTransporter[slots];
        queues = new CraftMq[slots];
        consumers = new QueueConsumer[slots];
        balancers = new LoadBalancer[slots];
        liquids = new com.asagistudio.caac.application.LiquidStorage[slots];
        for (int port = 0; port < slots; port++) {
            transporters[port] = new DataTransporter(this::setChanged);
            queues[port] = new CraftMq(this::setChanged);
            consumers[port] = new QueueConsumer(this::setChanged);
            balancers[port] = new LoadBalancer(this::setChanged);
            liquids[port] = new com.asagistudio.caac.application.LiquidStorage(this::setChanged);
        }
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
    public DataTransporter transporter(int port) { return transporters[port]; }
    public CraftMq queue(int port) { return queues[port]; }
    public QueueConsumer consumer(int port) { return consumers[port]; }
    public LoadBalancer loadBalancer(int port) { return balancers[port]; }
    public com.asagistudio.caac.application.LiquidStorage liquids(int port) { return liquids[port]; }
    @Override public Optional<Balancer> balancer(int port) {
        return service(port).orElse(null) == Service.BALANCER ? Optional.of(balancers[port]) : Optional.empty();
    }

    /** A Simple Storage takes items while a slot has room, a Simple Liquid Storage liquid; a Simple CraftMQ both while its topic has. */
    @Override public Optional<DataReceiver> receiver(int port) {
        return switch (service(port).orElse(null)) {
            case STORAGE -> Optional.of(new DataReceiver() {
                @Override public boolean hasRoom(ItemStack item) { return volumes[port].canAddItem(item); }
                // Items only: liquid sent here stays with the sender ("takes no liquid").
                @Override public void receive(ItemStack item) { volumes[port].addItem(item); }
            });
            case CRAFTMQ -> Optional.of(queues[port].receiver);
            case LIQUID_STORAGE -> Optional.of(liquids[port].receiver);
            // A Simple Load Balancer holds nothing: what it takes goes straight on to one of its destinations.
            case BALANCER -> Optional.of(BalancedTransfer.receiver(this, port, balancers[port]));
            case null, default -> Optional.empty();
        };
    }

    /** While it has power, the PC runs the applications on its cards that move items. */
    @Override public void serverTick() {
        super.serverTick();
        boolean powered = getBlockState().getValue(NetworkDeviceBlock.LIT);
        for (int port = 0; port < servicePorts(); port++) {
            switch (service(port).orElse(null)) {
                case TRANSPORTER -> transporters[port].tick(this, powered);
                case CONSUMER -> consumers[port].tick(this, port, powered);
                case CRAFTMQ -> queues[port].tick(level.getGameTime());
                case null, default -> {}
            }
        }
    }

    /** Kept per application port like storage volumes, so removing the DHCP card keeps the scope. */
    @Override public DhcpScope dhcpScope(int port) { return dhcpScopes[port]; }
    @Override public void setDhcpScope(int port, DhcpScope scope) {
        dhcpScopes[port] = scope;
        setChanged();
    }

    @Override public NameTable dhcpNames(int port) { return dhcpNames[port]; }
    @Override public void setDhcpNames(int port, NameTable names) {
        dhcpNames[port] = names;
        setChanged();
    }

    /** One saved name: an address and its label. */
    private record SavedName(int ip, String label) {}
    private static final Codec<SavedName> NAME_CODEC = RecordCodecBuilder.create(name -> name.group(
            Codec.INT.fieldOf("ip").forGetter(SavedName::ip),
            Codec.STRING.fieldOf("name").forGetter(SavedName::label)).apply(name, SavedName::new));
    private static String namesKey(int port) { return "dhcp_names_" + port; }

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
            if (!dhcpNames[port].labels().isEmpty()) {
                var names = out.list(namesKey(port), NAME_CODEC);
                dhcpNames[port].labels().forEach((ip, label) -> names.add(new SavedName(ip.bits(), label)));
            }
            if (!transporters[port].blank()) transporters[port].save(out.child("transporter_" + port));
            if (!queues[port].topic().isEmpty()) queues[port].save(out.child("craftmq_" + port));
            if (!consumers[port].blank()) consumers[port].save(out.child("consumer_" + port));
            if (!balancers[port].blank()) balancers[port].save(out.child("balancer_" + port));
            if (!liquids[port].isEmpty()) liquids[port].save(out.child("liquid_storage_" + port));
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
            dhcpNames[port] = loadNames(in, namesKey(port));
            transporters[port].load(in.childOrEmpty("transporter_" + port));
            queues[port].load(in.childOrEmpty("craftmq_" + port));
            consumers[port].load(in.childOrEmpty("consumer_" + port));
            balancers[port].load(in.childOrEmpty("balancer_" + port));
            liquids[port].load(in.childOrEmpty("liquid_storage_" + port));
        }
    }
    /** Names that break the rules, or beyond the most a table holds, are left out. */
    private static NameTable loadNames(ValueInput in, String key) {
        var labels = new HashMap<Ipv4Address, String>();
        for (var saved : in.listOrEmpty(key, NAME_CODEC).stream().toList()) {
            if (labels.size() == NameTable.MAX_NAMES) break;
            if (HostName.problem(saved.label()).isEmpty() && !labels.containsValue(saved.label()))
                labels.put(new Ipv4Address(saved.ip()), saved.label());
        }
        return new NameTable(labels);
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
        for (var queue : queues) queue.drop(level, pos);
    }
}
