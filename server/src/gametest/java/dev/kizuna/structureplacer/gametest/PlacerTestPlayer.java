package dev.kizuna.structureplacer.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * 真实玩家、真实玩家列表和网络处理器，只把套接字换成内存连接（照 Gear 的 GearTestPlayer）。
 * 放置任务每 tick 按 UUID 从玩家列表找人，所以测试玩家必须正式登录。
 */
final class PlacerTestPlayer implements AutoCloseable {
    private static final int NAME_ID_LENGTH = 8;
    final ServerPlayer player;
    private final MemoryConnection connection = new MemoryConnection();
    private boolean closed;

    PlacerTestPlayer(GameTestHelper context) {
        var level = context.getLevel();
        UUID id = UUID.randomUUID();
        var profile = new GameProfile(id, "placer_" + id.toString().substring(0, NAME_ID_LENGTH));
        player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        var cookie = CommonListenerCookie.createInitial(profile, false /* transferred */);
        new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie);
        var server = level.getServer();
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
    }

    /** 站到测试场地里的某一格上，面朝北。 */
    void standAt(GameTestHelper context, BlockPos relative) {
        Vec3 feet = Vec3.atBottomCenterOf(context.absolutePos(relative));
        player.teleportTo(feet.x, feet.y, feet.z);
    }

    /** 下线：走原版断开流程，触发 DISCONNECT 事件。 */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        connection.disconnect(Component.literal("结构放置验收结束"));
        connection.handleDisconnection();
        connection.channel.finishAndReleaseAll();
    }

    private static final class MemoryConnection extends Connection {
        private final EmbeddedChannel channel;

        private MemoryConnection() {
            super(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(this);
        }

        @Override
        public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
            // 不交给真实客户端，但保留发送完成回调，包括关闭连接的通知。
            if (listener != null) {
                try {
                    listener.operationComplete(channel.newSucceededFuture());
                } catch (Exception failure) {
                    throw new IllegalStateException("测试连接回调失败", failure);
                }
            }
        }
    }
}
