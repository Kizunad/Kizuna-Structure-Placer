package dev.kizuna.structureplacer.clienttest;

import dev.kizuna.structureplacer.client.HeldBlueprint;
import dev.kizuna.structureplacer.client.screen.SelectScreen;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * 规格 §12.4：在真实客户端里拍选择页、虚影、确认页、聊天里的结果，以及放好的 lv1、lv2。
 * 整套模组都装着（含 Brewing），lv1 的铜釜、lv2 的铁炉和巫釜是真方块。
 * 截图写到运行目录的 {@code screenshots/}，文件名即场景名；这里只摆场景和拍照，不比对像素。
 */
public final class PlacerScreenshots implements FabricClientGameTest {
    private static final int WINDOW_WIDTH = 1280;
    private static final int WINDOW_HEIGHT = 960;
    private static final String LV1 = "structure_placer_test:potion-lv1";
    private static final String LV2 = "structure_placer_test:potion-lv2";
    /** 存档来源的那份：用户在结构方块里只写名字时，原版存成 minecraft 命名空间。 */
    private static final String SAVED_FILE = "minecraft/structure/potion-lv2.nbt";
    private static final String BUNDLED_LV2 = "/data/structure_placer_test/structure/potion-lv2.nbt";
    private static final String SEARCH = "potion";
    /** Brewing 给三座药炉起的译名里都有这两个字；按译名搜只该剩下它们三个。 */
    private static final String NAME_SEARCH = "药";
    private static final int NAMED_FURNACES = 3;
    private static final String BLUEPRINT = "structure_placer:blueprint[structure_placer:blueprint="
            + "{template:\"" + LV2 + "\",rotation:\"clockwise_90\",mode:\"exact\"}]";
    private static final BlockPos LV2_ANCHOR = BlockPos.ZERO;
    private static final BlockPos LV1_ANCHOR = new BlockPos(-24, 0, 0);
    private static final BlockPos LV1_STONE_ANCHOR = new BlockPos(-24, 0, 10);
    private static final BlockPos STONE_LV2_ANCHOR = new BlockPos(24, 0, 0);
    /** 底层朝南（镜头这边）边上的两格，四个朝向下都是结构里的台阶或楼梯，能显示成被挡的红框。 */
    private static final List<BlockPos> OBSTACLES = List.of(new BlockPos(-1, 0, 4), new BlockPos(1, 0, 4));
    /** 确认页里料不够时的开始按钮。 */
    private static final String START_PARTIAL = "structure_placer.confirm.start_partial";
    /** 站在锚点正南偏高处往下看；准星落在锚点下面那格地面的顶面。 */
    private static final Vec3 AIM_FROM = new Vec3(0, 8, 14);
    private static final Vec3 LV1_VIEW = new Vec3(6.5, 5.0, 7.5);
    private static final Vec3 LV1_TARGET = new Vec3(0, 1.5, 0);
    private static final Vec3 LV2_VIEW = new Vec3(11.0, 9.0, 13.0);
    private static final Vec3 LV2_TARGET = new Vec3(0, 2.5, 0);
    private static final int CATALOG_TICKS = 20;
    private static final int PLACE_TICKS = 80;
    private static final int CHAT_TICKS = 5;
    /** 缺一部分的料：lv2 要砖 53、台阶 36、楼梯 48，墙和巫釜一个不给。 */
    private static final List<String> PARTIAL_LV2 = List.of(
            "polished_blackstone_bricks 30", "polished_blackstone_brick_slab 12", "polished_blackstone_stairs 20",
            "meridian_brewing:iron_stove 1");
    private static final List<String> COBBLED_LV2 = List.of(
            "cobblestone 64", "cobblestone_slab 64", "cobblestone_stairs 64", "cobblestone_wall 16",
            "meridian_brewing:iron_stove 1", "meridian_brewing:witch_cauldron 1");
    private static final List<String> COBBLED_LV1 = List.of(
            "cobblestone 16", "cobblestone_slab 16", "cobblestone_stairs 16", "cobblestone_wall 16",
            "campfire 1", "iron_chain 2", "meridian_brewing:copper_cauldron 1");

