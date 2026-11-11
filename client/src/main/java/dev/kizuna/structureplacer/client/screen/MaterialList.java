package dev.kizuna.structureplacer.client.screen;

import dev.kizuna.structureplacer.shared.net.MaterialRow;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

/**
 * 确认页的材料表：图标、名称、需要、现有、来源。缺料的行用红字，并在「现有」后面写缺几个。
 * 只用来看，行不能选中。
 */
final class MaterialList extends ObjectSelectionList<MaterialList.Row> {
    static final int ROW_HEIGHT = 18;
    private static final int SCROLLBAR_SPACE = 10;
    private static final int LIST_FILL = 0x40000000;
    private static final int ICON_SIZE = 16;
    private static final int TEXT_DROP = 4;
    private static final int NAME_PERCENT = 34;
    private static final int NEEDED_PERCENT = 12;
    private static final int AVAILABLE_PERCENT = 18;
    private static final int PERCENT = 100;

    MaterialList(Minecraft minecraft) {
        super(minecraft, 0, 0, 0, ROW_HEIGHT);
    }

    void show(List<MaterialRow> rows) {
        replaceEntries(rows.stream().map(Row::new).toList());
    }

    /** 表头各列的横坐标，和行内容对齐。 */
    Columns columns() {
        int left = getRowLeft();
        int width = getRowWidth();
        int name = left + ICON_SIZE + TEXT_DROP;
        int needed = left + width * NAME_PERCENT / PERCENT;
        int available = needed + width * NEEDED_PERCENT / PERCENT;
        int sources = available + width * AVAILABLE_PERCENT / PERCENT;
        return new Columns(name, needed, available, sources, left + width);
    }

    @Override
    public int getRowWidth() {
        return getWidth() - SCROLLBAR_SPACE;
    }

    @Override
    protected boolean entriesCanBeSelected() {
        return false;
    }

    @Override
    protected void extractListBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), LIST_FILL);
    }

    @Override
    protected void extractListSeparators(GuiGraphicsExtractor graphics) {
        // 底板已经有边框，列表上下不再加原版的分隔条。
    }

    record Columns(int name, int needed, int available, int sources, int right) {}

    final class Row extends ObjectSelectionList.Entry<Row> {
        private final MaterialRow row;
        private final ItemStack icon;
        private final Component sources;

        Row(MaterialRow row) {
            this.row = row;
            this.icon = new ItemStack(row.icon());
            this.sources = ComponentUtils.formatList(row.sources(),
                    Component.translatable("structure_placer.list.separator"));
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered,
                                   float delta) {
            Font font = minecraft.font;
            Columns columns = columns();
            int top = getContentY();
            int y = top + TEXT_DROP;
            int color = PlacerScreen.TEXT;
            MutableComponent available = Component.literal(String.valueOf(row.available()));
            if (row.missing() > 0) {
                color = PlacerScreen.WARNING;
                available.append(Component.translatable("structure_placer.confirm.missing", row.missing()));
            }
            graphics.item(icon, getContentX(), top);
            graphics.text(font, row.name(), columns.name(), y, color, /* dropShadow */ false);
            graphics.text(font, Component.literal(String.valueOf(row.needed())), columns.needed(), y, color,
                    /* dropShadow */ false);
            graphics.text(font, available, columns.available(), y, color, /* dropShadow */ false);
            graphics.text(font, sources, columns.sources(), y, PlacerScreen.MUTED, /* dropShadow */ false);
        }

        @Override
        public Component getNarration() {
            return row.name();
        }
    }
}
