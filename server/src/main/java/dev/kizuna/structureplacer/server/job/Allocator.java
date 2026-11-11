package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.server.cost.Cost;
import dev.kizuna.structureplacer.server.stock.Stock;
import dev.kizuna.structureplacer.server.stock.Supply;
import dev.kizuna.structureplacer.server.stock.Take;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.PlacedRule;
import dev.kizuna.structureplacer.shared.StoneGroup;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.Fluids;

/**
 * 给一格挑料并在这一 tick 的扫描结果上试扣（规格 §3.2、§4.2）。只减扫描结果里的剩余数，
 * 真正从背包、箱子里扣掉由 {@link dev.kizuna.structureplacer.server.stock.Withdrawal} 一次做完。
 * 预检用同一套逻辑在一份不提交的扫描结果上走一遍，所以确认页的数字和真放时的挑法一致。
 */
final class Allocator {
    private static final int ONE = 1;
    private final Stock stock;
    private final MatchMode mode;
    private final Map<StickyKey, Item> sticky;

    /** @param sticky 石头模式已经选定的替代；同一次放置的每个 tick 共用一份。 */
    Allocator(Stock stock, MatchMode mode, Map<StickyKey, Item> sticky) {
        this.stock = stock;
        this.mode = mode;
        this.sticky = sticky;
    }

    /** @param world 这格现在的方块；本来就是水源时含水不用再扣水桶。 */
    Allocation allocate(Target target, BlockState world) {
        Cost cost = target.cost();
        var draft = new Allocation.Draft();
        return switch (cost.kind()) {
            case ITEM -> blockItem(cost, world, draft);
            case ITEM_AND_BUCKET -> itemAndBucket(cost, draft);
            case BUCKET -> bucket(cost, draft);
            case FIRE -> fire(cost, draft);
            case FREE -> draft.place(cost.state());
            case SKIP, UNOBTAINABLE, FORBIDDEN ->
                    throw new IllegalArgumentException("生存模式不放的格不该进分配：" + cost.kind());
        };
    }

    /** 方块已经对了、只差含水的格：有水桶就补水，没有就算了，记一笔缺水桶。 */
    Allocation waterOnly(BlockState world) {
        var draft = new Allocation.Draft();
        draft.need(MaterialKey.Special.WATERLOGGING, ONE);
        Optional<List<Take>> water = take(Items.WATER_BUCKET, ONE);
        if (water.isEmpty()) {
            draft.miss(MaterialKey.Special.WATERLOGGING, ONE);
            return draft.shortage();
        }
        draft.took(water.get());
        draft.giveBack(new ItemStack(Items.BUCKET));
        return draft.place(world.setValue(BlockStateProperties.WATERLOGGED, true));
    }

    private Allocation blockItem(Cost cost, BlockState world, Allocation.Draft draft) {
        Optional<StoneGroup> group = stoneGroup(cost.state());
        MaterialKey key = group.<MaterialKey>map(MaterialKey.OfGroup::new).orElse(new MaterialKey.OfItem(cost.item()));
        draft.need(key, cost.count());
        Optional<Item> item = group.map(found -> stoneItem(cost, found)).orElse(Optional.of(cost.item()));
        Optional<List<Take>> taken = item.flatMap(chosen -> take(chosen, cost.count()));
        if (taken.isEmpty()) {
            draft.miss(key, cost.count());
            return draft.shortage();
        }
        draft.took(taken.get());
        BlockState state = substitute(cost.state(), Block.byItem(item.get()));
        return draft.place(waterlogged(state, world, draft));
    }

