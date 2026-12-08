package dev.kizuna.structureplacer.client.screen;

import dev.kizuna.inventoryui.client.scene.SceneScreen;
import dev.kizuna.structureplacer.client.ClientState;
import dev.kizuna.structureplacer.client.HeldBlueprint;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.PlacerIds;
import dev.kizuna.structureplacer.shared.PlacerText;
import dev.kizuna.structureplacer.shared.TemplateView;
import dev.kizuna.structureplacer.shared.net.CatalogEntry;
import dev.kizuna.structureplacer.shared.net.CatalogFilter;
import dev.kizuna.structureplacer.shared.net.CatalogPayload;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Shift+右键蓝图打开：左边是服务端给的结构列表（可搜索、可切换来源），右边是选中结构的尺寸和主要材料。
 * 底下选模式、解除锁定、选定；搜索那一行最右边的「怎么用」放一段立体示范，从拿蓝图讲到补料接着放。
 * 列表和结构内容都向服务端要，到货后由客户端入口通知本页。
 */
public final class SelectScreen extends PlacerScreen {
    /** 「怎么用」放的那段示范。 */
    public static final Identifier USAGE_SCENE = PlacerIds.id("usage");
    /** 「怎么用」按钮上的字，测试按这个键找按钮。 */
    public static final String USAGE_KEY = "structure_placer.demo.open";
    private static final int SEARCH_MAX_LENGTH = 128;
    private static final int FILTER_WIDTH = 130;
    private static final int SMALL_BUTTON_WIDTH = 50;
    private static final int BUTTON_WIDTH = 80;
    private static final int MODE_WIDTH = 120;
    private static final int LIST_SHARE_PERCENT = 60;
    private static final int PERCENT = 100;
    private static final int ICON_ROW = 18;
    private static final int ICON_TEXT_OFFSET = 20;
    private static final int ICON_TEXT_DROP = 4;
    private static CatalogFilter filter = CatalogFilter.DEFAULT;

    private final HeldBlueprint held;
    private CatalogList list;
    private Button chooseButton;
    private String query = "";
    private MatchMode mode;
    private Optional<CatalogEntry> selected = Optional.empty();
    private List<MaterialCount> materials = List.of();

    public SelectScreen(HeldBlueprint held) {
        super(Component.translatable("structure_placer.select.title"));
        this.held = held;
        this.mode = held.data().mode();
    }

    @Override
    protected void init() {
        if (list == null) {
            ClientState.requestCatalog(filter);
        }
        addSearchRow();
        list = new CatalogList(minecraft, this::selectionChanged, this::choose);
        int top = firstRow() + BUTTON_HEIGHT + GAP;
        list.updateSizeAndPosition(listWidth(), bottomRow() - GAP - top, contentLeft(), top);
        addRenderableWidget(list);
        addBottomRow();
        refreshEntries(wanted());
    }

    /** 服务端发来新的结构列表。 */
    public void catalogArrived() {
        refreshEntries(wanted());
    }