    @Override
    public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(WINDOW_WIDTH, WINDOW_HEIGHT);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            var stage = Stage.prepare(context, world);
            world.getServer().runOnServer(PlacerScreenshots::copySavedStructure);
            lv2Scenes(stage);
            lv1Scenes(stage);
            stoneLv2(stage);
        }
    }

    private static void lv2Scenes(Stage stage) {
        // 创造模式拿着选好 lv2、顺时针 90° 的蓝图，站定瞄准锚点；先拍选择页，关掉再拍虚影。
        stage.gameMode("creative");
        stage.showHud();
        stage.command("item replace entity @a weapon.mainhand with " + BLUEPRINT);
        OBSTACLES.forEach(offset -> stage.place(LV2_ANCHOR.offset(offset), "stone"));
        aimAt(stage, LV2_ANCHOR);
        selectScreen(stage);
        stage.shoot("ghost_lv2");
        // 生存模式、料只给一部分：右键预检弹出确认页，缺的行标红。
        ClientGameTestContext context = stage.context();
        stage.gameMode("survival");
        give(stage, PARTIAL_LV2);
        context.getInput().pressKey(options -> options.keyUse);
        stage.settle();
        stage.shoot("confirm_shortage");
        // 按现有的料开始放：锚点锁定，虚影留在原处；放完打开聊天栏拍结果和缺料清单。
        context.runOnClient(client -> focusButton(client.gui.screen(), START_PARTIAL));
        context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        stage.wait(PLACE_TICKS);
        context.getInput().pressKey(options -> options.keyChat);
        stage.wait(CHAT_TICKS);
        stage.shootKeepingChat("report_chat");
        closeScreen(stage);
    }

    private static void selectScreen(Stage stage) {
        ClientGameTestContext context = stage.context();
        context.setScreen(() -> new SelectScreen(HeldBlueprint.of(Minecraft.getInstance().player).orElseThrow()));
        stage.wait(CATALOG_TICKS);
        context.runOnClient(client -> focusSearch(client.gui.screen()));
        context.getInput().typeChars(SEARCH);
        stage.wait(CATALOG_TICKS);
        stage.shoot("select_screen");
        closeScreen(stage);
        // 再按译名搜一次：Brewing 的三座药炉显示成中文名，没有译名的结构搜不到。
        context.setScreen(() -> new SelectScreen(HeldBlueprint.of(Minecraft.getInstance().player).orElseThrow()));
        stage.wait(CATALOG_TICKS);
        context.runOnClient(client -> focusSearch(client.gui.screen()));
        context.getInput().typeChars(NAME_SEARCH);
        stage.wait(CATALOG_TICKS);
        context.runOnClient(client -> requireRows(client.gui.screen(), NAMED_FURNACES));
        stage.shoot("select_screen_names");
        closeScreen(stage);
    }

    private static void requireRows(Screen screen, int expected) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof ObjectSelectionList<?> list) {
                if (list.children().size() != expected) {
                    throw new IllegalStateException("按译名搜到 " + list.children().size() + " 行，应为 " + expected);
                }
                return;
            }
        }
        throw new IllegalStateException("选择页上没有结构列表");
    }

    private static void lv1Scenes(Stage stage) {
        // 创造模式按准确模式放 lv1；拍完在旁边用圆石系按石头模式、在生存模式下再放一个对照。
        stage.gameMode("creative");
        stage.playerCommand("placer start " + LV1 + " " + Stage.coordinates(stage.block(LV1_ANCHOR)) + " none exact");
        stage.wait(PLACE_TICKS);
        overview(stage, LV1_ANCHOR, LV1_VIEW, LV1_TARGET, "placed_lv1");
        aimAt(stage, LV1_STONE_ANCHOR);
        stage.gameMode("survival");
        stage.command("clear @a");
        give(stage, COBBLED_LV1);
        stage.playerCommand("placer start " + LV1 + " " + Stage.coordinates(stage.block(LV1_STONE_ANCHOR))
                + " none stone");
        stage.wait(PLACE_TICKS);
        overview(stage, LV1_STONE_ANCHOR, LV1_VIEW, LV1_TARGET, "placed_lv1_stone");
    }

    private static void stoneLv2(Stage stage) {
        // 生存模式、身上只有圆石系和两件 Brewing 器具，石头模式放 lv2。
        stage.gameMode("survival");
        stage.showHud();
        aimAt(stage, STONE_LV2_ANCHOR);
        stage.command("clear @a");
        give(stage, COBBLED_LV2);
        stage.playerCommand("placer start " + LV2 + " " + Stage.coordinates(stage.block(STONE_LV2_ANCHOR))
                + " none stone");
        stage.wait(PLACE_TICKS);
        overview(stage, STONE_LV2_ANCHOR, LV2_VIEW, LV2_TARGET, "placed_lv2");
    }

    private static void aimAt(Stage stage, BlockPos anchor) {
        Vec3 ground = stage.bottomCenter(anchor);
        stage.standAndLook(ground.add(AIM_FROM), ground);
    }

    private static void overview(Stage stage, BlockPos anchor, Vec3 view, Vec3 target, String name) {
        // 旁观模式斜上方看整座结构，不画手和 HUD。
        stage.gameMode("spectator");
        stage.hideHud();
        Vec3 base = stage.bottomCenter(anchor);
        stage.look(base.add(view), base.add(target));
        stage.shoot(name);
        stage.showHud();
    }

    private static void give(Stage stage, List<String> items) {
        items.forEach(item -> stage.command("give @a " + item));
        stage.settle();
    }

    private static void closeScreen(Stage stage) {
        stage.context().setScreen(() -> null);
        stage.settle();
    }

    private static void focusSearch(Screen screen) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof EditBox search) {
                screen.setFocused(search);
                return;
            }
        }
        throw new IllegalStateException("选择页上没有搜索框");
    }

    /** 按钮文字带参数（「放置能放的 N 格」），按翻译键找；聚焦后按回车，和键盘操作一样。 */
    private static void focusButton(Screen screen, String key) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof Button button
                    && button.getMessage().getContents() instanceof TranslatableContents label
                    && label.getKey().equals(key)) {
                screen.setFocused(button);
                return;
            }
        }
        throw new IllegalStateException("界面上没有按钮 " + key);
    }

    private static void copySavedStructure(MinecraftServer server) {
        // 存档 generated/ 里放一份 lv2，选择页里应同时列出「模组」和「存档」两种来源。
        Path target = server.getWorldPath(LevelResource.GENERATED_DIR).resolve(SAVED_FILE);
        try (InputStream bundled = PlacerScreenshots.class.getResourceAsStream(BUNDLED_LV2)) {
            Files.createDirectories(target.getParent());
            Files.copy(bundled, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
