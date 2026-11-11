package dev.kizuna.structureplacer.server;

import dev.kizuna.structureplacer.server.catalog.LoadedTemplate;
import dev.kizuna.structureplacer.server.catalog.TemplateCatalog;
import dev.kizuna.structureplacer.server.job.JobManager;
import dev.kizuna.structureplacer.server.job.SurveyBuilder;
import dev.kizuna.structureplacer.shared.Blueprint;
import dev.kizuna.structureplacer.shared.PlacerItems;
import dev.kizuna.structureplacer.shared.PlacerText;
import dev.kizuna.structureplacer.shared.net.AnchorAction;
import dev.kizuna.structureplacer.shared.net.BlueprintUpdatePayload;
import dev.kizuna.structureplacer.shared.net.CancelPayload;
import dev.kizuna.structureplacer.shared.net.CatalogPayload;
import dev.kizuna.structureplacer.shared.net.CatalogRequestPayload;
import dev.kizuna.structureplacer.shared.net.SettingsPayload;
import dev.kizuna.structureplacer.shared.net.StartPayload;
import dev.kizuna.structureplacer.shared.net.SurveyRequestPayload;
import dev.kizuna.structureplacer.shared.net.TemplatePayload;
import dev.kizuna.structureplacer.shared.net.TemplateRequestPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** 服务端收包。Fabric 在服务端主线程上调用这些处理器，可以直接读写世界和背包。 */
public final class PlacerNetworking {
    /** 预检限频：每个玩家每 10 tick 最多一次。 */
    private static final int SURVEY_INTERVAL = 10;
    private static final Map<UUID, Long> LAST_SURVEY = new HashMap<>();

    private PlacerNetworking() {}

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(CatalogRequestPayload.TYPE,
                (payload, context) -> catalog(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(TemplateRequestPayload.TYPE,
                (payload, context) -> template(context.player(), payload.id()));
        ServerPlayNetworking.registerGlobalReceiver(BlueprintUpdatePayload.TYPE,
                (payload, context) -> update(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(SurveyRequestPayload.TYPE,
                (payload, context) -> survey(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(StartPayload.TYPE,
                (payload, context) -> start(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(CancelPayload.TYPE,
                (payload, context) -> JobManager.cancel(context.player()));
    }

    public static void sendSettings(ServerPlayer player) {
        ServerPlayNetworking.send(player, new SettingsPayload(PlacerConfig.current().shared()));
    }

    public static void forget(ServerPlayer player) {
        LAST_SURVEY.remove(player.getUUID());
    }

    private static void catalog(ServerPlayer player, CatalogRequestPayload payload) {
        var entries = TemplateCatalog.list(player.level().getServer(), payload.filter());
        ServerPlayNetworking.send(player, new CatalogPayload(payload.filter(), entries));
    }

    private static void template(ServerPlayer player, Identifier id) {
        // 超过方块上限的结构不发内容，客户端显示「太大」；放置请求也会被同一条上限拒绝。
        Optional<LoadedTemplate> template = TemplateCatalog.load(player.level().getServer(), id);
        int limit = PlacerConfig.current().maxTemplateBlocks();
        template.filter(loaded -> loaded.view().blockCount() <= limit)
                .ifPresent(loaded -> ServerPlayNetworking.send(player, new TemplatePayload(loaded.view())));
    }

    private static void update(ServerPlayer player, BlueprintUpdatePayload payload) {
        Optional<InteractionHand> hand = heldBlueprint(player);
        if (hand.isEmpty()) {
            return;
        }
        ItemStack stack = player.getItemInHand(hand.get());
        Blueprint next = updated(player.level().getServer(), PlacerItems.blueprint(stack), payload);
        stack.set(PlacerItems.BLUEPRINT_DATA, next);
    }

    private static Blueprint updated(MinecraftServer server, Blueprint data, BlueprintUpdatePayload payload) {
        // 锁定时朝向以锁定时的为准；换了结构或者解除锁定以后才认新的朝向。
        Blueprint chosen = chosen(server, data, payload.template()).withMode(payload.mode());
        if (payload.anchor() == AnchorAction.UNLOCK) {
            return chosen.unlocked().withRotation(payload.rotation());
        }
        if (chosen.anchor().isPresent()) {
            return chosen;
        }
        return chosen.withRotation(payload.rotation());
    }

    private static Blueprint chosen(MinecraftServer server, Blueprint data, Optional<Identifier> template) {
        if (template.isEmpty() || template.equals(data.template())) {
            return data;
        }
        if (server.getStructureManager().get(template.get()).isEmpty()) {
            return data;
        }
        return data.withTemplate(template.get());
    }

    private static Optional<InteractionHand> heldBlueprint(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (PlacerItems.isBlueprint(player.getItemInHand(hand))) {
                return Optional.of(hand);
            }
        }
        return Optional.empty();
    }

    private static void survey(ServerPlayer player, SurveyRequestPayload payload) {
        long now = player.level().getServer().getTickCount();
        Long last = LAST_SURVEY.get(player.getUUID());
        if (last != null && now - last < SURVEY_INTERVAL) {
            return;
        }
        LAST_SURVEY.put(player.getUUID(), now);
        switch (RequestCheck.check(player, payload.request(), RequestCheck.Origin.BLUEPRINT)) {
            case RequestCheck.Valid valid -> ServerPlayNetworking.send(player,
                    SurveyBuilder.build(player, valid.request(), valid.template()));
            case RequestCheck.Invalid invalid -> tell(player, invalid.reason());
        }
    }

    private static void start(ServerPlayer player, StartPayload payload) {
        switch (RequestCheck.check(player, payload.request(), RequestCheck.Origin.BLUEPRINT)) {
            case RequestCheck.Valid valid -> JobManager.start(player, valid.request(), valid.template(), valid.hand())
                    .ifPresent(reason -> tell(player, reason));
            case RequestCheck.Invalid invalid -> tell(player, invalid.reason());
        }
    }

    private static void tell(ServerPlayer player, Component message) {
        player.sendSystemMessage(PlacerText.prefixed(message));
    }
}
