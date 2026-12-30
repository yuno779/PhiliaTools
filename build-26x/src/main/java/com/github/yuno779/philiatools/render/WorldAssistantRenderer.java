package com.github.yuno779.philiatools.render;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.config.WorldAssistMode;
import com.github.yuno779.philiatools.util.WorldAssistantRange;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import fi.dy.masa.malilib.MaLiLib;
import fi.dy.masa.malilib.interfaces.IRenderer;
import fi.dy.masa.malilib.render.MaLiLibPipelines;
import fi.dy.masa.malilib.render.RenderContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.data.Color4f;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//#if MC<260200
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//#else
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.StagedVertexBuffer;
//#endif
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * 世吞运维助手 穿墙线框渲染器（XRay 风格完整 12 边线框）。
 *
 * <p>只渲染「当前已加载」的区块中命中的方块，跟随玩家视距：区块加载就显示，卸载就消失。
 * 不做持久化、不写盘；所有缓存都是纯内存，退出重进即清空。
 *
 * <p>性能设计完全对标 Advanced XRay 的 {@code OutlineRender} 与 LPC Tools 轻微矿透：
 * <ul>
 *   <li>每个命中区块持有一个持久 GPU 缓冲（MaLiLib {@link RenderContext}，其内部就是
 *       XRay 那套 upload/drawPost 持久 VBO）。只在区块首次扫描、方块变化、区块进出时重建
 *       该区块的缓冲，其余每帧只做一次 drawPost——这正是 XRay 开大范围几乎零开销的原因。</li>
 *   <li>顶点存「区块内局部坐标」(0~15)，配合每帧更新的 offset = 区块原点 - camPos。
 *       着色器执行 ModelView * (顶点 + offset)，等价于相机相对坐标，既持久又规避大坐标
 *       float 精度问题（XRay 的 translate(区块原点 - camPos) 是同一手法）。</li>
 *   <li>扫描：以玩家所在区块为中心向外，按切比雪夫距离排序，每帧在固定时间预算内扫描一小批，
 *       避免单帧尖峰。</li>
 *   <li>不做 CPU 侧视锥剔除：XRay / LPC 都不做，交给 GPU 丢弃视野外顶点。之前的
 *       frustum.isVisible 剔除在 world-last 回调时机状态不对，会误剔除全部框。</li>
 * </ul>
 *
 * <p>方块变化由 mixin 实时增删命中集合并标记对应区块 dirty，下一帧只重建那一个区块的缓冲。
 */
public class WorldAssistantRenderer implements IRenderer
{
    /** 线框渲染名称。 */
    private static final Supplier<String> RENDER_NAME = () -> "philiatools_world_assist";

    /**
     * 线框模式的面片管线（穿墙、无深度、无剔除）。粗细可调的棱必须用四边形面片绘制：
     * 现代 OpenGL 核心配置把 glLineWidth 锁死为 1 像素，MaLiLib 线段 shader 中的
     * LineWidth 只作用于 gl_PointSize（圆点），对线段无效，所以 GL_LINES 的粗细滑块
     * 一直是摆设。改用面片后棱宽由顶点实际几何决定，滑块才真正生效。
     */
//#if MC>=260400
//$$    // MaLiLib 0.31.0 把 MASA_NO_DEPTH_NO_CULL 改名为 TRANSLUCENT_NO_DEPTH。
//$$    private static final com.mojang.blaze3d.pipeline.RenderPipeline OUTLINE_PIPELINE =
//$$            MaLiLibPipelines.POSITION_COLOR_TRANSLUCENT_NO_DEPTH;
//#elseif MC>=260300
    private static final com.mojang.renderpearl.api.pipeline.RenderPipeline OUTLINE_PIPELINE =
            MaLiLibPipelines.POSITION_COLOR_MASA_NO_DEPTH_NO_CULL;
//#else
//$$    private static final com.mojang.blaze3d.pipeline.RenderPipeline OUTLINE_PIPELINE =
//$$            MaLiLibPipelines.POSITION_COLOR_MASA_NO_DEPTH_NO_CULL;
//#endif

    /**
     * 方块模式用的实心面管线：LEQUAL 深度测试 + 多边形深度偏移，根治贴面 z-fighting。
     */
//#if MC>=260400
//$$    private static final com.mojang.blaze3d.pipeline.RenderPipeline BLOCK_FACE_PIPELINE =
//$$            MaLiLibPipelines.POSITION_COLOR_MASA_LEQUAL_DEPTH_OFFSET_1;
//#elseif MC>=260300
    private static final com.mojang.renderpearl.api.pipeline.RenderPipeline BLOCK_FACE_PIPELINE =
            MaLiLibPipelines.POSITION_COLOR_MASA_LEQUAL_DEPTH_OFFSET_1;
//#else
//$$    private static final com.mojang.blaze3d.pipeline.RenderPipeline BLOCK_FACE_PIPELINE =
//$$            MaLiLibPipelines.POSITION_COLOR_MASA_LEQUAL_DEPTH_OFFSET_1;
//#endif

    /** 方块模式的绿框颜色：与挖掘助手材质黑曜石外框一致的纯绿。 */
    private static final Color4f BLOCK_FRAME_COLOR = new Color4f(0.0F, 1.0F, 0.0F, 1.0F);

    /**
     * 材质纹理的像素基准：16 像素。线框粗细选项的数值按 16 像素纹理解释，
     * 即数值 2 对应 2/16 = 0.125 的边宽比例。仅线框模式使用。
     */
    private static final float TEXTURE_PIXEL_BASE = 16.0F;

    /**
     * 方块模式绿框宽度，取挖掘助手材质 16 像素纹理里 2 像素绿边的比例（2/16）。
     * 这是最初版本的实现形式：绿框宽度固定，不随线框粗细选项变化。
     */
    private static final float BLOCK_FRAME_RATIO = 2.0F / 16.0F;

    /** 绕 X 轴旋转 45° 的正余弦（顶部斜置小方块与材质包模型一致）。 */
    private static final float MARKER_COS45 = 0.70710678F;
    private static final float MARKER_SIN45 = 0.70710678F;

    /** 顶部小方块的边长，单位为方块边长的比例。材质模型元素为 4~12（8/16 = 0.5）。 */
    private static final float MARKER_SIZE_RATIO = 8.0F / 16.0F;

    /** 顶部小方块中心相对命中方块底部的高度（格）。材质模型旋转后中心落在 y≈6.5 格。 */
    private static final float MARKER_HEIGHT_BLOCKS = 6.5F;

    /** 每帧用于扫描区块的时间预算（纳秒）。 */
    private static final long SCAN_BUDGET_NANOS = 3_000_000L;

    /** 以玩家为中心的扫描半径上限（区块）。 */
    private static final int SCAN_RADIUS = 96;

    /** 清理已卸载区块的间隔（毫秒）。 */
    private static final long CLEANUP_INTERVAL_MS = 500L;

    /** 队列耗尽后重新发现新加载区块的最短间隔（毫秒）。 */
    private static final long REBUILD_INTERVAL_MS = 2000L;

    /** 单个区块的持久渲染缓存。 */
    private static final class ChunkCache
    {
        final RenderContext ctx;
        /** 该缓存创建时绑定的绘制管线；与模式一一对应，切换模式会整体重建。 */
        final Object pipeline;
        final Set<BlockPos> hits = new HashSet<>();
        /** 仅由下落方块预警产生的命中，方块变化时按整列替换用；与基础命中互斥。 */
        final Set<BlockPos> fallingHits = new HashSet<>();
        boolean dirty = true;
        boolean uploaded = false;

