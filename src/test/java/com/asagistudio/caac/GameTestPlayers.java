package com.asagistudio.caac;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

public final class GameTestPlayers {
    public static ServerPlayer player(GameTestHelper test) {
        var level = test.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "caac-test");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
        // Exercise the server menu lifecycle without logging a client into the test world.
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player, cookie) {
            @Override public boolean hasChannel(net.minecraft.resources.Identifier id) { return true; }
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {
                // This test observes server menus directly; there is no receiving client.
            }
        };
        return player;
    }
}
