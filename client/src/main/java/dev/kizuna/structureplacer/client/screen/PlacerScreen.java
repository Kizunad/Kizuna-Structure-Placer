package dev.kizuna.structureplacer.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 本模组几个页面的共同外观：原版那种深色半透明底板加细描边，不带主题边框；
 * 背景只压暗不模糊，打开页面时还能看见虚影；单机时不暂停，放置任务照常进行。
 */
abstract class PlacerScreen extends Screen {
    protected static final int MARGIN = 16;
    protected static final int INSET = 8;
    protected static final int GAP = 4;
    protected static final int BUTTON_HEIGHT = 20;
    protected static final int TEXT = 0xFFFFFFFF;
    protected static final int MUTED = 0xFFA0A0A0;
    protected static final int WARNING = 0xFFFF5555;
    private static final int PANEL_FILL = 0xD0101010;
    private static final int PANEL_BORDER = 0xFF5A5A5A;

    protected PlacerScreen(Component title) {
        super(title);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        extractTransparentBackground(graphics);
    }

    protected int panelLeft() {
        return MARGIN;
    }

    protected int panelTop() {
        return MARGIN;
    }

    protected int panelRight() {
        return width - MARGIN;
    }

    protected int panelBottom() {
        return height - MARGIN;
    }

    /** 底板和标题；子类在 super.extractRenderState 之前调用，控件画在它上面。 */
    protected void extractPanel(GuiGraphicsExtractor graphics) {
        int left = panelLeft();
        int top = panelTop();
        graphics.fill(left, top, panelRight(), panelBottom(), PANEL_FILL);
        graphics.outline(left, top, panelRight() - left, panelBottom() - top, PANEL_BORDER);
        graphics.text(font, title, left + INSET, top + INSET, TEXT, /* dropShadow */ false);
    }

    /** 标题下第一行控件的纵坐标。 */
    protected int firstRow() {
        return panelTop() + INSET + font.lineHeight + GAP;
    }

    protected int bottomRow() {
        return panelBottom() - INSET - BUTTON_HEIGHT;
    }
}