        /**
         * 扫描该缓存时读取的区块实例（Bobby 等超视距模组会在假区块与真实区块之间替换实例）。
         * 用弱引用避免拖住已卸载区块；实例一旦变化说明区块被整体重载，需要重扫。
         */
        final WeakReference<LevelChunk> sourceChunk;

        ChunkCache(LevelChunk source, Object pipeline)
        {
            this.pipeline = pipeline;
//#if MC>=260400
//$$         this.ctx = new RenderContext(RENDER_NAME, (com.mojang.blaze3d.pipeline.RenderPipeline) pipeline, 0);
//#elseif MC>=260300
            this.ctx = new RenderContext(RENDER_NAME, (com.mojang.renderpearl.api.pipeline.RenderPipeline) pipeline, 0);
//#elseif MC>=260200
//$$         this.ctx = new RenderContext(RENDER_NAME, (com.mojang.blaze3d.pipeline.RenderPipeline) pipeline, 0);
//#else
//$$         this.ctx = new RenderContext(RENDER_NAME, (com.mojang.blaze3d.pipeline.RenderPipeline) pipeline);
//#endif
            this.sourceChunk = new WeakReference<>(source);
        }

        void release()
        {
            try
            {
                this.ctx.close();
            }
            catch (Exception ignored)
            {
                // close() 声明了受检异常，忽略。
            }
        }
    }

    private final Map<Long, ChunkCache> chunkCaches = new ConcurrentHashMap<>();

    /** 以玩家为中心、按距离排序的待扫描区块坐标（ChunkPos.pack）。 */
    private final List<Long> scanQueue = new ArrayList<>();
    private int scanIndex;
    private int anchorCx = Integer.MIN_VALUE;
    private int anchorCz = Integer.MIN_VALUE;
    private String queueConfigKey = "";
    private long lastRebuildMs = -1L;
    private long lastCleanupMs = -1L;

    private int chunkMinX;
    private int chunkMaxX;
    private int chunkMinZ;
    private int chunkMaxZ;

    private ClientLevel lastLevel;
    private String lastConfigKey = "";

    /** 当前注册的渲染器实例，供方块变化 mixin 回调使用。 */
    private static WorldAssistantRenderer activeInstance;

    /** 最近一帧生效的筛选条件，供方块变化回调判断新状态是否仍命中。 */
    private WorldAssistantRange activeRange = WorldAssistantRange.parse("");
    private boolean activeFluids;
    private boolean activeTrench;
    private Set<Block> activeSelected = new HashSet<>();
    private boolean activeFallingWarning;
    private int activeFallingHeight;

    /** 管线按模式选取，供重建缓存时传入。 */
    private static Object pipelineFor(WorldAssistMode mode)
    {
        return mode.isBlock() ? BLOCK_FACE_PIPELINE : OUTLINE_PIPELINE;
    }

    public WorldAssistantRenderer()
    {
        activeInstance = this;
    }

    /** 方块状态变化回调（由 WorldAssistantBlockChangeMixin 调用）。 */
    public static void onBlockChanged(Level level, BlockPos pos, BlockState newState)
    {
        WorldAssistantRenderer inst = activeInstance;
        Minecraft mc = Minecraft.getInstance();
        if (inst == null || level == null || level != mc.level ||
            !Configs.Features.WORLD_ASSIST.getBooleanValue())
        {
            return;
        }
        inst.handleBlockChange(pos, newState);
    }

    /** 实时更新单个变化方块的命中记录，只标记对应区块 dirty。 */
    private void handleBlockChange(BlockPos pos, BlockState newState)
    {
        WorldAssistantRange range = this.activeRange;
        if (!range.valid || !inSearchArea(pos.getX(), pos.getY(), pos.getZ(), range, this.activeTrench))
        {
            return;
        }

        long key = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
        ChunkCache cache = this.chunkCaches.get(key);
        if (cache == null)
        {
            // 该区块尚未被扫描，原始扫描会读取到最新状态，无需处理。
            return;
        }

        BlockPos snapshot = pos.immutable();
        boolean changed;
        if (matchesBaseState(newState, this.activeSelected, this.activeFluids))
        {
            changed = cache.hits.add(snapshot);
        }
        else
        {
            changed = cache.hits.remove(snapshot);
        }

        // 预警按连续竖直柱判定，单个方块变化可能让整柱跨过阈值，
        // 因此重算该 (x, z) 列在范围内的预警段，只替换这一列的预警命中。
        if (this.activeFallingWarning)
        {
            changed |= refreshFallingColumn(cache, pos.getX(), pos.getZ(), range,
                                            this.activeTrench, this.activeFallingHeight);
        }
        if (changed)
        {
            cache.dirty = true;
        }
    }

    /** 重算单列预警段，并同步该列在缓存中的预警命中；返回是否发生变化。 */
    private boolean refreshFallingColumn(ChunkCache cache, int x, int z,
                                         WorldAssistantRange range, boolean trench,
                                         int fallingHeight)
    {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            return false;
        }

        List<BlockPos> oldHits = new ArrayList<>();
        for (BlockPos p : cache.fallingHits)
        {
            if (p.getX() == x && p.getZ() == z)
            {
                oldHits.add(p);
            }
        }
        List<BlockPos> newHits = collectFallingColumnHits(level, x, z, range,
                                                          trench, fallingHeight);
        boolean changed = false;
        for (BlockPos p : oldHits)
        {
            if (!newHits.contains(p))
            {
                cache.hits.remove(p);
                cache.fallingHits.remove(p);
                changed = true;
            }
        }
        for (BlockPos p : newHits)
        {
            // 仅在原先未被基础规则命中时加入，避免两套命中来源互相覆盖。
            if (cache.hits.add(p))
            {
                cache.fallingHits.add(p);
                changed = true;
            }
        }
        return changed;
    }

    /** 当前帧的渲染参数，由 {@link #prepareFrame()} 计算，绘制阶段只读。 */
    private static final class RenderData
    {
        final ClientLevel level;
        final WorldAssistMode mode;
        final Color4f color;
        final float lineWidth;
        final Vec3 camPos;

        RenderData(ClientLevel level, WorldAssistMode mode, Color4f color,
                   float lineWidth, Vec3 camPos)
        {
            this.level = level;
            this.mode = mode;
            this.color = color;
            this.lineWidth = lineWidth;
            this.camPos = camPos;
        }
    }

    /** 轻量读取当前模式，用于决定本帧由哪个回调负责扫描与绘制。 */
    private static WorldAssistMode currentMode()
    {
        return (WorldAssistMode) Configs.Features.WORLD_ASSIST_MODE.getOptionListValue();
    }

    /**
     * 方块模式绘制入口，由 {@code WorldAssistantFinalPassMixin} 在主渲染
     * 透明几何（水/玻璃）渲染之前调用。此时墙的深度已写入（挡框）、水未绘制（不挡框），
     * 仍处主渲染执行期、绘制落 main target，无额外开销。由 mixin 静态转发调用。
     */
    public static void onRenderWorldFinal()
    {
        WorldAssistantRenderer inst = activeInstance;
        if (inst == null || !currentMode().isBlock())
        {
            return;
        }
        RenderData data = inst.prepareFrame();
        if (data == null)
        {
            return;
        }
        inst.drawTexturedMarkers(data.level, data.camPos);
        inst.drawOutlines(data.color, data.lineWidth, data.camPos, data.mode);
    }

    /** 线框模式：保持穿墙无深度，仍在 world-last 绘制，时机未改动。 */
    @Override
