package dev.kizuna.structureplacer.gametest;

import dev.kizuna.backpack3d.item.ContainerItems;
import dev.kizuna.backpack3d.protocol.StackCodec;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.WornContainer;
import dev.kizuna.backpack3d.server.InventoryAccess;
import dev.kizuna.backpack3d.server.PlayerStorage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * 测试玩家身上的 BS3D 容器。穿戴这一步是测试前置状态，直接写存档；
 * 往里放东西走 BS3D 的正式接口，读的时候用快照，和正式代码一样。
 */
final class Backpack {
    private Backpack() {}

    /** 穿上容量最大的那种可穿戴容器，返回它的实例 UUID。 */
    static String wear(ServerPlayer player) {
        ContainerItems.Definition type = ContainerItems.types().values().stream()
                .filter(definition -> !definition.mounts().isEmpty())
                .max(Comparator.comparingInt(Backpack::volume))
                .orElseThrow();
        ItemStack stack = ContainerItems.create(type.id());
        var worn = WornContainer.newBuilder()
                .setStackNbt(StackCodec.encode(stack, player.registryAccess()))
                .setMount(type.mounts().getFirst())
                .build();
        var storage = (PlayerStorage) player;
        storage.bs3d$setInventory(storage.bs3d$getInventory().toBuilder().clearWorn().addWorn(worn).build());
        return ContainerItems.identity(stack);
    }

    /** 用 BS3D 的随身收纳接口把物品放进身上的容器，返回它的实例 UUID。 */
    static String store(GameTestHelper context, ServerPlayer player, ItemStack stack) {
        List<String> before = items(player).stream().map(VolumeProtocol.Item::getId).toList();
        try {
            context.assertTrue(InventoryAccess.tryStoreCarried(player, stack.copy()), "BS3D 收不下 " + stack);
        } catch (IOException failure) {
            throw new IllegalStateException("BS3D 保存失败", failure);
        }
        return items(player).stream()
                .map(VolumeProtocol.Item::getId)
                .filter(id -> !before.contains(id))
                .findFirst()
                .orElseThrow(() -> context.assertionException("BS3D 里找不到刚放进去的 %s", stack));
    }

    /** 身上所有穿戴容器里直接放着的物品。 */
    static List<VolumeProtocol.Item> items(ServerPlayer player) {
        InventoryAccess.Snapshot snapshot = InventoryAccess.snapshot(player);
        List<VolumeProtocol.Item> items = new ArrayList<>();
        for (WornContainer worn : snapshot.equipment().getWornList()) {
            ItemStack container = StackCodec.decode(worn.getStackNbt(), player.registryAccess());
            items.addAll(ContainerItems.contents(container).getItemsList());
        }
        return items;
    }

    static Optional<VolumeProtocol.Item> item(ServerPlayer player, String id) {
        return items(player).stream().filter(item -> item.getId().equals(id)).findFirst();
    }

    static ItemStack stack(ServerPlayer player, VolumeProtocol.Item item) {
        return StackCodec.decode(item.getStackNbt(), player.registryAccess());
    }

    /** 某个实例现在的物品；被扣光了就是空。 */
    static ItemStack stack(ServerPlayer player, String id) {
        return item(player, id).map(item -> stack(player, item)).orElse(ItemStack.EMPTY);
    }

    static long revision(ServerPlayer player) {
        return InventoryAccess.snapshot(player).equipment().getRevision();
    }

    static String wornIdentity(ServerPlayer player) {
        WornContainer worn = InventoryAccess.snapshot(player).equipment().getWorn(0);
        return ContainerItems.identity(StackCodec.decode(worn.getStackNbt(), player.registryAccess()));
    }

    private static int volume(ContainerItems.Definition definition) {
        var inside = definition.inside();
        return inside.getWidth() * inside.getHeight() * inside.getDepth();
    }
}
