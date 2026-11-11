package dev.kizuna.structureplacer.server.mixin;

import java.util.List;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 公开构造器会把选中项重置成「未选中」；扣料写回时要保留玩家用滚轮选中的那一项。 */
@Mixin(BundleContents.class)
public interface BundleContentsInvoker {
    @Invoker("<init>")
    static BundleContents structurePlacer$create(List<ItemStackTemplate> items, int selectedItem) {
        throw new AssertionError("mixin 未应用");
    }
}
