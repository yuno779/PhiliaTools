package com.github.yuno779.philiatools.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/**
 * 透明基岩：按参考材质包的基岩模型精确实现。
 * 基岩替换为 6 面完整细边框（12 条贯通棱、24 个四边形，均带 cullface，中间完全镂空），
 * 仅设置 ambientocclusion: false。
 * 面方向 shade、原版光照贴图、自发光标记与其余所有方块一律保持原版不变，
 * 不扫描世界、不逐帧绘制、不依赖任何特定区块渲染器。
 */
public final class TransparentBedrockModel
{
    private static final ResourceLocation BEDROCK_SPRITE = ResourceLocation.withDefaultNamespace("block/bedrock");

    /**
     * 6 面完整细边框：每面 4 条 0.5/16 宽的连续棱带（24 个四边形，均带 cullface，中间完全镂空）。
     * 每行：{方向序号, p0x,p0y,p0z, p1x,p1y,p1z, p2x,p2y,p2z, p3x,p3y,p3z, u0,v0,u1,v1}
     */
    private static final float[][] BEDROCK_QUADS = {
        {0, 0.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 0.0312F, 0.0000F, 0.0000F, 0.0312F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 0.0312F},
        {0, 0.0000F, 0.0000F, 0.9688F, 1.0000F, 0.0000F, 0.9688F, 1.0000F, 0.0000F, 1.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 0.9688F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.0000F, 1.0000F},
        {0, 0.0000F, 0.0000F, 0.0312F, 0.0312F, 0.0000F, 0.0312F, 0.0312F, 0.0000F, 0.9688F, 0.0000F, 0.0000F, 0.9688F, 0.0000F, 0.0312F, 0.0312F, 0.0312F, 0.0312F, 0.9688F, 0.0000F, 0.9688F},
        {0, 0.9688F, 0.0000F, 0.0312F, 1.0000F, 0.0000F, 0.0312F, 1.0000F, 0.0000F, 0.9688F, 0.9688F, 0.0000F, 0.9688F, 0.9688F, 0.0312F, 1.0000F, 0.0312F, 1.0000F, 0.9688F, 0.9688F, 0.9688F},
        {1, 0.0000F, 1.0000F, 1.0000F, 1.0000F, 1.0000F, 1.0000F, 1.0000F, 1.0000F, 0.9688F, 0.0000F, 1.0000F, 0.9688F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 0.0312F},
        {1, 0.0000F, 1.0000F, 0.0312F, 1.0000F, 1.0000F, 0.0312F, 1.0000F, 1.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 0.0000F, 0.9688F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.0000F, 1.0000F},
        {1, 0.0000F, 1.0000F, 0.9688F, 0.0312F, 1.0000F, 0.9688F, 0.0312F, 1.0000F, 0.0312F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 0.0312F, 0.0312F, 0.0312F, 0.0312F, 0.9688F, 0.0000F, 0.9688F},
        {1, 0.9688F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.0312F, 0.9688F, 1.0000F, 0.0312F, 0.9688F, 0.0312F, 1.0000F, 0.0312F, 1.0000F, 0.9688F, 0.9688F, 0.9688F},
        {2, 1.0000F, 0.0000F, 0.0000F, 0.0000F, 0.0000F, 0.0000F, 0.0000F, 0.0312F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 0.0312F},
        {2, 1.0000F, 0.9688F, 0.0000F, 0.0000F, 0.9688F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 1.0000F, 1.0000F, 0.0000F, 0.0000F, 0.9688F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.0000F, 1.0000F},
        {2, 1.0000F, 0.0312F, 0.0000F, 0.9688F, 0.0312F, 0.0000F, 0.9688F, 0.9688F, 0.0000F, 1.0000F, 0.9688F, 0.0000F, 0.0000F, 0.0312F, 0.0312F, 0.0312F, 0.0312F, 0.9688F, 0.0000F, 0.9688F},
        {2, 0.0312F, 0.0312F, 0.0000F, 0.0000F, 0.0312F, 0.0000F, 0.0000F, 0.9688F, 0.0000F, 0.0312F, 0.9688F, 0.0000F, 0.9688F, 0.0312F, 1.0000F, 0.0312F, 1.0000F, 0.9688F, 0.9688F, 0.9688F},
        {3, 0.0000F, 0.0000F, 1.0000F, 1.0000F, 0.0000F, 1.0000F, 1.0000F, 0.0312F, 1.0000F, 0.0000F, 0.0312F, 1.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 0.0312F},
        {3, 0.0000F, 0.9688F, 1.0000F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 1.0000F, 1.0000F, 0.0000F, 1.0000F, 1.0000F, 0.0000F, 0.9688F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.0000F, 1.0000F},
        {3, 0.0000F, 0.0312F, 1.0000F, 0.0312F, 0.0312F, 1.0000F, 0.0312F, 0.9688F, 1.0000F, 0.0000F, 0.9688F, 1.0000F, 0.0000F, 0.0312F, 0.0312F, 0.0312F, 0.0312F, 0.9688F, 0.0000F, 0.9688F},
        {3, 0.9688F, 0.0312F, 1.0000F, 1.0000F, 0.0312F, 1.0000F, 1.0000F, 0.9688F, 1.0000F, 0.9688F, 0.9688F, 1.0000F, 0.9688F, 0.0312F, 1.0000F, 0.0312F, 1.0000F, 0.9688F, 0.9688F, 0.9688F},
        {4, 0.0000F, 0.0000F, 0.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 0.0312F, 1.0000F, 0.0000F, 0.0312F, 0.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 0.0312F},
        {4, 0.0000F, 0.9688F, 0.0000F, 0.0000F, 0.9688F, 1.0000F, 0.0000F, 1.0000F, 1.0000F, 0.0000F, 1.0000F, 0.0000F, 0.0000F, 0.9688F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.0000F, 1.0000F},
        {4, 0.0000F, 0.0312F, 0.0000F, 0.0000F, 0.0312F, 0.0312F, 0.0000F, 0.9688F, 0.0312F, 0.0000F, 0.9688F, 0.0000F, 0.0000F, 0.0312F, 0.0312F, 0.0312F, 0.0312F, 0.9688F, 0.0000F, 0.9688F},
        {4, 0.0000F, 0.0312F, 0.9688F, 0.0000F, 0.0312F, 1.0000F, 0.0000F, 0.9688F, 1.0000F, 0.0000F, 0.9688F, 0.9688F, 0.9688F, 0.0312F, 1.0000F, 0.0312F, 1.0000F, 0.9688F, 0.9688F, 0.9688F},
        {5, 1.0000F, 0.0000F, 1.0000F, 1.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 1.0000F, 0.0312F, 1.0000F, 0.0000F, 0.0000F, 1.0000F, 0.0000F, 1.0000F, 0.0312F, 0.0000F, 0.0312F},
        {5, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.9688F, 0.0000F, 1.0000F, 1.0000F, 0.0000F, 1.0000F, 1.0000F, 1.0000F, 0.0000F, 0.9688F, 1.0000F, 0.9688F, 1.0000F, 1.0000F, 0.0000F, 1.0000F},
        {5, 1.0000F, 0.0312F, 1.0000F, 1.0000F, 0.0312F, 0.9688F, 1.0000F, 0.9688F, 0.9688F, 1.0000F, 0.9688F, 1.0000F, 0.0000F, 0.0312F, 0.0312F, 0.0312F, 0.0312F, 0.9688F, 0.0000F, 0.9688F},
        {5, 1.0000F, 0.0312F, 0.0312F, 1.0000F, 0.0312F, 0.0000F, 1.0000F, 0.9688F, 0.0000F, 1.0000F, 0.9688F, 0.0312F, 0.9688F, 0.0312F, 1.0000F, 0.0312F, 1.0000F, 0.9688F, 0.9688F, 0.9688F},
    };

