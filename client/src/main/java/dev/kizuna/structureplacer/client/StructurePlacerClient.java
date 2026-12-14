package dev.kizuna.structureplacer.client;

import dev.kizuna.structureplacer.client.render.GhostRenderer;
import dev.kizuna.structureplacer.client.screen.ConfirmScreen;
import dev.kizuna.structureplacer.client.screen.SelectScreen;
import dev.kizuna.structureplacer.shared.BlueprintHooks;
import dev.kizuna.structureplacer.shared.SharedSettings;
import dev.kizuna.structureplacer.shared.net.CatalogPayload;
import dev.kizuna.structureplacer.shared.net.ProgressPayload;
import dev.kizuna.structureplacer.shared.net.SettingsPayload;
import dev.kizuna.structureplacer.shared.net.SurveyPayload;
import dev.kizuna.structureplacer.shared.net.TemplatePayload;
import java.util.Optional;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/**
 * 客户端入口：按键、HUD、虚影，蓝图右键的处理，以及服务端消息到了以后更新缓存和已打开的页面。
 * 物品和消息格式由两端共用的主入口登记。
 */
public final class StructurePlacerClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PlacerKeys.register();
        Hud.register();
        GhostRenderer.register();
        BlueprintHooks.install(new BlueprintActions());
        ClientTickEvents.END_CLIENT_TICK.register(StructurePlacerClient::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, minecraft) -> ClientConfig.reload());
        // 断线回调从网络线程来，换到客户端主线程再清。
        ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> minecraft.execute(() -> ClientState.clear()));
        registerReceivers();
    }

    private static void tick(Minecraft minecraft) {
        PlacerKeys.tick(minecraft);
        Preview.update(minecraft);
    }

    private static void registerReceivers() {
        ClientPlayNetworking.registerGlobalReceiver(CatalogPayload.TYPE,
                (payload, context) -> catalog(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(TemplatePayload.TYPE,
                (payload, context) -> template(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE,
                (payload, context) -> SharedSettings.set(payload.settings()));
        ClientPlayNetworking.registerGlobalReceiver(SurveyPayload.TYPE,
                (payload, context) -> survey(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(ProgressPayload.TYPE,
                (payload, context) -> ClientState.accept(payload));
    }

    private static void catalog(Minecraft minecraft, CatalogPayload payload) {
        ClientState.accept(payload);
        if (minecraft.gui.screen() instanceof SelectScreen select) {
            select.catalogArrived();
        }
    }

    private static void template(Minecraft minecraft, TemplatePayload payload) {
        ClientState.accept(payload.view());
        if (minecraft.gui.screen() instanceof SelectScreen select) {
            select.templateArrived(payload.view().id());
        }
    }

    /**
     * 预检结果：确认页开着就刷新它；背包、箱子这类容器页开着时不盖住，只提示玩家关掉再右键。
     * 其余情况（没开页面，或开着 Axiom 快速放置这类一直开着的页面）弹确认页，关掉后回到原来的页面。
     */
    private static void survey(Minecraft minecraft, SurveyPayload payload) {
        Screen screen = minecraft.gui.screen();
        if (screen instanceof ConfirmScreen confirm) {
            confirm.update(payload);
            return;
        }
        if (screen instanceof AbstractContainerScreen<?>) {
            minecraft.player.sendOverlayMessage(Component.translatable("structure_placer.hud.survey_ready"));
            return;
        }
        minecraft.gui.setScreen(new ConfirmScreen(payload, Optional.ofNullable(screen)));
    }
}
