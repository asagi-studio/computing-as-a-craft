package com.asagistudio.caac;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.block.computer.pc.StorageGameTest;
import com.asagistudio.caac.block.router.BasicRoutingAcceptance;
import com.asagistudio.caac.block.router.RouterGameTest;
import com.asagistudio.caac.block.terminal.RoutedStorageAcceptance;
import com.asagistudio.caac.item.tool.TroubleshootingAcceptance;
import com.asagistudio.caac.network.dhcp.DhcpGameTest;
import com.asagistudio.caac.network.diagnostics.DiagnosticsGameTest;
import com.asagistudio.caac.network.routing.RoutingGameTest;
import com.asagistudio.caac.block.generator.PowerAcceptance;
import com.asagistudio.caac.power.PowerGameTest;
import com.asagistudio.caac.block.transport.NamingAcceptance;
import com.asagistudio.caac.block.transport.NamingGameTest;
import com.asagistudio.caac.block.transport.LoadBalancerGameTest;
import com.asagistudio.caac.block.transport.LoadBalancerAcceptance;
import com.asagistudio.caac.block.transport.QueueGameTest;
import com.asagistudio.caac.block.transport.TransportAcceptance;
import com.asagistudio.caac.block.transport.TransportGameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = CaaC.MOD_ID)
public final class TestFunctions {
    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> {
            registry.register(Identifier.fromNamespaceAndPath("caac", "terminal_storage"), StorageGameTest::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "router_lans"), RouterGameTest::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "routed_storage_workflow"), RoutedStorageAcceptance::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "dhcp_leases"), DhcpGameTest::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "network_diagnostics"), DiagnosticsGameTest::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "troubleshooting_workflow"), TroubleshootingAcceptance::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "basic_routing"), RoutingGameTest::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "basic_routing_workflow"), BasicRoutingAcceptance::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_enough"), PowerGameTest::enough);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_shortage"), PowerGameTest::shortage);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_ride_out"), PowerGameTest::rideOut);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_restart"), PowerGameTest::restart);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_two_lans"), PowerGameTest::twoLans);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_fiber"), PowerGameTest::fiber);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_uneven_load"), PowerGameTest::unevenLoad);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_conflict_first"), PowerGameTest::conflictFirst);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_importer"), TransportGameTest::importerToStorage);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_stays"), TransportGameTest::staysWithSender);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_exporter"), TransportGameTest::transporterToExporter);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_generator"), TransportGameTest::transporterToGenerator);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_stopped"), TransportGameTest::transporterStopped);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_overflow"), TransportGameTest::exporterOverflow);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_no_power"), TransportGameTest::noPower);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_importer_generator"), TransportGameTest::importerToGenerator);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_cable_cut"), TransportGameTest::exporterCableCut);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_idle_quiet"), TransportGameTest::idlePlatesStayQuiet);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_cable_sides"), TransportGameTest::cablesReachSmallDevices);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_cable_sides_load"), TransportGameTest::cableSidesAfterLoading);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_cable_sides_mirror"), TransportGameTest::cableSidesMirrorAndRotate);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_old_buffer"), TransportGameTest::oldBufferLoads);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_filter_swap"), TransportGameTest::filterSwapWhileRunning);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_filter_all"), TransportGameTest::sendEverything);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_filter_old_save"), TransportGameTest::oldFilterLoads);
            registry.register(Identifier.fromNamespaceAndPath("caac", "queue_pipeline"), QueueGameTest::pipeline);
            registry.register(Identifier.fromNamespaceAndPath("caac", "queue_destination_full"), QueueGameTest::destinationFull);
            registry.register(Identifier.fromNamespaceAndPath("caac", "queue_full"), QueueGameTest::queueFull);
            registry.register(Identifier.fromNamespaceAndPath("caac", "queue_second_consumer"), QueueGameTest::secondConsumer);
            registry.register(Identifier.fromNamespaceAndPath("caac", "queue_break_drops"), QueueGameTest::breakDrops);
            registry.register(Identifier.fromNamespaceAndPath("caac", "queue_exporter_full"), QueueGameTest::exporterFullWaits);
            registry.register(Identifier.fromNamespaceAndPath("caac", "transport_workflow"), TransportAcceptance::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_last_router_stops"), PowerGameTest::lastRouterStops);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_loaded_lit"), PowerGameTest::loadedLit);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_invalid_host_first"), PowerGameTest::invalidHostFirst);
            registry.register(Identifier.fromNamespaceAndPath("caac", "power_workflow"), PowerAcceptance::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "naming_importer"), NamingGameTest::importerFollowsName);
            registry.register(Identifier.fromNamespaceAndPath("caac", "naming_pipeline"), NamingGameTest::pipelineByName);
            registry.register(Identifier.fromNamespaceAndPath("caac", "naming_no_dhcp"), NamingGameTest::noDhcpServer);
            registry.register(Identifier.fromNamespaceAndPath("caac", "naming_two_dhcp"), NamingGameTest::twoDhcpServers);
            registry.register(Identifier.fromNamespaceAndPath("caac", "naming_other_lan"), NamingGameTest::otherLanName);
            registry.register(Identifier.fromNamespaceAndPath("caac", "naming_workflow"), NamingAcceptance::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "naming_screen_sync"), NamingGameTest::screensFollowTheServer);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_consumer_shares"), LoadBalancerGameTest::consumerSharesOut);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_all_full"), LoadBalancerGameTest::allFullConsumerWaits);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_senders_keep"), LoadBalancerGameTest::sendersKeepItems);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_break"), LoadBalancerGameTest::breakDropsNothing);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_take_in_turn"), LoadBalancerGameTest::transporterTakesInTurn);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_nested_full"), LoadBalancerGameTest::nestedAllFullSkipped);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_mixed_rows"), LoadBalancerGameTest::mixedRows);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_loop"), LoadBalancerGameTest::loopShown);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_by_name"), LoadBalancerGameTest::rowsByName);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_past_routers"), LoadBalancerGameTest::rowsPastRouters);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_configure"), LoadBalancerGameTest::configureOpensRow);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_workflow"), LoadBalancerAcceptance::run);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_loop_behind_sound_row"), LoadBalancerGameTest::loopBehindASoundRow);
            registry.register(Identifier.fromNamespaceAndPath("caac", "balancer_short_way_after_too_deep"), LoadBalancerGameTest::shortWayAfterTooDeep);
        });
    }
}