    private static TextureAtlasSprite bedrockSprite;
    private static volatile FrameModel frameModel;

    private TransparentBedrockModel()
    {
    }

    public static boolean isEnabled()
    {
        return Configs.Features.TRANSPARENT_BEDROCK.getBooleanValue();
    }

    /** 区块网格编译时读取当前方块的 6 个邻格，判断是否与基岩接触。 */
    public static boolean touchesBedrock(BlockAndTintGetter level, BlockPos pos)
    {
        if (!isEnabled() || level == null || pos == null)
        {
            return false;
        }
        for (Direction dir : Direction.values())
        {
            if (level.getBlockState(pos.relative(dir)).getBlock() == Blocks.BEDROCK)
            {
                return true;
            }
        }
        return false;
    }

    /** 仅从方块状态与原模型决定返回值，不访问世界，可在异步区块构建线程安全调用。 */
    public static BlockStateModel wrap(BlockState state, BlockStateModel original)
    {
        if (!isEnabled() || original == null)
        {
            return original;
        }
        if (state.getBlock() == Blocks.BEDROCK)
        {
            FrameModel frame = frameModel;
            if (frame != null)
            {
                return frame;
            }
            FrameModel created = FrameModel.create();
            if (created != null)
            {
                frameModel = created;
                return created;
            }
            return original;
        }
        return original;
    }

