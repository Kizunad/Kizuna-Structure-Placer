package dev.kizuna.structureplacer.server;

import dev.kizuna.structureplacer.server.job.JobManager;
import dev.kizuna.structureplacer.shared.PlacerItems;
import dev.kizuna.structureplacer.shared.net.PlacerPayloads;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;

/** 服务端入口：登记物品和消息，读配置，挂上 tick、命令和进出服事件。 */
public final class StructurePlacerServer implements ModInitializer {
    @Override
    public void onInitialize() {
        PlacerItems.register();
        PlacerPayloads.register();
        PlacerNetworking.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> PlacerConfig.reload());
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> reloaded(server));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> JobManager.clear());
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> PlacerNetworking.sendSettings(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            JobManager.disconnect(handler.player);
            PlacerNetworking.forget(handler.player);
        });
        ServerTickEvents.END_SERVER_TICK.register(JobManager::tick);
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registries, environment) -> PlacerCommands.register(dispatcher));
    }

    private static void reloaded(MinecraftServer server) {
        // /reload 重读配置，再把两端共用的那几项同步给所有在线玩家。
        PlacerConfig.reload();
        server.getPlayerList().getPlayers().forEach(PlacerNetworking::sendSettings);
    }
}
