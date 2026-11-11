package dev.kizuna.structureplacer.client.screen;

import dev.kizuna.structureplacer.shared.PlacerText;
import dev.kizuna.structureplacer.shared.net.CatalogEntry;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** 选择页左边的结构列表：每行两行字，上面是结构名，下面是来源、尺寸和方块数。双击直接选定。 */
final class CatalogList extends ObjectSelectionList<CatalogList.Row> {
    static final int ROW_HEIGHT = 24;
    private static final int LINE_GAP = 2;
    private static final int SCROLLBAR_SPACE = 10;
    private static final int LIST_FILL = 0x40000000;
    private static final String SEPARATOR = " · ";

    private final Consumer<Optional<CatalogEntry>> onSelect;
    private final Runnable onActivate;

    CatalogList(Minecraft minecraft, Consumer<Optional<CatalogEntry>> onSelect, Runnable onActivate) {
        super(minecraft, 0, 0, 0, ROW_HEIGHT);
        this.onSelect = onSelect;
        this.onActivate = onActivate;
    }

    void show(List<CatalogEntry> entries) {
        replaceEntries(entries.stream().map(Row::new).toList());
    }

    /** 选中某个结构并滚到它那一行；列表里没有就清掉选中。 */
    void select(Optional<Identifier> id) {
        Optional<Row> row = id.flatMap(wanted -> children().stream()
                .filter(candidate -> candidate.entry.id().equals(wanted))
                .findFirst());
        setSelected(row.orElse(null));
        row.ifPresent(this::scrollToEntry);
    }

    @Override
    public void setSelected(Row row) {
        super.setSelected(row);
        onSelect.accept(Optional.ofNullable(row).map(Row::entry));
    }

    @Override
    public int getRowWidth() {
        return getWidth() - SCROLLBAR_SPACE;
    }

    @Override
    protected void extractListBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), LIST_FILL);
    }

    @Override
    protected void extractListSeparators(GuiGraphicsExtractor graphics) {
        // 底板已经有边框，列表上下不再加原版的分隔条。
    }

    final class Row extends ObjectSelectionList.Entry<Row> {
        private final CatalogEntry entry;
        private final Component name;
        private final Component summary;

        Row(CatalogEntry entry) {
            this.entry = entry;
            this.name = Component.literal(entry.id().toString());
            this.summary = summary(entry);
        }

        CatalogEntry entry() {
            return entry;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered,
                                   float delta) {
            Font font = minecraft.font;
            graphics.text(font, name, getContentX(), getContentY(), PlacerScreen.TEXT, /* dropShadow */ false);
            int second = getContentY() + font.lineHeight + LINE_GAP;
            graphics.text(font, summary, getContentX(), second, PlacerScreen.MUTED, /* dropShadow */ false);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (doubleClick) {
                onActivate.run();
            }
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.translatable("narrator.select", name);
        }

        private static Component summary(CatalogEntry entry) {
            MutableComponent line = Component.translatable(entry.source().translationKey());
            if (!entry.detail().isEmpty()) {
                line.append(SEPARATOR).append(entry.detail());
            }
            entry.size().ifPresent(size -> line.append(SEPARATOR).append(PlacerText.size(size)));
            if (entry.blocks() > 0) {
                line.append(SEPARATOR).append(Component.translatable("structure_placer.select.blocks", entry.blocks()));
            }
            return line;
        }
    }
}
