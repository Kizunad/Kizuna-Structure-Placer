package dev.kizuna.structureplacer.client.screen;

import dev.kizuna.structureplacer.client.HeldBlueprint;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.PlacerText;
import dev.kizuna.structureplacer.shared.net.MaterialRow;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import dev.kizuna.structureplacer.shared.net.StartPayload;
import dev.kizuna.structureplacer.shared.net.SurveyCounts;
import dev.kizuna.structureplacer.shared.net.SurveyPayload;
import dev.kizuna.structureplacer.shared.net.SurveyRequestPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * 右键蓝图、服务端预检回来后弹出：列出每种材料要几个、身上和附近有几个、从哪扣，缺料标红。
 * 在这里换模式或勾掉「附近容器」会重新预检；新结果回来之前「开始」按钮不能点。
 * 开始时发的是预检用过的那份请求，服务端会再检查一遍。
 */
public final class ConfirmScreen extends PlacerScreen {
    /** 服务端每 10 tick 只接一次预检；没回音就隔 10 tick 再发。 */
    private static final int RESEND_TICKS = 10;
    private static final int BUTTON_WIDTH = 80;
    private static final int START_WIDTH = 150;
    private static final int MODE_WIDTH = 140;

    private SurveyPayload survey;
    private MatchMode mode;
    private boolean nearby;
    private int ticks;
    private int lastSend;
    private MaterialList list;
    private Button startButton;
    private List<Component> footer = List.of();
    private Optional<Component> shortage = Optional.empty();
    private final Optional<Screen> parent;

