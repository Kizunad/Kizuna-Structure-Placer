package dev.kizuna.structureplacer.clienttest;

import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 截图场地：世界原点地表上的一片空地。摆方块、给物品、开始放置都走服务端命令，和玩家在游戏里输入的一样；
 * 镜头、界面和按键走客户端。
 */
final class Stage {
    private static final double EYE_HEIGHT = 1.62;
    private static final int SETTLE_TICKS = 10;
    private static final boolean CLEAR_SENT_HISTORY = false;
    private final ClientGameTestContext context;
    private final TestSingleplayerContext world;
    private final BlockPos origin;

    private Stage(ClientGameTestContext context, TestSingleplayerContext world, BlockPos origin) {
        this.context = context;
        this.world = world;
        this.origin = origin;
    }

    static Stage prepare(ClientGameTestContext context, TestSingleplayerContext world) {
        // 场地原点取 (0, 0) 处地表上的第一格空气；正午、晴天。
        world.getConnection().waitForChunksRender();
        int surface = world.getServer().computeOnServer(
                server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        var stage = new Stage(context, world, new BlockPos(0, surface, 0));
        stage.command("time set noon");
        stage.command("weather clear");
        return stage;
    }

    ClientGameTestContext context() {
        return context;
    }

    TestSingleplayerContext world() {
        return world;
    }

    BlockPos block(BlockPos offset) {
        return origin.offset(offset);
    }

    void command(String command) {
        world.getServer().runCommand(command);
    }

    /** 以玩家的身份执行，等同玩家自己输入（权限按单机作弊开着算）。 */
    void playerCommand(String command) {
        command("execute as @p at @s run " + command);
    }

    void gameMode(String mode) {
        command("gamemode " + mode + " @a");
    }

    void place(BlockPos offset, String state) {
        command("setblock " + coordinates(block(offset)) + " " + state);
    }

    void hideHud() {
        context.runOnClient(client -> {
            if (!client.gui.hud.isHidden()) {
                client.gui.hud.toggle();
            }
        });
    }

    void showHud() {
        context.runOnClient(client -> {
            if (client.gui.hud.isHidden()) {
                client.gui.hud.toggle();
            }
        });
    }

    /** 站在脚下一格屏障上看 target：生存、创造模式都不会掉下去，屏障本身不画出来。 */
    void standAndLook(Vec3 feet, Vec3 target) {
        BlockPos support = BlockPos.containing(feet).below();
        command("setblock " + coordinates(support) + " barrier");
        look(feet.add(0, EYE_HEIGHT, 0), target);
    }

    void look(Vec3 eye, Vec3 target) {
        // 原版朝向：偏航 0 朝 +Z，俯仰为正时低头；tp 给的是脚底坐标，眼睛在其上方 1.62 格。
        Vec3 direction = target.subtract(eye);
        double yaw = Math.toDegrees(Math.atan2(-direction.x, direction.z));
        double pitch = Math.toDegrees(Math.atan2(-direction.y, direction.horizontalDistance()));
        command(String.format(Locale.ROOT, "tp @a %.3f %.3f %.3f %.2f %.2f",
                eye.x, eye.y - EYE_HEIGHT, eye.z, yaw, pitch));
        settle();
    }

    Vec3 bottomCenter(BlockPos offset) {
        return Vec3.atBottomCenterOf(block(offset));
    }

    void settle() {
        // 等服务端结果同步到客户端，再等区块网格重建。
        context.waitTicks(SETTLE_TICKS);
        world.getConnection().waitForChunksRender();
    }

    void wait(int ticks) {
        context.waitTicks(ticks);
    }

    /** 命令回显和提示框会盖住画面，拍前清掉；要拍聊天内容的那张用 {@link #shootKeepingChat}。 */
    void shoot(String name) {
        context.runOnClient(client -> {
            client.gui.hud.getChat().clearMessages(CLEAR_SENT_HISTORY);
            client.gui.toastManager().clear();
        });
        shootKeepingChat(name);
    }

    void shootKeepingChat(String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
    }

    static String coordinates(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}
