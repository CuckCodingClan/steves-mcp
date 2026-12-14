package dev.ccc.stevesmcp.mod.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;

/**
 * TEST-ONLY: puts a connected mock {@link ServerPlayer} into the server's player list, so that the tools'
 * {@code getPlayerList().getPlayerByName(name)} finds it.
 *
 * <p>Why not {@code GameTestHelper.makeMockServerPlayerInLevel()}: (1) it is deprecated for removal, (2) its profile
 * name is {@code test-mock-player}, which contains hyphens and is rejected by the tools' name check
 * ({@code [A-Za-z0-9_]{1,16}}), and (3) it cannot be given another name. {@code FakePlayerFactory} players are never
 * in the player list. So this does what vanilla does (and what NeoForge's own test framework does for its ticking mock
 * player): a {@link ServerPlayer} plus a {@link Connection} backed by a Netty {@link EmbeddedChannel}, registered with
 * {@code PlayerList.placeNewPlayer}. {@link #leave} removes it again ({@code PlayerList.remove}).
 *
 * <p>Side effects of the test player: world spawn chunks may load, and {@code remove} writes a playerdata file for a
 * random UUID into the (temporary) GameTest world.
 */
final class MockPlayers {

    private MockPlayers() {
    }

    /** Joins a player called {@code name} (letters, digits, underscore) and places it at the test-relative block. */
    static ServerPlayer join(GameTestHelper helper, String name, BlockPos rel) {
        var server = helper.getLevel().getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        var player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        // The constructor installs the connection as a handler, which gives it its channel; it absorbs all packets.
        new EmbeddedChannel(connection);
        // NeoForge 21.1: mark the connection as a mock so mod payloads (e.g. Curios sync) are accepted, not rejected
        // as "may not be sent to the client".
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        BlockPos abs = helper.absolutePos(rel);
        player.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);
        if (server.getPlayerList().getPlayerByName(name) != player) {
            leave(helper, player);
            throw new IllegalStateException("mock player " + name + " is not in the player list after placeNewPlayer");
        }
        return player;
    }

    static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }
}