    /** 某个结构的内容到了；正是选中的那个就重算材料。 */
    public void templateArrived(Identifier id) {
        if (selected.filter(entry -> entry.id().equals(id)).isPresent()) {
            materials = materials(id);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        extractPanel(graphics);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        if (list.children().isEmpty()) {
            extractListMessage(graphics);
        }
        selected.ifPresent(entry -> extractDetails(graphics, entry));
    }

    private void addSearchRow() {
        int row = firstRow();
        int usageLeft = panelRight() - INSET - SMALL_BUTTON_WIDTH;
        int filterLeft = usageLeft - GAP - SMALL_BUTTON_WIDTH - GAP - FILTER_WIDTH;
        Component searchLabel = Component.translatable("structure_placer.select.search");
        EditBox search = new EditBox(font, contentLeft(), row, filterLeft - GAP - contentLeft(), BUTTON_HEIGHT,
                searchLabel);
        search.setMaxLength(SEARCH_MAX_LENGTH);
        search.setHint(searchLabel);
        search.setValue(query);
        search.setResponder(this::searchChanged);
        addRenderableWidget(search);
        CycleButton<CatalogFilter> filterButton = CycleButton
                .builder(SelectScreen::filterName, filter)
                .withValues(CatalogFilter.values())
                .create(filterLeft, row, FILTER_WIDTH, BUTTON_HEIGHT,
                        Component.translatable("structure_placer.select.filter"), this::filterChanged);
        addRenderableWidget(filterButton);
        Button refresh = Button.builder(Component.translatable("structure_placer.select.refresh"), button -> refresh())
                .bounds(filterLeft + FILTER_WIDTH + GAP, row, SMALL_BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        addRenderableWidget(refresh);
        // 看完示范回到本页：搜索词、来源和选中的结构都是本页自己记着的，回来还在。
        Button usage = Button.builder(Component.translatable(USAGE_KEY), button -> SceneScreen.open(USAGE_SCENE))
                .bounds(usageLeft, row, SMALL_BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        addRenderableWidget(usage);
    }

    private void addBottomRow() {
        int row = bottomRow();
        int left = contentLeft();
        CycleButton<MatchMode> modeButton = CycleButton
                .builder(PlacerText::mode, mode)
                .withValues(MatchMode.values())
                .create(left, row, MODE_WIDTH, BUTTON_HEIGHT,
                        Component.translatable("structure_placer.select.mode"), (button, value) -> mode = value);
        addRenderableWidget(modeButton);
        Button unlock = Button.builder(Component.translatable("structure_placer.select.unlock"), button -> unlock())
                .bounds(left + MODE_WIDTH + GAP, row, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        unlock.active = held.locked();
        addRenderableWidget(unlock);
        int chooseLeft = panelRight() - INSET - BUTTON_WIDTH;
        chooseButton = Button.builder(Component.translatable("structure_placer.select.choose"), button -> choose())
                .bounds(chooseLeft, row, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        addRenderableWidget(chooseButton);
        Button cancel = Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(chooseLeft - GAP - BUTTON_WIDTH, row, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        addRenderableWidget(cancel);
    }

    private void refreshEntries(Optional<Identifier> keep) {
        String needle = query.toLowerCase(Locale.ROOT);
        List<CatalogEntry> shown = ClientState.catalog()
                .filter(payload -> payload.filter() == filter)
                .map(CatalogPayload::entries)
                .orElse(List.of())
                .stream()
                .filter(entry -> matches(entry, needle))
                .toList();
        list.show(shown);
        list.select(keep);
    }

    private void selectionChanged(Optional<CatalogEntry> entry) {
        selected = entry;
        materials = entry.map(CatalogEntry::id).map(SelectScreen::materials).orElse(List.of());
        if (chooseButton != null) {
            chooseButton.active = entry.isPresent();
        }
    }

    private void searchChanged(String value) {
        query = value;
        refreshEntries(wanted());
    }

    /** 要选中的结构：选过就是选中的那个，还没选过就是蓝图里已有的，列表晚到时也能预选上。 */
    private Optional<Identifier> wanted() {
        return selected.map(CatalogEntry::id).or(held.data()::template);
    }

    private void filterChanged(CycleButton<CatalogFilter> button, CatalogFilter value) {
        filter = value;
        ClientState.requestCatalog(value);
        refreshEntries(wanted());
    }

    /** 结构文件可能刚在结构方块里重新保存过：丢掉缓存的内容，重新要列表。 */
    private void refresh() {
        ClientState.forgetTemplates();
        ClientState.requestCatalog(filter);
        selected.map(CatalogEntry::id).ifPresent(id -> materials = materials(id));
    }

    private void choose() {
        if (selected.isEmpty()) {
            return;
        }
        Identifier id = selected.get().id();
        ClientState.forgetTemplate(id);
        held.choose(id, mode);
        onClose();
    }

    private void unlock() {
        held.unlock(mode);
        onClose();
    }

    private static boolean matches(CatalogEntry entry, String needle) {
        // 搜索同时比结构 ID 和显示出来的译名，输「药炉」或「potion」都找得到。
        String id = entry.id().toString().toLowerCase(Locale.ROOT);
        String name = PlacerText.structure(entry.id()).getString().toLowerCase(Locale.ROOT);
        return id.contains(needle) || name.contains(needle);
    }

    private void extractListMessage(GuiGraphicsExtractor graphics) {
        Component message = Component.translatable("structure_placer.select.empty");
        if (ClientState.catalog().filter(payload -> payload.filter() == filter).isEmpty()) {
            message = Component.translatable("structure_placer.select.loading");
        }
        int center = list.getX() + list.getWidth() / 2;
        int y = list.getY() + list.getHeight() / 2 - font.lineHeight / 2;
        graphics.centeredText(font, message, center, y, MUTED);
    }

    private void extractDetails(GuiGraphicsExtractor graphics, CatalogEntry entry) {
        int left = list.getX() + list.getWidth() + INSET;
        int width = panelRight() - INSET - left;
        int y = list.getY();
        Component name = PlacerText.structure(entry.id());
        graphics.textWithWordWrap(font, name, left, y, width, TEXT);
        y += font.wordWrapHeight(name, width) + GAP;
        if (!name.getString().equals(entry.id().toString())) {
            // 有译名时把结构 ID 另起一行：命令里要用的是 ID，同名的模组结构和存档结构也靠它分清。
            Component id = Component.literal(entry.id().toString());
            graphics.textWithWordWrap(font, id, left, y, width, MUTED);
            y += font.wordWrapHeight(id, width) + GAP;
        }
        for (Component line : facts(entry)) {
            graphics.text(font, line, left, y, MUTED, /* dropShadow */ false);
            y += font.lineHeight + GAP;
        }
        y += GAP;
        graphics.text(font, Component.translatable("structure_placer.select.materials"), left, y, TEXT,
                /* dropShadow */ false);
        y += font.lineHeight + GAP;
        if (materials.isEmpty()) {
            Component loading = Component.translatable("structure_placer.select.materials_loading");
            graphics.text(font, loading, left, y, MUTED, /* dropShadow */ false);
            return;
        }
        int fit = Math.max(0, (list.getY() + list.getHeight() - y) / ICON_ROW);
        for (MaterialCount material : materials.subList(0, Math.min(fit, materials.size()))) {
            graphics.item(material.icon(), left, y);
            Component text = Component.translatable("structure_placer.report.count",
                    material.icon().getHoverName(), material.count());
            graphics.text(font, text, left + ICON_TEXT_OFFSET, y + ICON_TEXT_DROP, TEXT, /* dropShadow */ false);
            y += ICON_ROW;
        }
    }

    private static List<Component> facts(CatalogEntry entry) {
        Optional<TemplateView> view = ClientState.template(entry.id());
        String size = entry.size().or(() -> view.map(TemplateView::size)).map(PlacerText::size).orElse("?");
        int blocks = view.map(TemplateView::blockCount).orElse(entry.blocks());
        Component source = Component.translatable(entry.source().translationKey());
        if (!entry.detail().isEmpty()) {
            source = Component.translatable("structure_placer.select.source_detail", source, entry.detail());
        }
        return List.of(
                Component.translatable("structure_placer.select.source", source),
                Component.translatable("structure_placer.select.size", size),
                Component.translatable("structure_placer.select.block_count", blocks));
    }

    /** 结构里各种方块对应的物品和格数，多的在前；没有物品形式的方块（火、水）不列。 */
    private static List<MaterialCount> materials(Identifier id) {
        Optional<TemplateView> view = ClientState.template(id);
        if (view.isEmpty()) {
            return List.of();
        }
        Map<Item, Integer> counts = new HashMap<>();
        for (TemplateView.Cell cell : view.get().blocks()) {
            Item item = cell.state().getBlock().asItem();
            if (item != Items.AIR) {
                counts.merge(item, 1, Integer::sum);
            }
        }
        return counts.entrySet().stream()
                .map(count -> new MaterialCount(new ItemStack(count.getKey()), count.getValue()))
                .sorted(Comparator.comparingInt(MaterialCount::count).reversed())
                .toList();
    }

    private static Component filterName(CatalogFilter value) {
        return Component.translatable(value.translationKey());
    }

    private int contentLeft() {
        return panelLeft() + INSET;
    }

    private int listWidth() {
        return (panelRight() - panelLeft() - INSET * 2) * LIST_SHARE_PERCENT / PERCENT;
    }

    private record MaterialCount(ItemStack icon, int count) {}
}
