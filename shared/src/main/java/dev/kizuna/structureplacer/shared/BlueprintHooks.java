package dev.kizuna.structureplacer.shared;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;

/**
 * 蓝图在客户端被右键时交给客户端入口处理（开页面、发预检）。
 * 物品类两端共用，不能直接引用客户端类，所以由客户端入口启动时装上实现；专用服务器上一直是空实现。
 */
public final class BlueprintHooks {
    private static volatile Handler handler = new Handler() {};

    private BlueprintHooks() {}

    public static Handler handler() {
        return handler;
    }

    public static void install(Handler next) {
        handler = next;
    }

    /** 两个方法都只在客户端世界里调用。 */
    public interface Handler {
        default void use(Player player, InteractionHand hand) {}

        default void useOn(UseOnContext context) {}
    }
}
