package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.shared.StoneGroup;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * 石头模式黏住替代的键：同一组、原状态属性名也一样的格用同一种替代。
 * 带上属性名是为了让原木（有 axis）和木板各自黏住各自的选择。
 */
record StickyKey(StoneGroup group, Set<String> properties) {
    static StickyKey of(StoneGroup group, BlockState original) {
        Set<String> names = original.getProperties().stream().map(Property::getName).collect(Collectors.toSet());
        return new StickyKey(group, Set.copyOf(names));
    }
}
