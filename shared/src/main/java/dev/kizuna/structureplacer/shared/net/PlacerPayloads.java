package dev.kizuna.structureplacer.shared.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

/** 两端都要登记同一套消息类型；收发处理分别在服务端和客户端入口里注册。 */
public final class PlacerPayloads {
    private PlacerPayloads() {}

    public static void register() {
        var toServer = PayloadTypeRegistry.serverboundPlay();
        toServer.register(CatalogRequestPayload.TYPE, CatalogRequestPayload.CODEC);
        toServer.register(TemplateRequestPayload.TYPE, TemplateRequestPayload.CODEC);
        toServer.register(BlueprintUpdatePayload.TYPE, BlueprintUpdatePayload.CODEC);
        toServer.register(SurveyRequestPayload.TYPE, SurveyRequestPayload.CODEC);
        toServer.register(StartPayload.TYPE, StartPayload.CODEC);
        toServer.register(CancelPayload.TYPE, CancelPayload.CODEC);
        var toClient = PayloadTypeRegistry.clientboundPlay();
        toClient.register(CatalogPayload.TYPE, CatalogPayload.CODEC);
        toClient.register(TemplatePayload.TYPE, TemplatePayload.CODEC);
        toClient.register(SettingsPayload.TYPE, SettingsPayload.CODEC);
        toClient.register(SurveyPayload.TYPE, SurveyPayload.CODEC);
        toClient.register(ProgressPayload.TYPE, ProgressPayload.CODEC);
    }
}
