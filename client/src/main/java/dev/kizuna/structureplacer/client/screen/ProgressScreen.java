package dev.kizuna.structureplacer.client.screen;

import dev.kizuna.structureplacer.client.ClientState;
import dev.kizuna.structureplacer.shared.PlacerText;
import dev.kizuna.structureplacer.shared.net.CancelPayload;
import dev.kizuna.structureplacer.shared.net.ProgressPayload;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** 放置进行中右键蓝图打开：结构名、进度条、暂停原因，可以取消。任务结束后显示「已结束」。 */
public final class ProgressScreen extends PlacerScreen {
    private static final int PANEL_WIDTH = 280;
    private static final int PANEL_HEIGHT = 120;
    private static final int BUTTON_WIDTH = 100;
    private static final int BAR_HEIGHT = 6;
    private static final int BAR_TRACK = 0xFF303030;
    private static final int BAR_FILL = 0xFFC8C8C8;

    private Button cancelButton;

    public ProgressScreen() {
        super(Component.translatable("structure_placer.progress.title"));
    }

    @Override
    protected void init() {
        int row = bottomRow();
        int center = width / 2;
        cancelButton = Button.builder(Component.translatable("structure_placer.progress.cancel"), button -> cancel())
                .bounds(center - GAP / 2 - BUTTON_WIDTH, row, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        addRenderableWidget(cancelButton);
        Button done = Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(center + GAP / 2, row, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        addRenderableWidget(done);
        tick();
    }

    @Override
    public void tick() {
        cancelButton.active = ClientState.progress().isPresent();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        extractPanel(graphics);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int left = panelLeft() + INSET;
        int y = firstRow();
        Optional<ProgressPayload> progress = ClientState.progress();
        if (progress.isEmpty()) {
            Component finished = Component.translatable("structure_placer.progress.finished");
            graphics.text(font, finished, left, y, MUTED, /* dropShadow */ false);
            return;
        }
        ProgressPayload current = progress.get();
        graphics.text(font, PlacerText.structure(current.template()), left, y, TEXT, /* dropShadow */ false);
        y += font.lineHeight + GAP;
        int barRight = panelRight() - INSET;
        graphics.fill(left, y, barRight, y + BAR_HEIGHT, BAR_TRACK);
        int filled = (barRight - left) * current.done() / Math.max(1, current.total());
        graphics.fill(left, y, left + filled, y + BAR_HEIGHT, BAR_FILL);
        y += BAR_HEIGHT + GAP;
        Component counts = Component.translatable("structure_placer.hud.progress", current.done(), current.total());
        graphics.text(font, counts, left, y, MUTED, /* dropShadow */ false);
        y += font.lineHeight + GAP;
        int pauseY = y;
        current.pause().ifPresent(pause -> graphics.text(font, pause, left, pauseY, WARNING, /* dropShadow */ false));
    }

    @Override
    protected int panelLeft() {
        return (width - PANEL_WIDTH) / 2;
    }

    @Override
    protected int panelTop() {
        return (height - PANEL_HEIGHT) / 2;
    }

    @Override
    protected int panelRight() {
        return panelLeft() + PANEL_WIDTH;
    }

    @Override
    protected int panelBottom() {
        return panelTop() + PANEL_HEIGHT;
    }

    private void cancel() {
        ClientPlayNetworking.send(CancelPayload.INSTANCE);
        onClose();
    }
}
