package dev.kizuna.structureplacer.client;

import dev.kizuna.structureplacer.client.screen.ProgressScreen;
import dev.kizuna.structureplacer.client.screen.SelectScreen;
import dev.kizuna.structureplacer.shared.Blueprint;
import dev.kizuna.structureplacer.shared.BlueprintHooks;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import dev.kizuna.structureplacer.shared.net.SurveyRequestPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;

/**
 * 蓝图右键：Shift+右键开选择页；放置中开进度页；否则按当前预览的锚点向服务端要预检，结果到了弹确认页。
 * 对着近处方块（useOn）和对着空中或远处（use）走同一条路，锚点都取预览算出的那一格。
 */
final class BlueprintActions implements BlueprintHooks.Handler {
    /** 按住右键时原版每 4 tick 触发一次；10 tick 内只认第一次，和服务端预检限频一致。 */
    private static final int REPEAT_TICKS = 10;
    private static final boolean NEARBY_BY_DEFAULT = true;

    /** 上次右键时的游戏时间；还没按过时比任何时刻都早得多。 */
    private long lastUse = Long.MIN_VALUE;

    @Override
    public void use(Player player, InteractionHand hand) {
        act();
    }

    @Override
    public void useOn(UseOnContext context) {
        act();
    }

    /**
     * 距上次右键不到 REPEAT_TICKS 才算连按。不写成 now - lastUse：初值 Long.MIN_VALUE 会让减法溢出成负数，
     * 每次都被当成连按；换了世界游戏时间会变小，比上次还早的也不算连按。
     */
    private static boolean repeated(long now, long lastUse) {
        return now >= lastUse && now < lastUse + REPEAT_TICKS;
    }

    private void act() {
        Minecraft minecraft = Minecraft.getInstance();
        long now = minecraft.level.getGameTime();
        if (repeated(now, lastUse)) {
            return;
        }
        lastUse = now;
        if (minecraft.player.isShiftKeyDown()) {
            HeldBlueprint.of(minecraft.player).ifPresent(held -> minecraft.gui.setScreen(new SelectScreen(held)));
            return;
        }
        if (ClientState.progress().isPresent()) {
            minecraft.gui.setScreen(new ProgressScreen());
            return;
        }
        Preview.Frame frame = Preview.current();
        if (frame.state() != Preview.State.READY) {
            minecraft.player.sendOverlayMessage(Hud.stateHint(frame.state()));
            return;
        }
        Blueprint data = frame.held().orElseThrow().data();
        PlacementRequest request = new PlacementRequest(data.template().orElseThrow(),
                frame.placement().orElseThrow().anchor(), data.rotation(), data.mode(), NEARBY_BY_DEFAULT);
        ClientPlayNetworking.send(new SurveyRequestPayload(request));
        minecraft.player.sendOverlayMessage(Component.translatable("structure_placer.hud.surveying"));
    }
}
