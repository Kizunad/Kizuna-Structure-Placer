package dev.kizuna.structureplacer.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.kizuna.structureplacer.server.TestBootstrap;
import dev.kizuna.structureplacer.shared.net.CatalogEntry;
import dev.kizuna.structureplacer.shared.net.CatalogFilter;
import dev.kizuna.structureplacer.shared.net.CatalogPayload;
import dev.kizuna.structureplacer.shared.net.MaterialRow;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import dev.kizuna.structureplacer.shared.net.ProgressPayload;
import dev.kizuna.structureplacer.shared.net.SettingsPayload;
import dev.kizuna.structureplacer.shared.net.SurveyCounts;
import dev.kizuna.structureplacer.shared.net.SurveyPayload;
import dev.kizuna.structureplacer.shared.net.TemplateOrigin;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 网络消息和物品组件的编码解码能来回对上。 */
final class CodecTest {
    private static final Identifier LV2 = Identifier.fromNamespaceAndPath("structure_placer_test", "potion-lv2-auto");
    private static final BlockPos ANCHOR = new BlockPos(12, 70, -340);
    private static final int TOTAL = 588;
    private static final int DONE = 200;
    private static final int NEEDED = 40;
    private static final int AVAILABLE = 25;
    private static final int RADIUS = 32;

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.init();
    }

    @Test
    void placementRequestRoundTrips() {
        var request = new PlacementRequest(LV2, ANCHOR, Rotation.COUNTERCLOCKWISE_90, MatchMode.STONE,
                /* nearby */ false);
        var buffer = Unpooled.buffer();
        PlacementRequest.STREAM_CODEC.encode(buffer, request);
        assertEquals(request, PlacementRequest.STREAM_CODEC.decode(buffer));
    }

    @Test
    void blueprintRoundTripsAsComponentAndOverNetwork() {
        var blueprint = new Blueprint(Optional.of(LV2), Rotation.CLOCKWISE_180, MatchMode.EXACT,
                Optional.of(GlobalPos.of(Level.NETHER, ANCHOR)));
        JsonElement json = Blueprint.CODEC.encodeStart(JsonOps.INSTANCE, blueprint).getOrThrow();
        assertEquals(blueprint, Blueprint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        var buffer = Unpooled.buffer();
        Blueprint.STREAM_CODEC.encode(buffer, blueprint);
        assertEquals(blueprint, Blueprint.STREAM_CODEC.decode(buffer));
    }

    @Test
    void emptyBlueprintUsesDefaults() {
        JsonElement json = Blueprint.CODEC.encodeStart(JsonOps.INSTANCE, Blueprint.empty(MatchMode.STONE)).getOrThrow();
        assertEquals(Blueprint.empty(MatchMode.STONE), Blueprint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
    }

    @Test
    void templateViewKeepsBlocksAndDropsAir() {
        var stairs = Blocks.BLACKSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);
        var cells = List.of(
                new TemplateView.Cell(BlockPos.ZERO, Blocks.STONE.defaultBlockState()),
                new TemplateView.Cell(new BlockPos(1, 0, 0), stairs),
                new TemplateView.Cell(new BlockPos(2, 1, 0), Blocks.STONE.defaultBlockState()));
        var view = new TemplateView(LV2, new Vec3i(3, 2, 1), cells, List.of(new BlockPos(0, 1, 0)));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        TemplateView.STREAM_CODEC.encode(buffer, view);
        TemplateView decoded = TemplateView.STREAM_CODEC.decode(buffer);
        assertEquals(new TemplateView(LV2, view.size(), cells, List.of()), decoded);
    }

    @Test
    void surveyRoundTrips() {
        var request = new PlacementRequest(LV2, ANCHOR, Rotation.NONE, MatchMode.EXACT, /* nearby */ true);
        var row = new MaterialRow(Component.literal("Blackstone"), Items.BLACKSTONE, NEEDED, AVAILABLE, AVAILABLE,
                List.of(Component.literal("Inventory")));
        var counts = new SurveyCounts(TOTAL, DONE, AVAILABLE, 2, 1, 0);
        var survey = new SurveyPayload(request, List.of(row), counts, List.of(ANCHOR),
                List.of(Component.literal("note")));
        var buffer = registryBuffer();
        SurveyPayload.CODEC.encode(buffer, survey);
        assertEquals(survey, SurveyPayload.CODEC.decode(buffer));
    }

    @Test
    void catalogAndProgressRoundTrip() {
        var size = Optional.of(new Vec3i(11, 7, 11));
        var entry = new CatalogEntry(LV2, TemplateOrigin.MOD, "structure_placer_test", size, TOTAL);
        var vanilla = new CatalogEntry(Identifier.withDefaultNamespace("igloo/top"), TemplateOrigin.VANILLA, "",
                Optional.empty(), 0);
        var catalog = new CatalogPayload(CatalogFilter.WITH_VANILLA, List.of(entry, vanilla));
        var buffer = Unpooled.buffer();
        CatalogPayload.CODEC.encode(buffer, catalog);
        assertEquals(catalog, CatalogPayload.CODEC.decode(buffer));
        var progress = new ProgressPayload(/* active */ true, LV2, DONE, TOTAL,
                Optional.of(Component.literal("paused")));
        var registry = registryBuffer();
        ProgressPayload.CODEC.encode(registry, progress);
        assertEquals(progress, ProgressPayload.CODEC.decode(registry));
    }

    @Test
    void settingsCarryGroupOverrides() {
        var overrides = new GroupOverrides(Map.of(StoneGroup.STONE_FULL, Set.of(Blocks.TUFF)),
                Map.of(StoneGroup.WOOD_FULL, Set.of(Blocks.BAMBOO_BLOCK)));
        var settings = new SettingsPayload(new SharedSettings(RADIUS, MatchMode.EXACT, overrides));
        var buffer = registryBuffer();
        SettingsPayload.CODEC.encode(buffer, settings);
        assertEquals(settings, SettingsPayload.CODEC.decode(buffer));
    }

    private static RegistryFriendlyByteBuf registryBuffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(),
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }
}
