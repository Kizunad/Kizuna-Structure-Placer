package dev.kizuna.structureplacer.shared;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 结构的只读视图：尺寸、非空气格和空气格（都是结构内相对坐标）。
 * 只取第 0 套调色板；结构空位不在任何列表里，对世界不提要求。
 * 发给客户端时只带非空气格，空气格只在服务端统计「该空未空」时用。
 */
public record TemplateView(Identifier id, Vec3i size, List<Cell> blocks, List<BlockPos> air) {
    private static final StreamCodec<io.netty.buffer.ByteBuf, BlockState> STATE =
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY);
    public static final StreamCodec<FriendlyByteBuf, TemplateView> STREAM_CODEC =
            StreamCodec.of(TemplateView::write, TemplateView::read);

    public record Cell(BlockPos pos, BlockState state) {}

    public int blockCount() {
        return blocks.size();
    }

    private static void write(FriendlyByteBuf buffer, TemplateView view) {
        // 调色板 + 每格「坐标 + 调色板编号」，lv3 的 588 格约 3 KB。
        buffer.writeIdentifier(view.id);
        Vec3i.STREAM_CODEC.encode(buffer, view.size);
        List<BlockState> palette = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        for (Cell cell : view.blocks) {
            int index = palette.indexOf(cell.state());
            if (index < 0) {
                index = palette.size();
                palette.add(cell.state());
            }
            indices.add(index);
        }
        buffer.writeVarInt(palette.size());
        for (BlockState state : palette) {
            STATE.encode(buffer, state);
        }
        buffer.writeVarInt(view.blocks.size());
        for (int i = 0; i < view.blocks.size(); i++) {
            BlockPos pos = view.blocks.get(i).pos();
            buffer.writeVarInt(pos.getX());
            buffer.writeVarInt(pos.getY());
            buffer.writeVarInt(pos.getZ());
            buffer.writeVarInt(indices.get(i));
        }
    }

    private static TemplateView read(FriendlyByteBuf buffer) {
        Identifier id = buffer.readIdentifier();
        Vec3i size = Vec3i.STREAM_CODEC.decode(buffer);
        int paletteSize = buffer.readVarInt();
        List<BlockState> palette = new ArrayList<>(paletteSize);
        for (int i = 0; i < paletteSize; i++) {
            palette.add(STATE.decode(buffer));
        }
        int count = buffer.readVarInt();
        List<Cell> blocks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BlockPos pos = new BlockPos(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
            blocks.add(new Cell(pos, palette.get(buffer.readVarInt())));
        }
        return new TemplateView(id, size, List.copyOf(blocks), List.of());
    }
}