    /** parent：弹出前开着的页面（如 Axiom 快速放置），关掉确认页时回到它；没有就回到游戏画面。 */
    public ConfirmScreen(SurveyPayload survey, Optional<Screen> parent) {
        super(Component.translatable("structure_placer.confirm.title",
                PlacerText.structure(survey.request().template())));
        this.parent = parent;
        this.survey = survey;
        this.mode = survey.request().mode();
        this.nearby = survey.request().nearby();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent.orElse(null));
    }

    /** 新的预检结果；换模式或来源后用它重画。 */
    public void update(SurveyPayload next) {
        survey = next;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        shortage = shortage(survey);
        footer = footer(survey);
        int row = controlsRow();
        CycleButton<MatchMode> modeButton = CycleButton
                .builder(PlacerText::mode, mode)
                .withValues(MatchMode.values())
                .create(contentLeft(), row, MODE_WIDTH, BUTTON_HEIGHT,
                        Component.translatable("structure_placer.select.mode"), this::modeChanged);
        addRenderableWidget(modeButton);
        Checkbox nearbyBox = Checkbox.builder(Component.translatable("structure_placer.confirm.nearby"), font)
                .pos(contentLeft() + MODE_WIDTH + INSET, row)
                .selected(nearby)
                .onValueChange(this::nearbyChanged)
                .build();
        addRenderableWidget(nearbyBox);
        list = new MaterialList(minecraft);
        int top = tableTop() + font.lineHeight + GAP;
        list.updateSizeAndPosition(panelRight() - INSET - contentLeft(), footerTop() - GAP - top, contentLeft(),
                top);
        list.show(survey.rows());
        addRenderableWidget(list);
        addButtons();
    }

    @Override
    public void tick() {
        ticks++;
        if (pending() && ticks - lastSend >= RESEND_TICKS) {
            lastSend = ticks;
            ClientPlayNetworking.send(new SurveyRequestPayload(wanted()));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        extractPanel(graphics);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        PlacementRequest request = survey.request();
        Component where = Component.translatable("structure_placer.confirm.where", PlacerText.pos(request.anchor()),
                PlacerText.rotation(request.rotation()));
        graphics.text(font, where, contentLeft(), infoRow(), MUTED, /* dropShadow */ false);
        extractTableHeader(graphics);
        int y = footerTop();
        for (Component line : footer) {
            graphics.text(font, line, contentLeft(), y, MUTED, /* dropShadow */ false);
            y += font.lineHeight + GAP;
        }
        int shortageY = y;
        shortage.ifPresent(line -> graphics.text(font, line, contentLeft(), shortageY, WARNING,
                /* dropShadow */ false));
    }

    private void addButtons() {
        int row = bottomRow();
        boolean locked = HeldBlueprint.of(minecraft.player).map(HeldBlueprint::locked).orElse(false);
        if (locked) {
            Button unlock = Button.builder(Component.translatable("structure_placer.select.unlock"),
                            button -> unlock())
                    .bounds(contentLeft(), row, BUTTON_WIDTH, BUTTON_HEIGHT)
                    .build();
            addRenderableWidget(unlock);
        }
        int startLeft = panelRight() - INSET - START_WIDTH;
        startButton = Button.builder(startLabel(), button -> start())
                .bounds(startLeft, row, START_WIDTH, BUTTON_HEIGHT)
                .build();
        addRenderableWidget(startButton);
        Button cancel = Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(startLeft - GAP - BUTTON_WIDTH, row, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        addRenderableWidget(cancel);
        updateStart();
    }

    private void extractTableHeader(GuiGraphicsExtractor graphics) {
        MaterialList.Columns columns = list.columns();
        int y = tableTop();
        header(graphics, "structure_placer.confirm.column.material", columns.name(), y);
        header(graphics, "structure_placer.confirm.column.needed", columns.needed(), y);
        header(graphics, "structure_placer.confirm.column.available", columns.available(), y);
        header(graphics, "structure_placer.confirm.column.sources", columns.sources(), y);
    }

    private void header(GuiGraphicsExtractor graphics, String key, int x, int y) {
        graphics.text(font, Component.translatable(key), x, y, MUTED, /* dropShadow */ false);
    }

    /** 表格下面几行：格数统计和服务端附带的说明。 */
    private static List<Component> footer(SurveyPayload survey) {
        SurveyCounts counts = survey.counts();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("structure_placer.command.survey_counts", counts.total(), counts.placed(),
                counts.placeable(), counts.blocked(), counts.unexpected()));
        lines.addAll(survey.notes());
        return lines;
    }

    /** 缺料时最后一行红字：缺几种、一共缺几个。 */
    private static Optional<Component> shortage(SurveyPayload survey) {
        List<MaterialRow> missing = survey.rows().stream().filter(row -> row.missing() > 0).toList();
        if (missing.isEmpty()) {
            return Optional.empty();
        }
        int total = missing.stream().mapToInt(MaterialRow::missing).sum();
        return Optional.of(Component.translatable("structure_placer.confirm.shortage", missing.size(), total));
    }

    private Component startLabel() {
        if (survey.complete()) {
            return Component.translatable("structure_placer.confirm.start");
        }
        return Component.translatable("structure_placer.confirm.start_partial", survey.counts().placeable());
    }

    private void modeChanged(CycleButton<MatchMode> button, MatchMode value) {
        mode = value;
        updateStart();
    }

    private void nearbyChanged(Checkbox box, boolean value) {
        nearby = value;
        updateStart();
    }

    private void updateStart() {
        startButton.active = !pending() && survey.counts().placeable() > 0;
    }

    private void start() {
        ClientPlayNetworking.send(new StartPayload(survey.request()));
        onClose();
    }

    private void unlock() {
        HeldBlueprint.of(minecraft.player).ifPresent(held -> held.unlock(mode));
        onClose();
    }

    /** 页面上的选择和手里这份预检结果不一致：等新结果。锚点和朝向以服务端为准，不比较。 */
    private boolean pending() {
        PlacementRequest request = survey.request();
        return request.mode() != mode || request.nearby() != nearby;
    }

    private PlacementRequest wanted() {
        return survey.request().withMode(mode).withNearby(nearby);
    }

    private int contentLeft() {
        return panelLeft() + INSET;
    }

    private int infoRow() {
        return firstRow();
    }

    private int controlsRow() {
        return infoRow() + font.lineHeight + GAP;
    }

    private int tableTop() {
        return controlsRow() + BUTTON_HEIGHT + GAP;
    }

    private int footerTop() {
        int lines = footer.size();
        if (shortage.isPresent()) {
            lines++;
        }
        return bottomRow() - GAP - lines * (font.lineHeight + GAP);
    }
}
