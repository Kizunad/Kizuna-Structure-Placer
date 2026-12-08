package dev.kizuna.structureplacer.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.PlacerIds;
import dev.kizuna.structureplacer.shared.PlacerKeyDefaults;
import dev.kizuna.structureplacer.shared.PlacerText;
import java.util.Optional;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Rotation;

/**
 * J 转向（Shift+J 反转）、H 换模式。归在控制设置的「结构放置器」分类下，可以改键。
 * 缺省键码在 {@link PlacerKeyDefaults}，那里写着避开了哪些键。
 */
final class PlacerKeys {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(PlacerIds.id("main"));
    static final KeyMapping ROTATE = new KeyMapping("key.structure_placer.rotate", InputConstants.Type.KEYSYM,
            PlacerKeyDefaults.ROTATE, CATEGORY);
    static final KeyMapping MODE = new KeyMapping("key.structure_placer.mode", InputConstants.Type.KEYSYM,
            PlacerKeyDefaults.MODE, CATEGORY);

    private PlacerKeys() {}

    static void register() {
        KeyMappingHelper.registerKeyMapping(ROTATE);
        KeyMappingHelper.registerKeyMapping(MODE);
    }

    static void tick(Minecraft minecraft) {
        Optional<HeldBlueprint> held = Optional.empty();
        if (minecraft.player != null) {
            held = HeldBlueprint.of(minecraft.player);
        }
        while (ROTATE.consumeClick()) {
            held.ifPresent(blueprint -> rotate(minecraft, blueprint));
        }
        while (MODE.consumeClick()) {
            held.ifPresent(blueprint -> switchMode(minecraft, blueprint));
        }
    }

    private static void rotate(Minecraft minecraft, HeldBlueprint held) {
        if (held.locked()) {
            // 锁定时朝向以锁定时为准，服务端也会忽略；提示先解除锁定。
            minecraft.player.sendOverlayMessage(Component.translatable("structure_placer.hud.locked_rotation"));
            return;
        }
        Rotation step = Rotation.CLOCKWISE_90;
        if (minecraft.hasShiftDown()) {
            step = Rotation.COUNTERCLOCKWISE_90;
        }
        Rotation next = held.data().rotation().getRotated(step);
        held.rotate(next);
        minecraft.player.sendOverlayMessage(PlacerText.rotation(next));
    }

    private static void switchMode(Minecraft minecraft, HeldBlueprint held) {
        MatchMode next = MatchMode.EXACT;
        if (held.data().mode() == MatchMode.EXACT) {
            next = MatchMode.STONE;
        }
        held.switchMode(next);
        minecraft.player.sendOverlayMessage(PlacerText.mode(next));
    }
}
