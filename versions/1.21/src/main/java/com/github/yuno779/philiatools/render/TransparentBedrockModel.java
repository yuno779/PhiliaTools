package com.github.yuno779.philiatools.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 透明基岩：6 面完整细边框（12 条贯通棱、24 个四边形，均带 cullface，中间完全镂空），
 * 仅设置 ambientocclusion: false；面方向 shade、原版光照贴图与自发光保持原版不变，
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
    private static final Map<BakedModel, FrameModel> FRAMES = new ConcurrentHashMap<>();

    private TransparentBedrockModel()
    {
    }

    public static boolean isEnabled()
    {
        return Configs.Features.TRANSPARENT_BEDROCK.getBooleanValue();
    }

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

    /** 仅从方块状态与原模型决定返回值，可在异步区块构建线程安全调用。 */
    public static BakedModel wrap(BlockState state, BakedModel original)
    {
        if (!isEnabled() || original == null || state.getBlock() != Blocks.BEDROCK)
        {
            return original;
        }
        return FRAMES.computeIfAbsent(original, FrameModel::new);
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
        return new BakedQuad(vertices, -1, dir, sprite, true);
    }

    private static TextureAtlasSprite bedrockSprite()
    {
        TextureAtlasSprite cached = bedrockSprite;
        if (cached != null)
        {
            return cached;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getModelManager() == null)
        {
            return null;
        }
        synchronized (TransparentBedrockModel.class)
        {
            if (bedrockSprite == null)
            {
                bedrockSprite = mc.getModelManager()
                        .getAtlas(TextureAtlas.LOCATION_BLOCKS)
                        .getSprite(BEDROCK_SPRITE);
            }
            return bedrockSprite;
        }
    }

    /** 原模型之外仅替换边框几何与 AO，其余委托原模型。 */
    private static final class FrameModel implements BakedModel
    {
        private final BakedModel original;
        private final Map<Direction, List<BakedQuad>> quads = new HashMap<>();
        private final TextureAtlasSprite particle;

        private FrameModel(BakedModel original)
        {
            this.original = original;
            this.particle = bedrockSprite();
            Direction[] dirs = Direction.values();
            if (this.particle != null)
            {
                for (float[] row : BEDROCK_QUADS)
                {
                    Direction dir = dirs[(int) row[0]];
                    this.quads.computeIfAbsent(dir, k -> new ArrayList<>()).add(quad(row, this.particle));
                }
            }
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction direction, RandomSource random)
        {
            return direction == null ? List.of() : this.quads.getOrDefault(direction, List.of());
        }

        @Override
        public boolean useAmbientOcclusion()
        {
            return false;
        }

        @Override
        public boolean isGui3d()
        {
            return this.original.isGui3d();
        }

        @Override
        public boolean usesBlockLight()
        {
            return this.original.usesBlockLight();
        }

        @Override
        public boolean isCustomRenderer()
        {
            return this.original.isCustomRenderer();
        }

        @Override
        public TextureAtlasSprite getParticleIcon()
        {
            return this.particle != null ? this.particle : this.original.getParticleIcon();
        }

        @Override
        public ItemTransforms getTransforms()
        {
            return this.original.getTransforms();
        }

        @Override
        public ItemOverrides getOverrides()
        {
            return this.original.getOverrides();
        }
    }
}