    private BlockState waterlogged(BlockState state, BlockState world, Allocation.Draft draft) {
        // 含水要多扣一个水桶；格子里本来就是水源就不用。没有水桶照样放方块，只是不含水。
        if (!PlacedRule.wantsWater(state) || world.getFluidState().isSourceOfType(Fluids.WATER)) {
            return state;
        }
        draft.need(MaterialKey.Special.WATERLOGGING, ONE);
        Optional<List<Take>> water = take(Items.WATER_BUCKET, ONE);
        if (water.isEmpty()) {
            draft.miss(MaterialKey.Special.WATERLOGGING, ONE);
            return state.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        draft.took(water.get());
        draft.giveBack(new ItemStack(Items.BUCKET));
        return state;
    }

    private Allocation itemAndBucket(Cost cost, Allocation.Draft draft) {
        // 装了东西的炼药锅：锅和桶要一起有，缺一样就都不扣。
        var itemKey = new MaterialKey.OfItem(cost.item());
        var bucketKey = new MaterialKey.OfItem(cost.bucket());
        draft.need(itemKey, ONE);
        draft.need(bucketKey, ONE);
        boolean hasItem = stock.available(cost.item()) >= ONE;
        boolean hasBucket = stock.available(cost.bucket()) >= ONE;
        if (!hasItem || !hasBucket) {
            if (!hasItem) {
                draft.miss(itemKey, ONE);
            }
            if (!hasBucket) {
                draft.miss(bucketKey, ONE);
            }
            return draft.shortage();
        }
        draft.took(take(cost.item(), ONE).orElseThrow());
        draft.took(take(cost.bucket(), ONE).orElseThrow());
        draft.giveBack(new ItemStack(Items.BUCKET));
        return draft.place(cost.state());
    }

    private Allocation bucket(Cost cost, Allocation.Draft draft) {
        var key = new MaterialKey.OfItem(cost.bucket());
        draft.need(key, ONE);
        Optional<List<Take>> taken = take(cost.bucket(), ONE);
        if (taken.isEmpty()) {
            draft.miss(key, ONE);
            return draft.shortage();
        }
        draft.took(taken.get());
        draft.giveBack(new ItemStack(Items.BUCKET));
        return draft.place(cost.state());
    }

    private Allocation fire(Cost cost, Allocation.Draft draft) {
        // 打火石按耐久扣 1 点，没有打火石才用火焰弹。
        draft.need(MaterialKey.Special.FIRE, ONE);
        Optional<List<Take>> taken = take(Items.FLINT_AND_STEEL, ONE).or(() -> take(Items.FIRE_CHARGE, ONE));
        if (taken.isEmpty()) {
            draft.miss(MaterialKey.Special.FIRE, ONE);
            return draft.shortage();
        }
        draft.took(taken.get());
        return draft.place(cost.state());
    }

    private Optional<StoneGroup> stoneGroup(BlockState state) {
        if (mode == MatchMode.EXACT) {
            return Optional.empty();
        }
        return StoneGroup.of(state);
    }

    private Optional<Item> stoneItem(Cost cost, StoneGroup group) {
        // 先原方块，再黏住的替代，最后才重新挑一种并黏住它。
        int count = cost.count();
        if (stock.available(cost.item()) >= count) {
            return Optional.of(cost.item());
        }
        StickyKey key = StickyKey.of(group, cost.state());
        Item chosen = sticky.get(key);
        if (chosen != null && stock.available(chosen) >= count) {
            return Optional.of(chosen);
        }
        Optional<Item> best = candidates(group, cost.state(), count).stream().findFirst();
        best.ifPresent(item -> sticky.put(key, item));
        return best;
    }

    private List<Item> candidates(StoneGroup group, BlockState original, int count) {
        // 「属性兼容」的排前面：候选方块拥有原状态的全部属性名；再按数量多少，最后按注册 ID。
        Comparator<Item> order = Comparator.<Item, Boolean>comparing(item -> !compatible(item, original))
                .thenComparing(Comparator.comparingInt(stock::available).reversed())
                .thenComparing(item -> BuiltInRegistries.ITEM.getKey(item).toString());
        List<Item> candidates = new ArrayList<>();
        for (Item item : stock.items()) {
            Block block = Block.byItem(item);
            if (block != Blocks.AIR && group.contains(block.defaultBlockState()) && stock.available(item) >= count) {
                candidates.add(item);
            }
        }
        candidates.sort(order);
        return candidates;
    }

    private static boolean compatible(Item item, BlockState original) {
        var definition = Block.byItem(item).getStateDefinition();
        return original.getProperties().stream()
                .allMatch(property -> definition.getProperty(property.getName()) != null);
    }

    /** 按扫描顺序（T1 到 T5）扣 count 个；总数不够就一个都不扣。 */
    private Optional<List<Take>> take(Item item, int count) {
        if (stock.available(item) < count) {
            return Optional.empty();
        }
        List<Take> takes = new ArrayList<>();
        int left = count;
        for (Supply supply : stock.matching(item)) {
            int amount = Math.min(left, supply.remaining());
            if (amount == 0) {
                continue;
            }
            supply.take(amount);
            takes.add(new Take(supply, amount));
            left -= amount;
            if (left == 0) {
                break;
            }
        }
        return Optional.of(List.copyOf(takes));
    }

    /** 从替代方块的默认状态出发，原状态里同名而且取值合法的属性都照抄；原方块原样返回。 */
    static BlockState substitute(BlockState original, Block block) {
        if (original.getBlock() == block) {
            return original;
        }
        BlockState result = block.defaultBlockState();
        for (Property<?> property : original.getProperties()) {
            result = copy(result, original, property);
        }
        return result;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState target, BlockState source, Property<T> from) {
        Property<?> same = target.getBlock().getStateDefinition().getProperty(from.getName());
        if (same == null) {
            return target;
        }
        return withValue(target, same, from.getName(source.getValue(from)));
    }

    private static <T extends Comparable<T>> BlockState withValue(
            BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(parsed -> state.setValue(property, parsed)).orElse(state);
    }
}