    private static BakedQuad quad(float[] row, TextureAtlasSprite sprite)
    {
        Direction dir = Direction.values()[(int) row[0]];
        float[][] pos = {
            {row[1], row[2], row[3]},
            {row[4], row[5], row[6]},
            {row[7], row[8], row[9]},
            {row[10], row[11], row[12]}
        };
        float[][] uv = {
            {row[13], row[14]},
            {row[15], row[14]},
            {row[15], row[16]},
            {row[13], row[16]}
        };
        int[] vertices = new int[32];
        for (int i = 0; i < 4; i++)
        {
            int base = i * 8;
            vertices[base] = Float.floatToRawIntBits(pos[i][0]);
            vertices[base + 1] = Float.floatToRawIntBits(pos[i][1]);
            vertices[base + 2] = Float.floatToRawIntBits(pos[i][2]);
            vertices[base + 3] = -1;
            vertices[base + 4] = Float.floatToRawIntBits(sprite.getU(uv[i][0]));
            vertices[base + 5] = Float.floatToRawIntBits(sprite.getV(uv[i][1]));
        }
        return new BakedQuad(vertices, -1, dir, sprite, true, 0);
    }

    private static TextureAtlasSprite bedrockSprite()
    {
        TextureAtlasSprite cached = bedrockSprite;
        if (cached != null)
        {
            return cached;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getAtlasManager() == null)
        {
            return null;
        }
        synchronized (TransparentBedrockModel.class)
        {
            if (bedrockSprite == null)
            {
                bedrockSprite = mc.getAtlasManager().get(
                        new Material(TextureAtlas.LOCATION_BLOCKS, BEDROCK_SPRITE));
            }
            return bedrockSprite;
        }
    }

    /** 基岩细框模型：仅 ambientocclusion: false，其余与原版一致。 */
    private static final class FrameModel implements BlockStateModel
    {
        private final FramePart part;
        private final TextureAtlasSprite particle;

        private FrameModel(FramePart part, TextureAtlasSprite particle)
        {
            this.part = part;
            this.particle = particle;
        }

        private static FrameModel create()
        {
            TextureAtlasSprite sprite = bedrockSprite();
            if (sprite == null)
            {
                return null;
            }
            return new FrameModel(new FramePart(sprite), sprite);
        }

        @Override
        public void collectParts(RandomSource random, List<BlockModelPart> parts)
        {
            parts.add(this.part);
        }

        @Override
        public TextureAtlasSprite particleIcon()
        {
            return this.particle;
        }
    }

    /** 24 个边框面，按 cullface 方向分组；内部无面，中间完全镂空。 */
    private static final class FramePart implements BlockModelPart
    {
        private final Map<Direction, List<BakedQuad>> quads = new HashMap<>();
        private final TextureAtlasSprite sprite;

        private FramePart(TextureAtlasSprite sprite)
        {
            this.sprite = sprite;
            Direction[] dirs = Direction.values();
            for (float[] row : BEDROCK_QUADS)
            {
                Direction dir = dirs[(int) row[0]];
                this.quads.computeIfAbsent(dir, k -> new ArrayList<>()).add(quad(row, sprite));
            }
        }

        @Override
        public List<BakedQuad> getQuads(Direction direction)
        {
            return direction == null ? List.of() : this.quads.getOrDefault(direction, List.of());
        }

        @Override
        public boolean useAmbientOcclusion()
        {
            return false;
        }

        @Override
        public TextureAtlasSprite particleIcon()
        {
            return this.sprite;
        }
    }

}
