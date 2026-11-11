package dev.kizuna.structureplacer.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import dev.kizuna.structureplacer.client.ClientConfig;
import dev.kizuna.structureplacer.client.Preview;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 画预览：待放的格画原方块模型（半透明、全亮），被挡的格只画红框，整个结构外面一圈白色细框。
 * 石头模式下也画 NBT 里的原方块，具体换成哪种要服务端扣料时才知道。
 * 没有方块模型的格（箱子这类方块实体、流体）画浅色轮廓。
 */
public final class GhostRenderer {
    private static final int MAX_CHANNEL = 255;
    private static final int UNTINTED = -1;
    private static final int BLOCKED_COLOR = 0xFFFF4040;
    private static final int BOUNDS_COLOR = 0xFFFFFFFF;
    private static final int MODELLESS_COLOR = 0xC0A0D0FF;
    private static final float LINE_WIDTH = 2.0F;
    private static final Direction[] FACES = faces();
    private static final RandomSource RANDOM = RandomSource.create();

    private GhostRenderer() {}

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(GhostRenderer::submit);
    }

    private static void submit(LevelRenderContext context) {
        Preview.Frame frame = Preview.current();
        Minecraft minecraft = Minecraft.getInstance();
        if (frame.placement().isEmpty() || minecraft.level == null) {
            return;
        }
        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack poses = context.poseStack();
        SubmitNodeCollector collector = context.submitNodeCollector();
        int alpha = (int) Math.round(ClientConfig.current().ghostAlpha() * MAX_CHANNEL);
        for (Preview.Ghost ghost : frame.ghosts()) {
            poses.pushPose();
            moveTo(poses, camera, ghost.pos());
            ghost(minecraft, collector, poses, ghost, alpha);
            poses.popPose();
        }
        for (BlockPos pos : frame.blocked()) {
            poses.pushPose();
            moveTo(poses, camera, pos);
            outline(collector, poses, Shapes.block(), BLOCKED_COLOR);
            poses.popPose();
        }
        BoundingBox bounds = frame.placement().get().bounds();
        poses.pushPose();
        moveTo(poses, camera, new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ()));
        AABB box = new AABB(0, 0, 0, bounds.getXSpan(), bounds.getYSpan(), bounds.getZSpan());
        outline(collector, poses, Shapes.create(box), BOUNDS_COLOR);
        poses.popPose();
    }

    private static void ghost(Minecraft minecraft, SubmitNodeCollector collector, PoseStack poses,
                              Preview.Ghost ghost, int alpha) {
        BlockState state = ghost.state();
        List<BakedQuad> quads = quads(minecraft, state, ghost.pos());
        if (quads.isEmpty()) {
            VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (shape.isEmpty()) {
                shape = Shapes.block();
            }
            outline(collector, poses, shape, MODELLESS_COLOR);
            return;
        }
        // 染色在收集时就算好；真正画的时候世界可能已经变了。
        int[] colors = colors(minecraft, state, ghost.pos(), quads, alpha);
        collector.submitCustomGeometry(poses, RenderTypes.translucentMovingBlock(), (pose, consumer) -> {
            QuadInstance instance = new QuadInstance();
            instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
            instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
            for (int i = 0; i < quads.size(); i++) {
                instance.setColor(colors[i]);
                consumer.putBakedQuad(pose, quads.get(i), instance);
            }
        });
    }

    private static List<BakedQuad> quads(Minecraft minecraft, BlockState state, BlockPos pos) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        RANDOM.setSeed(state.getSeed(pos));
        minecraft.getModelManager().getBlockStateModelSet().get(state).collectParts(RANDOM, parts);
        List<BakedQuad> quads = new ArrayList<>();
        for (BlockStateModelPart part : parts) {
            for (Direction face : FACES) {
                quads.addAll(part.getQuads(face));
            }
        }
        return quads;
    }

    private static int[] colors(Minecraft minecraft, BlockState state, BlockPos pos, List<BakedQuad> quads,
                                int alpha) {
        BlockColors blockColors = minecraft.getBlockColors();
        ClientLevel level = minecraft.level;
        int[] colors = new int[quads.size()];
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad.MaterialInfo material = quads.get(i).materialInfo();
            int tint = UNTINTED;
            if (material.isTinted()) {
                BlockTintSource source = blockColors.getTintSource(state, material.tintIndex());
                if (source != null) {
                    tint = source.colorInWorld(state, level, pos);
                }
            }
            colors[i] = ARGB.color(alpha, tint);
        }
        return colors;
    }

    private static void outline(SubmitNodeCollector collector, PoseStack poses, VoxelShape shape, int color) {
        collector.submitShapeOutline(poses, shape, RenderTypes.LINES, color, LINE_WIDTH, /* afterTerrain */ true);
    }

    private static void moveTo(PoseStack poses, Vec3 camera, BlockPos pos) {
        poses.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
    }

    private static Direction[] faces() {
        // 六个面加上不贴面的四边形（null）。
        Direction[] faces = new Direction[Direction.values().length + 1];
        System.arraycopy(Direction.values(), 0, faces, 0, Direction.values().length);
        return faces;
    }
}