//#if MC>=260300
    public void onRenderWorldLast(RenderTarget target,
                                  net.minecraft.client.renderer.state.level.CameraRenderState cameraState,
                                  Frustum frustum, RenderBuffers renderBuffers,
                                  com.mojang.renderpearl.api.buffers.GpuBufferSlice gameTime,
                                  org.joml.Vector4f fogColor, ProfilerFiller profiler)
//#else
//$$ public void onRenderWorldLast(RenderTarget target, org.joml.Matrix4fc projectionMatrix,
//$$                               net.minecraft.client.renderer.state.level.CameraRenderState cameraState,
//$$                               Frustum frustum, RenderBuffers renderBuffers,
//$$                               com.mojang.blaze3d.buffers.GpuBufferSlice gameTime,
//$$                               org.joml.Vector4f fogColor, ProfilerFiller profiler)
//#endif
    {
        if (!currentMode().isWireframe())
        {
            return;
        }
        RenderData data = prepareFrame();
        if (data == null)
        {
            return;
        }
        drawOutlines(data.color, data.lineWidth, data.camPos, data.mode);
    }

    /**
     * 解析配置、更新区块扫描与缓存，产出本帧渲染参数，不执行任何绘制。
     */
    private RenderData prepareFrame()
    {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;

        if (level == null || mc.player == null)
        {
            return null;
        }
        if (!Configs.Features.WORLD_ASSIST.getBooleanValue())
        {
            clearAll();
            return null;
        }

        WorldAssistantRange range = WorldAssistantRange.parse(
                Configs.Features.WORLD_ASSIST_RANGE.getStringValue());
        if (!range.valid)
        {
            clearAll();
            return null;
        }

        boolean fluids = Configs.Features.WORLD_ASSIST_FLUIDS.getBooleanValue();
        boolean trench = Configs.Features.WORLD_ASSIST_TRENCH.getBooleanValue();
        boolean fallingWarning = Configs.Features.WORLD_ASSIST_FALLING_WARNING.getBooleanValue();
        int fallingHeight = Configs.Features.WORLD_ASSIST_FALLING_HEIGHT.getIntegerValue();
        WorldAssistMode mode = (WorldAssistMode) Configs.Features.WORLD_ASSIST_MODE.getOptionListValue();
        // 穿墙高亮线框必须始终可见：强制不透明 alpha，避免配置中的 alpha=0
        // （例如被颜色选择器保存成 "#00RRGGBB" 8 位 ARGB）导致线框完全透明而看不见。
        Color4f configured = Configs.Features.WORLD_ASSIST_COLOR.getColor();
        Color4f color = configured.a >= 1.0F ? configured : configured.withAlpha(1.0F);
        float lineWidth = (float) Configs.Features.WORLD_ASSIST_LINE_WIDTH.getDoubleValue();

        List<BlockState> blockList = Configs.Features.WORLD_ASSIST_BLOCKS.getBlockStates();
        Set<Block> selected = new HashSet<>();
        for (BlockState state : blockList)
        {
            selected.add(state.getBlock());
        }
        if (selected.isEmpty() && !fluids && !fallingWarning)
        {
            clearAll();
            return null;
        }

        this.activeRange = range;
        this.activeFluids = fluids;
        this.activeTrench = trench;
        this.activeSelected = selected;
        this.activeFallingWarning = fallingWarning;
        this.activeFallingHeight = fallingHeight;

        String configKey = buildConfigKey(range, fluids, trench, blockList, mode, lineWidth,
                                          fallingWarning, fallingHeight);
        if (level != this.lastLevel || !configKey.equals(this.lastConfigKey))
        {
            clearAll();
            this.lastLevel = level;
            this.lastConfigKey = configKey;
            this.lastCleanupMs = -1L;
            this.lastRebuildMs = -1L;
            computeChunkBounds(range, trench);
        }

        long now = System.currentTimeMillis();
        if (this.lastCleanupMs < 0L || now - this.lastCleanupMs >= CLEANUP_INTERVAL_MS)
        {
            cleanupUnloaded(level);
            // 跟随清理周期检测区块实例替换（Bobby 假区块 ↔ 真实区块），
            // 避免每帧遍历全部缓存带来的开销；玩家回来后最多半秒即可同步。
            reconcileChangedChunks(level, range, fluids, trench, selected, mode,
                                   fallingWarning, fallingHeight);
            this.lastCleanupMs = now;
        }

        BlockPos playerPos = mc.player.blockPosition();
        int pcx = playerPos.getX() >> 4;
        int pcz = playerPos.getZ() >> 4;
        if (shouldRebuildQueue(pcx, pcz, configKey, now))
        {
            rebuildQueue(pcx, pcz);
            this.lastRebuildMs = now;
        }
        scanBudgetFrame(level, range, fluids, trench, selected, mode,
                        fallingWarning, fallingHeight);

        return new RenderData(level, mode, color, lineWidth, RenderUtils.camPos());
    }

    /** 清空所有缓存与扫描状态，释放 GPU 缓冲。 */
    private void clearAll()
    {
        for (ChunkCache cache : this.chunkCaches.values())
        {
            cache.release();
        }
        this.chunkCaches.clear();
        this.scanQueue.clear();
        this.scanIndex = 0;
        this.anchorCx = Integer.MIN_VALUE;
        this.anchorCz = Integer.MIN_VALUE;
        this.lastRebuildMs = -1L;
    }

    /** 计算框选范围（侧沟模式下水平外扩 1 格）对应的区块边界。 */
    private void computeChunkBounds(WorldAssistantRange range, boolean trench)
    {
        int minX = trench ? range.minX - 1 : range.minX;
        int maxX = trench ? range.maxX + 1 : range.maxX;
        int minZ = trench ? range.minZ - 1 : range.minZ;
        int maxZ = trench ? range.maxZ + 1 : range.maxZ;
        this.chunkMinX = minX >> 4;
        this.chunkMaxX = maxX >> 4;
        this.chunkMinZ = minZ >> 4;
        this.chunkMaxZ = maxZ >> 4;
    }

    private boolean shouldRebuildQueue(int pcx, int pcz, String configKey, long now)
    {
        if (this.scanQueue.isEmpty())
        {
            return true;
        }
        if (Math.abs(pcx - this.anchorCx) > 1 || Math.abs(pcz - this.anchorCz) > 1)
        {
            return true;
        }
        if (!configKey.equals(this.queueConfigKey))
        {
            return true;
        }
        return this.scanIndex >= this.scanQueue.size() &&
               now - this.lastRebuildMs >= REBUILD_INTERVAL_MS;
    }

    /** 以玩家所在区块为中心生成待扫描队列，按到玩家的切比雪夫距离排序。 */
    private void rebuildQueue(int pcx, int pcz)
    {
        List<long[]> byDistance = new ArrayList<>();
        int minCx = Math.max(pcx - SCAN_RADIUS, this.chunkMinX);
        int maxCx = Math.min(pcx + SCAN_RADIUS, this.chunkMaxX);
        int minCz = Math.max(pcz - SCAN_RADIUS, this.chunkMinZ);
        int maxCz = Math.min(pcz + SCAN_RADIUS, this.chunkMaxZ);

        for (int cx = minCx; cx <= maxCx; cx++)
        {
            for (int cz = minCz; cz <= maxCz; cz++)
            {
                long key = ChunkPos.pack(cx, cz);
                if (this.chunkCaches.containsKey(key))
                {
                    continue;
                }
                int dist = Math.max(Math.abs(cx - pcx), Math.abs(cz - pcz));
                byDistance.add(new long[] { dist, key });
            }
        }
        byDistance.sort((a, b) -> Long.compare(a[0], b[0]));

        this.scanQueue.clear();
        for (long[] entry : byDistance)
        {
            this.scanQueue.add(entry[1]);
        }
        this.scanIndex = 0;
        this.anchorCx = pcx;
        this.anchorCz = pcz;
        this.queueConfigKey = this.lastConfigKey;
    }

    /** 丢弃已卸载或已移出范围的区块缓存，并释放其 GPU 缓冲。 */
    private void cleanupUnloaded(ClientLevel level)
    {
        Iterator<Map.Entry<Long, ChunkCache>> it = this.chunkCaches.entrySet().iterator();
        while (it.hasNext())
        {
            Map.Entry<Long, ChunkCache> entry = it.next();
            long key = entry.getKey();
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            boolean remove = cx < this.chunkMinX || cx > this.chunkMaxX ||
                             cz < this.chunkMinZ || cz > this.chunkMaxZ;
            if (!remove)
            {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                remove = chunk == null || chunk.isEmpty();
            }
            if (remove)
            {
                entry.getValue().release();
                it.remove();
            }
        }
    }

    /**
     * 检测缓存对应的区块实例是否被整体替换（Bobby 假区块 ↔ 真实区块）。
     *
     * <p>Bobby 超视距时，玩家离开后真实区块被换成像区块；若期间服务端发生了方块变化，
     * 玩家回来真实区块重新加载时走的是整块替换，不会逐方块触发 setBlockState，
     * 所以 mixin 收不到通知、旧缓存也不会更新。这里对比当前实例与扫描时的实例，
     * 一旦发现不同就丢弃旧 VBO、立即按当前实例重扫，使框同步到最新状态。
     */
    private void reconcileChangedChunks(ClientLevel level, WorldAssistantRange range,
                                        boolean fluids, boolean trench, Set<Block> selected,
                                        WorldAssistMode mode, boolean fallingWarning,
                                        int fallingHeight)
    {
        if (this.chunkCaches.isEmpty())
        {
            return;
        }

        // 先收集变化的 key，遍历结束后再改 map，避免在遍历中修改 ConcurrentHashMap。
        List<Long> changed = new ArrayList<>();
        for (Map.Entry<Long, ChunkCache> entry : this.chunkCaches.entrySet())
        {
            long key = entry.getKey();
            ChunkCache cache = entry.getValue();
            LevelChunk scanned = cache.sourceChunk.get();
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            LevelChunk current = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);

            // 扫描实例已被回收、或当前实例与扫描时不同（Bobby 假区块 ↔ 真实区块替换），
            // 都说明旧缓存已失效，需要丢弃重扫。
            if (scanned == null || current != scanned)
            {
                changed.add(key);
            }
        }

        for (long key : changed)
        {
            ChunkCache old = this.chunkCaches.remove(key);
            if (old != null)
            {
                old.release();
            }

            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
            // 区块此刻有效才重扫并放回；已卸载的区块不放回，让框消失，
            // 后续的 rebuildQueue 会在它重新加载时再次扫描。
            if (chunk != null && !chunk.isEmpty())
            {
                ChunkCache fresh = new ChunkCache(chunk, pipelineFor(mode));
                Set<BlockPos> falling = new HashSet<>();
                fresh.hits.addAll(scanChunk(chunk, cx, cz, range, fluids, trench, selected,
                                            fallingWarning, fallingHeight, falling));
                fresh.fallingHits.addAll(falling);
                this.chunkCaches.put(key, fresh);
            }
        }
    }

    /** 在时间预算内扫描队列里的一小批区块。 */
    private void scanBudgetFrame(ClientLevel level, WorldAssistantRange range, boolean fluids,
                                 boolean trench, Set<Block> selected, WorldAssistMode mode,
                                 boolean fallingWarning, int fallingHeight)
    {
        long deadline = System.nanoTime() + SCAN_BUDGET_NANOS;
        while (this.scanIndex < this.scanQueue.size() && System.nanoTime() < deadline)
        {
            long key = this.scanQueue.get(this.scanIndex++);
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            if (this.chunkCaches.containsKey(key))
            {
                continue;
            }
            // 第 4 参 false：未加载时返回 null，Bobby 会在此处注入其虚拟区块。
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk == null || chunk.isEmpty())
            {
                continue;
            }
            Set<BlockPos> falling = new HashSet<>();
            Set<BlockPos> hits = scanChunk(chunk, cx, cz, range, fluids, trench, selected,
                                           fallingWarning, fallingHeight, falling);
            ChunkCache cache = new ChunkCache(chunk, pipelineFor(mode));
            cache.hits.addAll(hits);
            cache.fallingHits.addAll(falling);
            cache.dirty = true;
            this.chunkCaches.put(key, cache);
        }
    }

    /**
     * 方块模式：为顶部标记绘制「实心、带方块原本材质」的小方块。
     *
     * <p>直接走游戏原版的方块渲染管线 {@code BlockRenderDispatcher.renderSingleBlock}，
     * 因此贴图、方块颜色、光照贴图、光影模组等都自动生效，正是材质包 highlight_cube 模型里
     * 那个斜置小方块的效果；不手动采样贴图、不改任何贴图图片。几何与材质包一致：中心在方块
     * 上方约 6.5 格、边长 0.5 格、绕 X 轴旋转 45°。外圈绿框仍由 {@link #drawOutlines} 叠加。
     *
     * <p>每帧即时渲染（不进持久 VBO），因为原版方块渲染需要动态的光照/材质状态；命中数量
     * 受扫描范围限制。
     */
    private void drawTexturedMarkers(ClientLevel level, Vec3 camPos)
    {
        if (this.chunkCaches.isEmpty())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        PoseStack pose = new PoseStack();
        double ox = camPos.x;
        double oy = camPos.y;
        double oz = camPos.z;

        //#if MC<260200
        //$$ // 26.1：MultiBufferSource 仍在，直接走 tesselateBlock + putBakedQuad。
        //$$ MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        //$$ VertexConsumer consumer = bufferSource.getBuffer(RenderTypes.solidMovingBlock());
        //#else
        // 26.2+：MultiBufferSource 已移除，改用原版 StagedVertexBuffer 收集顶点再提交。
        // 原版 RenderTypes.solidMovingBlock() 绑定运行时方块图集与光照贴图，
        // 因此纹理/光影/材质包自动生效（MaLiLib 静态纹理管线做不到动态 atlas）。
        RenderType renderType = RenderTypes.solidMovingBlock();
        StagedVertexBuffer staged = new StagedVertexBuffer(() -> "philiatools_marker", 256 * 1024);
        StagedVertexBuffer.Draw draw = staged.appendDraw(renderType.format(), renderType.primitiveTopology());
        VertexConsumer consumer = staged.getVertexBuilder(draw);
        //#endif

        BlockStateModelSet modelSet = mc.getModelManager().getBlockStateModelSet();
        ModelBlockRenderer modelRenderer = new ModelBlockRenderer(false, false, mc.getBlockColors());
        BlockPos zero = BlockPos.ZERO;

        final VertexConsumer out = consumer;
        BlockQuadOutput output = new BlockQuadOutput()
        {
            @Override
            public void put(float x, float y, float z,
                            net.minecraft.client.resources.model.geometry.BakedQuad quad,
                            QuadInstance instance)
            {
                PoseStack.Pose p = pose.last();
                p.translate(x, y, z);
                out.putBakedQuad(p, quad, instance);
            }
        };

        for (ChunkCache cache : this.chunkCaches.values())
        {
            if (!cache.uploaded)
            {
                continue;
            }
            for (BlockPos pos : cache.hits)
            {
                BlockState state = level.getBlockState(pos);
                if (state.isAir())
                {
                    continue;
                }
                BlockStateModel model = modelSet.get(state);
                if (model == null)
                {
                    continue;
                }

                pose.pushPose();
                // 相机相对坐标：先在 double 域减去 camPos 再转 float，规避大坐标精度损失。
                pose.translate(
                        (float) (pos.getX() - ox) + 0.5F,
                        (float) (pos.getY() - oy) + MARKER_HEIGHT_BLOCKS,
                        (float) (pos.getZ() - oz) + 0.5F);
                //#if MC>=260300
                pose.rotateDegrees(Axis.XP, 45.0F);
                //#else
                //$$ pose.mulPose(Axis.XP.rotationDegrees(45.0F));
                //#endif
                pose.scale(MARKER_SIZE_RATIO, MARKER_SIZE_RATIO, MARKER_SIZE_RATIO);
                pose.translate(-0.5F, -0.5F, -0.5F);

                modelRenderer.tesselateBlock(output, 0.0F, 0.0F, 0.0F,
                        BlockAndTintGetter.EMPTY, zero, state, model, 0L);
                pose.popPose();
            }
        }

        //#if MC<260200
        //$$ bufferSource.endBatch();
        //#else
        staged.upload();
        PreparedRenderType prepared = renderType.prepare();
        StagedVertexBuffer.ExecuteInfo info = staged.getExecuteInfo(draw);
        //#if MC>=260300
        if (info != null)
        {
            // 26.3/26.4 需要显式创建 RenderPass 提交绘制。
            com.mojang.renderpearl.api.device.GpuDevice device = RenderSystem.getDevice();
            com.mojang.blaze3d.pipeline.RenderTarget target = fi.dy.masa.malilib.render.RenderUtils.mainTarget();
            com.mojang.renderpearl.api.commands.CommandEncoder encoder = device.createCommandEncoder();
            //#if MC>=260400
//$$         try (com.mojang.renderpearl.api.commands.RenderPass pass = encoder.createRenderPass(
//$$                 () -> "philiatools_marker", net.minecraft.client.renderer.RenderPassLayouts.COLOR_DEPTH,
//$$                 target.getColorTextureView(), java.util.Optional.empty(),
//$$                 target.getDepthTextureView(), java.util.OptionalDouble.empty()))
//$$         {
//$$             prepared.drawFromBuffer(info, pass);
//$$         }
            //#else
            try (com.mojang.renderpearl.api.commands.RenderPass pass = encoder.createRenderPass(
                    () -> "philiatools_marker",
                    target.getColorTextureView(), java.util.Optional.empty(),
                    target.getDepthTextureView(), java.util.OptionalDouble.empty()))
            {
                prepared.drawFromBuffer(info, pass);
            }
            //#endif
        }
        //#else
        //$$ // 26.2 的 drawFromBuffer 内部用 RenderSystem 老路径自动绘制，无需 RenderPass。
        //$$ prepared.drawFromBuffer(info);
        //#endif
        staged.close();
        //#endif
    }

    /**
     * 绘制全部区块的线框。dirty 的区块重建持久 VBO（顶点为区块局部坐标），随后每个已上传
     * 区块把「区块原点 - camPos」的平移压入 ModelViewStack 再 drawPost（Advanced XRay 的做法）。
     *
     * <p>注意：MaLiLib 的线框 shader（position_color_lines.vsh / core/rendertype_lines）只计算
     * {@code ModelViewMat * Position}，不会使用 UBO 的 ModelOffset 字段。因此绝不能用
     * {@code ctx.offset()} 来平移——那样顶点会停留在世界原点附近而完全不可见。必须像 XRay
     * 一样把平移烘焙进 ModelView 矩阵：{@code ModelViewStack.translate(origin - camPos)}。
     * 局部顶点 + 该平移 = 相机相对坐标，位置正确且规避大坐标 float 精度问题。
     *
     * <p>每帧只做「push/translate + drawPost + pop」，不重建任何未变化区块的顶点。
     */
    private void drawOutlines(Color4f color, float lineWidth, Vec3 camPos, WorldAssistMode mode)
    {
        if (this.chunkCaches.isEmpty())
        {
            return;
        }

        // 关键：先在 double 域算完「方块坐标 - 相机坐标」再转 float。
        // camPos 在 3e7 量级时 float 的 ULP 已达 2 格，先把 camPos 强转 float 会
        // 丢失小数部分（实测 camPos.x=29999352.158 → 29999352.0，误差 0.158 格，
        // 且随移动跳变），导致线框偏移方向随视角变化。区块原点本身是整数、可精确
        // 转 float，因此用 double 做减法、float 承载结果即可消除该误差。
        double ox = camPos.x;
        double oy = camPos.y;
        double oz = camPos.z;

        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        for (Map.Entry<Long, ChunkCache> entry : this.chunkCaches.entrySet())
        {
            ChunkCache cache = entry.getValue();

            if (cache.dirty)
            {
                rebuildChunkVbo(cache, color, lineWidth, mode);
                cache.dirty = false;
            }
            if (!cache.uploaded)
            {
                continue;
            }

            long key = entry.getKey();
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);

            // 平移 = 区块原点 - 相机位置；顶点是区块内局部坐标(0~15)，
            // 二者相加 = 相机相对坐标，与 XRay 的 matrix4fStack.translate(...) 完全一致。
            modelView.pushMatrix();
            // double 减法后再转 float：结果已是相机相对的小坐标（几十格内），
            // float 在此范围精度充足，不会再丢失小数。
            modelView.translate(
                    (float) ((cx << 4) - ox),
                    (float) -oy,
                    (float) ((cz << 4) - oz));

            try
            {
                // useColor=false：顶点自带颜色；useOffset=false：线框 shader 不用 ModelOffset。
                cache.ctx.drawPost(null, false, false);
            }
            catch (Exception e)
            {
                MaLiLib.LOGGER.error("PhiliaTools outline drawPost failed: {}",
                        e.getLocalizedMessage());
            }
            finally
            {
                modelView.popMatrix();
            }
        }
    }

    /**
     * 重建单个区块的持久 VBO：顶点写成区块内局部坐标。
     * 两种模式都用面片（四边形）绘制，粗细由顶点几何直接决定，滑块才真正生效——
     * GL_LINES 在现代 OpenGL 下线宽被锁死为 1 像素，MaLiLib 的线段 shader 也只把
     * LineWidth 当作点大小，对线段无效。
     */
    private void rebuildChunkVbo(ChunkCache cache, Color4f color, float lineWidth,
                                 WorldAssistMode mode)
    {
        if (cache.hits.isEmpty())
        {
            cache.uploaded = false;
            // 释放可能存在的旧缓冲（例如方块被挖光）。
            cache.ctx.reset();
            return;
        }

        // 区块原点用于把绝对坐标转成局部坐标；由 hits 中第一个方块推导
        // （同一区块内所有方块的 cx/cz 相同）。
        BlockPos first = cache.hits.iterator().next();
        int originX = (first.getX() >> 4) << 4;
        int originZ = (first.getZ() >> 4) << 4;

        try
        {
//#if MC>=260400
//$$         BufferBuilder builder = cache.ctx.start(RENDER_NAME, (com.mojang.blaze3d.pipeline.RenderPipeline) cache.pipeline, 0);
//#elseif MC>=260300
            BufferBuilder builder = cache.ctx.start(RENDER_NAME, (com.mojang.renderpearl.api.pipeline.RenderPipeline) cache.pipeline, 0);
//#elseif MC>=260200
//$$         BufferBuilder builder = cache.ctx.start(RENDER_NAME, (com.mojang.blaze3d.pipeline.RenderPipeline) cache.pipeline, 0);
//#else
//$$         BufferBuilder builder = cache.ctx.start(RENDER_NAME, (com.mojang.blaze3d.pipeline.RenderPipeline) cache.pipeline);
//#endif
            if (mode.isBlock())
            {
                // 方块模式：绿边宽度固定为材质里 2/16 的绿边比例，与最初版本一致，
                // 不受线框粗细选项影响。每个命中方块六个面画回字形绿框，中间镂空透出
                // 方块原本的材质；顶部再画一个绕 X 轴旋转 45° 的镂空绿框小方块。
                // 框面严格贴在方块表面（不做几何外扩），共面闪烁交给管线的 depthBias 处理。
                float frame = BLOCK_FRAME_RATIO;
                float markerHalf = MARKER_SIZE_RATIO * 0.5F;
                // 顶部小方块边长只有本体的 MARKER_SIZE_RATIO(0.5) 倍，沿用本体框宽会
                // 因绝对宽度相同而在小方块上占比翻倍、视觉更粗；按边长同比缩小。
                float markerFrame = frame * MARKER_SIZE_RATIO;

                for (BlockPos pos : cache.hits)
                {
                    float x0 = pos.getX() - originX;
                    float y0 = pos.getY();
                    float z0 = pos.getZ() - originZ;

                    addBoxFrame(builder, x0, y0, z0,
                                x0 + 1.0F, y0 + 1.0F, z0 + 1.0F,
                                frame, BLOCK_FRAME_COLOR);

                    // 顶部标记：中心在方块上方约 6.5 格，边长 0.5 格，绕 X 轴旋转 45°，
                    // 与材质包里的斜置小方块一致。
                    float mx = x0 + 0.5F;
                    float my = y0 + MARKER_HEIGHT_BLOCKS;
                    float mz = z0 + 0.5F;
                    addRotatedMarker(builder, mx, my, mz, markerHalf,
                                     markerFrame, BLOCK_FRAME_COLOR);
                }
            }
            else
            {
                // 线框模式：12 条棱用面片画成有厚度的方杆，宽度 = 滑块数值 / 16（格）。
                // 每条棱画两个互相垂直的面片组成十字截面，任意视角下都能看到厚度。
                float half = lineWidth / TEXTURE_PIXEL_BASE * 0.5F;
                for (BlockPos pos : cache.hits)
                {
                    float x0 = pos.getX() - originX;
                    float y0 = pos.getY();
                    float z0 = pos.getZ() - originZ;
                    addBoxEdges(builder, x0, y0, z0,
                                x0 + 1.0F, y0 + 1.0F, z0 + 1.0F, half, color);
                }
            }
            cache.ctx.upload();
            cache.uploaded = true;
        }
        catch (Exception e)
        {
            cache.uploaded = false;
            MaLiLib.LOGGER.error("PhiliaTools outline upload failed: {}",
                    e.getLocalizedMessage());
        }
    }

    /** 写入一个带色顶点。法向轴由 axisN 指定：0=X、1=Y、2=Z，u/v 为面内两轴。 */
    private static void faceVertex(BufferBuilder builder, Color4f color, int axisN,
                                   float n, float u, float v)
    {
        if (axisN == 0)
        {
            builder.addVertex(n, u, v).setColor(color.r, color.g, color.b, color.a);
        }
        else if (axisN == 1)
        {
            builder.addVertex(u, n, v).setColor(color.r, color.g, color.b, color.a);
        }
        else
        {
            builder.addVertex(u, v, n).setColor(color.r, color.g, color.b, color.a);
        }
    }

    /** 在某一面上写入一个四边形，四点以面内 (u,v) 给出。 */
    private static void faceQuad(BufferBuilder builder, Color4f color, int axisN, float n,
                                 float ua, float va, float ub, float vb,
                                 float uc, float vc, float ud, float vd)
    {
        faceVertex(builder, color, axisN, n, ua, va);
        faceVertex(builder, color, axisN, n, ub, vb);
        faceVertex(builder, color, axisN, n, uc, vc);
        faceVertex(builder, color, axisN, n, ud, vd);
    }

    /**
     * 在指定面上画一个「回」字形边框：外框 [u0,u1]×[v0,v1]，四边各留宽 w 的带，中间镂空。
     * 顶点绕序对无剔除管线无影响，只要四点构成矩形即可。
     */
    private static void addFaceFrame(BufferBuilder builder, Color4f color, int axisN, float n,
                                     float u0, float v0, float u1, float v1, float w)
    {
        float uw0 = u0 + w;
        float uw1 = u1 - w;
        float vw0 = v0 + w;
        float vw1 = v1 - w;

        faceQuad(builder, color, axisN, n, u0, v0, u1, v0, u1, vw0, u0, vw0);
        faceQuad(builder, color, axisN, n, u0, vw1, u1, vw1, u1, v1, u0, v1);
        faceQuad(builder, color, axisN, n, u0, vw0, uw0, vw0, uw0, vw1, u0, vw1);
        faceQuad(builder, color, axisN, n, uw1, vw0, u1, vw0, u1, vw1, uw1, vw1);
    }

    /** 给一个轴对齐盒子的六个面都画回字形绿框。坐标均为区块内局部坐标。 */
    private static void addBoxFrame(BufferBuilder builder,
                                    float x0, float y0, float z0,
                                    float x1, float y1, float z1,
                                    float w, Color4f color)
    {
        // 顶/底面：面内轴 u=X, v=Z
        addFaceFrame(builder, color, 1, y1, x0, z0, x1, z1, w);
        addFaceFrame(builder, color, 1, y0, x0, z0, x1, z1, w);
        // 东/西面：面内轴 u=Y, v=Z
        addFaceFrame(builder, color, 0, x0, y0, z0, y1, z1, w);
        addFaceFrame(builder, color, 0, x1, y0, z0, y1, z1, w);
        // 南/北面：面内轴 u=X, v=Y
        addFaceFrame(builder, color, 2, z0, x0, y0, x1, y1, w);
        addFaceFrame(builder, color, 2, z1, x0, y0, x1, y1, w);
    }

    /** 用四个三维顶点写入一个带色四边形（顺序即为绕序）。 */
    private static void addQuad(BufferBuilder builder, Color4f color,
                                float ax, float ay, float az,
                                float bx, float by, float bz,
                                float cx, float cy, float cz,
                                float dx, float dy, float dz)
    {
        builder.addVertex(ax, ay, az).setColor(color.r, color.g, color.b, color.a);
        builder.addVertex(bx, by, bz).setColor(color.r, color.g, color.b, color.a);
        builder.addVertex(cx, cy, cz).setColor(color.r, color.g, color.b, color.a);
        builder.addVertex(dx, dy, dz).setColor(color.r, color.g, color.b, color.a);
    }

    /**
     * 用面片画轴对齐盒子的 12 条棱，形成可调粗细的线框。
     * 每条棱由两个互相垂直的面片组成十字截面，任意视角都能看到厚度。
     * half 为棱的半宽（格）。
     */
    private static void addBoxEdges(BufferBuilder builder,
                                    float x0, float y0, float z0,
                                    float x1, float y1, float z1,
                                    float half, Color4f color)
    {
        // 沿 X 的四条棱：x 变化，y/z 取上下界
        for (int sy = 0; sy < 2; sy++)
        {
            float cy = sy == 0 ? y0 : y1;
            for (int sz = 0; sz < 2; sz++)
            {
                float cz = sz == 0 ? z0 : z1;
                // 面片1：XY 平面（沿 X 延展，宽度在 Y）
                addQuad(builder, color,
                        x0, cy - half, cz, x1, cy - half, cz,
                        x1, cy + half, cz, x0, cy + half, cz);
                // 面片2：XZ 平面（沿 X 延展，宽度在 Z）
                addQuad(builder, color,
                        x0, cy, cz - half, x1, cy, cz - half,
                        x1, cy, cz + half, x0, cy, cz + half);
            }
        }

        // 沿 Y 的四条棱
        for (int sx = 0; sx < 2; sx++)
        {
            float cx = sx == 0 ? x0 : x1;
            for (int sz = 0; sz < 2; sz++)
            {
                float cz = sz == 0 ? z0 : z1;
                // 面片1：XY 平面（沿 Y 延展，宽度在 X）
                addQuad(builder, color,
                        cx - half, y0, cz, cx - half, y1, cz,
                        cx + half, y1, cz, cx + half, y0, cz);
                // 面片2：YZ 平面（沿 Y 延展，宽度在 Z）
                addQuad(builder, color,
                        cx, y0, cz - half, cx, y1, cz - half,
                        cx, y1, cz + half, cx, y0, cz + half);
            }
        }

        // 沿 Z 的四条棱
        for (int sx = 0; sx < 2; sx++)
        {
            float cx = sx == 0 ? x0 : x1;
            for (int sy = 0; sy < 2; sy++)
            {
                float cy = sy == 0 ? y0 : y1;
                // 面片1：XZ 平面（沿 Z 延展，宽度在 X）
                addQuad(builder, color,
                        cx - half, cy, z0, cx - half, cy, z1,
                        cx + half, cy, z1, cx + half, cy, z0);
                // 面片2：YZ 平面（沿 Z 延展，宽度在 Y）
                addQuad(builder, color,
                        cx, cy - half, z0, cx, cy - half, z1,
                        cx, cy + half, z1, cx, cy + half, z0);
            }
        }
    }

    /**
     * 顶部标记：绕 X 轴旋转 45° 的镂空绿框小方块，几何与挖掘助手材质包一致。
     * 中心 (cx,cy,cz)，半边长 half，绿边宽 frame。中间镂空，透出原本材质。
     */
    private static void addRotatedMarker(BufferBuilder builder,
                                         float cx, float cy, float cz,
                                         float half, float frame, Color4f color)
    {
        // 45° 旋转：y' = y·cos - z·sin, z' = y·sin + z·cos（绕中心）
        // 立方体 8 个角点（未旋转的局部坐标 ±half），旋转后相对中心的偏移
        float[][] corner = new float[8][3];
        int idx = 0;
        for (int sx = 0; sx < 2; sx++)
        {
            float lx = (sx == 0 ? -half : half);
            for (int sy = 0; sy < 2; sy++)
            {
                float ly = (sy == 0 ? -half : half);
                for (int sz = 0; sz < 2; sz++)
                {
                    float lz = (sz == 0 ? -half : half);
                    corner[idx][0] = cx + lx;
                    corner[idx][1] = cy + ly * MARKER_COS45 - lz * MARKER_SIN45;
                    corner[idx][2] = cz + ly * MARKER_SIN45 + lz * MARKER_COS45;
                    idx++;
                }
            }
        }

        // 立方体六个面的角点索引（按 sx,sy,sz ∈ {0,1} 编址：i = sx*4+sy*2+sz）
        // 每个面都用「回字形」四边框：由外框四点向内缩 frame 得到内框四点，画四条带。
        addRotatedFaceFrame(builder, color, corner, 4, 6, 7, 5, frame, 0); // +X
        addRotatedFaceFrame(builder, color, corner, 0, 1, 3, 2, frame, 0); // -X
        addRotatedFaceFrame(builder, color, corner, 2, 3, 7, 6, frame, 1); // +Y
        addRotatedFaceFrame(builder, color, corner, 0, 4, 5, 1, frame, 1); // -Y
        addRotatedFaceFrame(builder, color, corner, 1, 5, 7, 3, frame, 2); // +Z
        addRotatedFaceFrame(builder, color, corner, 0, 2, 6, 4, frame, 2); // -Z
    }

    /**
     * 在一个旋转后的四边形面上画回字形边框。四点按绕序给出，axis 仅用于调试标注，
     * 顶点坐标已含旋转，直接写入即可。中间镂空透出原本材质。
     */
    private static void addRotatedFaceFrame(BufferBuilder builder, Color4f color,
                                            float[][] c, int i0, int i1, int i2, int i3,
                                            float frame, int axis)
    {
        float[] p0 = c[i0], p1 = c[i1], p2 = c[i2], p3 = c[i3];
        // 面中心
        float ccx = (p0[0] + p1[0] + p2[0] + p3[0]) * 0.25F;
        float ccy = (p0[1] + p1[1] + p2[1] + p3[1]) * 0.25F;
        float ccz = (p0[2] + p1[2] + p2[2] + p3[2]) * 0.25F;
        // 内框四点 = 外框点向中心按 frame / half 的比例收缩
        // 面边长 = 2*half，单边内缩 frame → 内框缩放系数 = (half - frame)/half
        // 但这里 frame 是相对整个方块边长(1格)的比例，标记自身边长是 markerSize，
        // 调用方已按标记边长换算，这里用传入的 frame 占 half 的比例推导。
        float shrink = innerShrink(frame, p0, p1, p2, p3);
        float q0x = ccx + (p0[0] - ccx) * shrink;
        float q0y = ccy + (p0[1] - ccy) * shrink;
        float q0z = ccz + (p0[2] - ccz) * shrink;
        float q1x = ccx + (p1[0] - ccx) * shrink;
        float q1y = ccy + (p1[1] - ccy) * shrink;
        float q1z = ccz + (p1[2] - ccz) * shrink;
        float q2x = ccx + (p2[0] - ccx) * shrink;
        float q2y = ccy + (p2[1] - ccy) * shrink;
        float q2z = ccz + (p2[2] - ccz) * shrink;
        float q3x = ccx + (p3[0] - ccx) * shrink;
        float q3y = ccy + (p3[1] - ccy) * shrink;
        float q3z = ccz + (p3[2] - ccz) * shrink;

        // 四条边带：外框相邻两点 + 对应内框两点
        addQuad(builder, color, p0[0], p0[1], p0[2], p1[0], p1[1], p1[2],
                q1x, q1y, q1z, q0x, q0y, q0z);
        addQuad(builder, color, p1[0], p1[1], p1[2], p2[0], p2[1], p2[2],
                q2x, q2y, q2z, q1x, q1y, q1z);
        addQuad(builder, color, p2[0], p2[1], p2[2], p3[0], p3[1], p3[2],
                q3x, q3y, q3z, q2x, q2y, q2z);
        addQuad(builder, color, p3[0], p3[1], p3[2], p0[0], p0[1], p0[2],
                q0x, q0y, q0z, q3x, q3y, q3z);
    }

    /** 计算内框相对外框中心的缩放系数，使边框实际宽度为 frame（格）。 */
    private static float innerShrink(float frame, float[] p0, float[] p1,
                                     float[] p2, float[] p3)
    {
        // 取第一条边的长度作为面边长（正方形面）
        float dx = p1[0] - p0[0];
        float dy = p1[1] - p0[1];
        float dz = p1[2] - p0[2];
        float side = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (side <= 0.0F)
        {
            return 0.0F;
        }
        // 内框边长 = side - 2*frame，缩放系数 = 内框边长 / 外框边长
        return Math.max(0.0F, (side - 2.0F * frame) / side);
    }

    /** 扫描单个区块中与范围框相交的部分，返回命中坐标（不可变快照）。 */
    private static Set<BlockPos> scanChunk(LevelChunk chunk, int cx, int cz,
                                           WorldAssistantRange range, boolean fluids,
                                           boolean trench, Set<Block> selected,
                                           boolean fallingWarning, int fallingHeight,
                                           Set<BlockPos> fallingOut)
    {
        int minX = trench ? range.minX - 1 : range.minX;
        int maxX = trench ? range.maxX + 1 : range.maxX;
        int minZ = trench ? range.minZ - 1 : range.minZ;
        int maxZ = trench ? range.maxZ + 1 : range.maxZ;
        int minY = range.minY;
        int maxY = range.maxY;

        int blockMinX = Math.max(minX, cx << 4);
        int blockMaxX = Math.min(maxX, (cx << 4) + 15);
        int blockMinZ = Math.max(minZ, cz << 4);
        int blockMaxZ = Math.min(maxZ, (cz << 4) + 15);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Set<BlockPos> hits = new HashSet<>();

        for (int x = blockMinX; x <= blockMaxX; x++)
        {
            for (int z = blockMinZ; z <= blockMaxZ; z++)
            {
                // 原有筛选：选择方块与含水方块
                for (int y = minY; y <= maxY; y++)
                {
                    if (!inSearchArea(x, y, z, range, trench))
                    {
                        continue;
                    }

                    pos.set(x, y, z);
                    BlockState state = chunk.getBlockState(pos);
                    if (state.isAir())
                    {
                        continue;
                    }

                    if (matchesBaseState(state, selected, fluids))
                    {
                        hits.add(pos.immutable());
                    }
                }

                // 下落方块预警：连续可下落方块柱的高度（格数）达到或超过阈值时，
                // 整柱全部高亮，未达阈值的柱与其余方块不高亮。
                if (fallingWarning)
                {
                    int runStart = -1;
                    for (int y = minY; y <= maxY + 1; y++)
                    {
                        boolean falling = false;
                        if (y <= maxY && inSearchArea(x, y, z, range, trench))
                        {
                            pos.set(x, y, z);
                            falling = isFallingBlock(chunk.getBlockState(pos));
                        }
                        if (falling)
                        {
                            if (runStart < 0)
                            {
                                runStart = y;
                            }
                        }
                        else if (runStart >= 0)
                        {
                            if (y - runStart >= fallingHeight)
                            {
                                for (int fy = runStart; fy < y; fy++)
                                {
                                    BlockPos p = new BlockPos(x, fy, z);
                                    if (hits.add(p))
                                    {
                                        fallingOut.add(p);
                                    }
                                }
                            }
                            runStart = -1;
                        }
                    }
                }
            }
        }
        return hits;
    }

    /** 单列连续可下落方块段；段长达到或超过阈值时整段返回。 */
    private static List<BlockPos> collectFallingColumnHits(ClientLevel level, int x, int z,
                                                            WorldAssistantRange range,
                                                            boolean trench, int fallingHeight)
    {
        List<BlockPos> hits = new ArrayList<>();
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4,
                                                           ChunkStatus.FULL, false);
        if (chunk == null || chunk.isEmpty())
        {
            return hits;
        }

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int runStart = -1;
        for (int y = range.minY; y <= range.maxY + 1; y++)
        {
            boolean falling = false;
            if (y <= range.maxY && inSearchArea(x, y, z, range, trench))
            {
                pos.set(x, y, z);
                falling = isFallingBlock(chunk.getBlockState(pos));
            }
            if (falling)
            {
                if (runStart < 0)
                {
                    runStart = y;
                }
            }
            else if (runStart >= 0)
            {
                if (y - runStart >= fallingHeight)
                {
                    for (int fy = runStart; fy < y; fy++)
                    {
                        hits.add(new BlockPos(x, fy, z));
                    }
                }
                runStart = -1;
            }
        }
        return hits;
    }

    private static String buildConfigKey(WorldAssistantRange r, boolean fluids, boolean trench,
                                         List<BlockState> blockList, WorldAssistMode mode,
                                         float lineWidth, boolean fallingWarning,
                                         int fallingHeight)
    {
        StringBuilder sb = new StringBuilder();
        sb.append(r.minX).append(',').append(r.minY).append(',').append(r.minZ).append(';')
          .append(r.maxX).append(',').append(r.maxY).append(',').append(r.maxZ)
          .append("|f=").append(fluids)
          .append("|t=").append(trench)
          .append("|m=").append(mode.getStringValue())
          .append("|w=").append(lineWidth)
          .append("|fw=").append(fallingWarning)
          .append("|fh=").append(fallingHeight)
          .append("|b=");
        for (BlockState state : blockList)
        {
            sb.append(state.toString()).append(';');
        }
        return sb.toString();
    }

    private static boolean inSearchArea(int x, int y, int z, WorldAssistantRange r, boolean trench)
    {
        return trench ? isOnSideRing(x, y, z, r) : r.contains(x, y, z);
    }

    private static boolean isOnSideRing(int x, int y, int z, WorldAssistantRange r)
    {
        if (y < r.minY || y > r.maxY)
        {
            return false;
        }

        boolean insideX = x >= r.minX && x <= r.maxX;
        boolean insideZ = z >= r.minZ && z <= r.maxZ;
        boolean insideBox = insideX && insideZ;

        boolean withinExpanded =
                x >= r.minX - 1 && x <= r.maxX + 1 &&
                z >= r.minZ - 1 && z <= r.maxZ + 1;

        return withinExpanded && !insideBox;
    }

    private static boolean matchesBaseState(BlockState state, Set<Block> selected, boolean fluids)
    {
        if (selected.contains(state.getBlock()))
        {
            return true;
        }
        return fluids && isWaterBearing(state);
    }

    /** 用原版 Fallable 接口识别可下落方块，只统计活塞可正常推动搬运的类型
     *  （NORMAL / PUSH_ONLY），自动排除一碰即破坏或弹出的钟乳石、硫磺石笋、
     *  冰锥等，不硬编码方块名单。 */
    private static boolean isFallingBlock(BlockState state)
    {
        if (!(state.getBlock() instanceof Fallable))
        {
            return false;
        }
        PushReaction reaction = state.getPistonPushReaction();
//#if MC>=260300
        return reaction == PushReaction.PUSH_PULL || reaction == PushReaction.PUSH;
//#else
//$$     return reaction == PushReaction.NORMAL || reaction == PushReaction.PUSH_ONLY;
//#endif
    }

    /**
     * 只认「含水方块」属性（waterlogged=true），不认流体本身。
     * 这样水源、流水（方块本身就是水）以及水生植物都不会被高亮，
     * 只有台阶、栅栏、活板门等被真正设置为含水的方块才会命中。
     *
     * 另外排除活塞反应为 DESTROY 的含水方块——这类方块（发光地衣、珊瑚、
     * 树叶、蜡烛、灯笼等共 78 种）会被活塞一碰就推掉/破坏，不会卡住世吞，
     * 因此不需要高亮。用活塞反应判定可自动适配各 Minecraft 版本。
     */
    private static boolean isWaterBearing(BlockState state)
    {
        if (!state.hasProperty(BlockStateProperties.WATERLOGGED) ||
            !state.getValue(BlockStateProperties.WATERLOGGED))
        {
            return false;
        }
//#if MC>=260300
        // 活塞一碰即破坏的含水方块（26.3+ 更名 POPPED）不参与高亮。
        return state.getPistonPushReaction() != PushReaction.POPPED;
//#else
//$$     return state.getPistonPushReaction() != PushReaction.DESTROY;
//#endif
    }
}
