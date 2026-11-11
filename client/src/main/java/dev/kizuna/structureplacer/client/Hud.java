package dev.kizuna.structureplacer.client;

import dev.kizuna.structureplacer.shared.Blueprint;
import dev.kizuna.structureplacer.shared.PlacerIds;
import dev.kizuna.structureplacer.shared.PlacerText;
import dev.kizuna.structureplacer.shared.TemplateView;
import dev.kizuna.structureplacer.shared.net.ProgressPayload;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/**
 * 拿着蓝图时屏幕上方正中的两行：第一行是结构、尺寸、朝向和模式，第二行是操作提示或放置进度。
 * 底板是原版聊天栏那种深色半透明，不带主题边框。
 */
final class Hud implements HudElement {
    private static final Identifier ID = PlacerIds.id("hud");
    private static final int TOP = 4;
    private static final int LINE_HEIGHT = 11;
    private static final int PADDING = 2;
    private static final int BACKDROP = 0x90000000;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int HINT = 0xFFC8C8C8;
    private static final String SEPARATOR = " · ";

    static void register() {
        HudElementRegistry.addLast(ID, new Hud());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        Preview.Frame frame = Preview.current();
        if (frame.held().isEmpty() || minecraft.gui.hud.isHidden()) {
            return;
        }
        line(graphics, title(frame.held().get().data()), TOP, TEXT);
        line(graphics, detail(frame), TOP + LINE_HEIGHT, HINT);
    }

    /** 右键时没法预览，用动作栏说明原因。 */
    static Component stateHint(Preview.State state) {
        return switch (state) {
            case NONE, EMPTY -> Component.translatable("structure_placer.hud.choose");
            case LOADING -> Component.translatable("structure_placer.hud.loading");
            case NO_TARGET -> Component.translatable("structure_placer.hud.aim");
            case ELSEWHERE -> Component.translatable("structure_placer.hud.elsewhere");
            case READY -> Component.empty();
        };
    }

    private static Component title(Blueprint data) {
        if (data.template().isEmpty()) {
            return Component.translatable("structure_placer.hud.empty");
        }
        Identifier id = data.template().get();
        MutableComponent title = Component.literal(id.toString());
        Optional<TemplateView> view = ClientState.template(id);
        view.ifPresent(template -> title.append(SEPARATOR).append(PlacerText.size(template.size())));
        return title.append(SEPARATOR)
                .append(PlacerText.rotation(data.rotation()))
                .append(SEPARATOR)
                .append(PlacerText.mode(data.mode()));
    }

    private static Component detail(Preview.Frame frame) {
        Optional<ProgressPayload> progress = ClientState.progress();
        if (progress.isPresent()) {
            MutableComponent line = Component.translatable("structure_placer.hud.progress",
                    progress.get().done(), progress.get().total());
            progress.get().pause().ifPresent(pause -> line.append(SEPARATOR).append(pause));
            return line;
        }
        if (frame.state() != Preview.State.READY) {
            return stateHint(frame.state());
        }
        int left = frame.total() - frame.placed();
        if (frame.held().get().locked()) {
            String anchor = PlacerText.pos(frame.placement().get().anchor());
            return Component.translatable("structure_placer.hud.locked", anchor, left);
        }
        return Component.translatable("structure_placer.hud.hints", PlacerKeys.ROTATE.getTranslatedKeyMessage(),
                PlacerKeys.MODE.getTranslatedKeyMessage(), left);
    }

    /** 在屏幕正中画一行字，底下垫深色底板。 */
    private static void line(GuiGraphicsExtractor graphics, Component text, int y, int color) {
        Font font = Minecraft.getInstance().font;
        int width = font.width(text);
        int left = graphics.guiWidth() / 2 - width / 2;
        graphics.fill(left - PADDING, y - PADDING, left + width + PADDING, y + font.lineHeight, BACKDROP);
        graphics.text(font, text, left, y, color, /* dropShadow */ false);
    }
}
