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
import com.github.yuno779.philiatools.util.WorldAssistantRange;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;

import fi.dy.masa.malilib.MaLiLib;
import fi.dy.masa.malilib.interfaces.IRenderer;
import fi.dy.masa.malilib.render.MaLiLibPipelines;
import fi.dy.masa.malilib.render.RenderContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.data.Color4f;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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

    /** 无深度、无剔除线框管线（穿墙），与 MaLiLib 官方 renderBlockOutline(renderThrough=true) 相同。 */
//#if MC>=260400
//$$    // MaLiLib 0.31.0 将 MASA_SIMPLE 线框管线改名为 TRANSLUCENT_NO_DEPTH。
//$$    private static final com.mojang.blaze3d.pipeline.RenderPipeline OUTLINE_PIPELINE =
//$$            MaLiLibPipelines.DEBUG_LINES_TRANSLUCENT_NO_DEPTH;
//#elseif MC>=260300
    private static final com.mojang.renderpearl.api.pipeline.RenderPipeline OUTLINE_PIPELINE =
            MaLiLibPipelines.DEBUG_LINES_MASA_SIMPLE_NO_DEPTH_NO_CULL;
//#else
//$$    private static final com.mojang.blaze3d.pipeline.RenderPipeline OUTLINE_PIPELINE =
//$$            MaLiLibPipelines.DEBUG_LINES_MASA_SIMPLE_NO_DEPTH_NO_CULL;
//#endif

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
        final Set<BlockPos> hits = new HashSet<>();
        boolean dirty = true;
        boolean uploaded = false;

        /**
         * 扫描该缓存时读取的区块实例（Bobby 等超视距模组会在假区块与真实区块之间替换实例）。
         * 用弱引用避免拖住已卸载区块；实例一旦变化说明区块被整体重载，需要重扫。
         */
        final WeakReference<LevelChunk> sourceChunk;

        ChunkCache(LevelChunk source)
        {
//#if MC>=260200
            // MaLiLib 0.29.3+ 起 RenderContext 构造器增加顶点格式绑定索引参数；
            // 官方 MaLiLib 对 DEBUG_LINES 管线传入 0（已核对官方字节码）。
            this.ctx = new RenderContext(RENDER_NAME, OUTLINE_PIPELINE, 0);
//#else
//$$         this.ctx = new RenderContext(RENDER_NAME, OUTLINE_PIPELINE);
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

    /** 诊断：上次汇总日志时间与累计 drawPost 次数。 */
    private long lastDiagMs = -1L;
    private long drawPostCount = 0;

    /** 当前注册的渲染器实例，供方块变化 mixin 回调使用。 */
    private static WorldAssistantRenderer activeInstance;

    /** 最近一帧生效的筛选条件，供方块变化回调判断新状态是否仍命中。 */
    private WorldAssistantRange activeRange = WorldAssistantRange.parse("");
    private boolean activeFluids;
    private boolean activeTrench;
    private Set<Block> activeSelected = new HashSet<>();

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
        boolean matches = matchesState(newState, this.activeSelected, this.activeFluids);
        boolean changed;
        if (matches)
        {
            changed = cache.hits.add(snapshot);
        }
        else
        {
            changed = cache.hits.remove(snapshot);
        }
        if (changed)
        {
            cache.dirty = true;
        }
    }

//#if MC>=260300
    @Override
    public void onRenderWorldLast(RenderTarget target,
                                  net.minecraft.client.renderer.state.level.CameraRenderState cameraState,
                                  Frustum frustum, RenderBuffers renderBuffers,
                                  com.mojang.renderpearl.api.buffers.GpuBufferSlice gameTime,
                                  org.joml.Vector4f fogColor, ProfilerFiller profiler)
//#else
    //$$ @Override
    //$$ public void onRenderWorldLast(RenderTarget target, org.joml.Matrix4fc projectionMatrix,
    //$$                               net.minecraft.client.renderer.state.level.CameraRenderState cameraState,
    //$$                               Frustum frustum, RenderBuffers renderBuffers,
    //$$                               com.mojang.blaze3d.buffers.GpuBufferSlice gameTime,
    //$$                               org.joml.Vector4f fogColor, ProfilerFiller profiler)
//#endif
    {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;

        if (level == null || mc.player == null)
        {
            return;
        }
        if (!Configs.Features.WORLD_ASSIST.getBooleanValue())
        {
            clearAll();
            return;
        }

        WorldAssistantRange range = WorldAssistantRange.parse(
                Configs.Features.WORLD_ASSIST_RANGE.getStringValue());
        if (!range.valid)
        {
            clearAll();
            return;
        }

        boolean fluids = Configs.Features.WORLD_ASSIST_FLUIDS.getBooleanValue();
        boolean trench = Configs.Features.WORLD_ASSIST_TRENCH.getBooleanValue();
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
        if (selected.isEmpty() && !fluids)
        {
            clearAll();
            return;
        }

        this.activeRange = range;
        this.activeFluids = fluids;
        this.activeTrench = trench;
        this.activeSelected = selected;

        String configKey = buildConfigKey(range, fluids, trench, blockList);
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
            reconcileChangedChunks(level, range, fluids, trench, selected);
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
        scanBudgetFrame(level, range, fluids, trench, selected);

        Vec3 camPos = RenderUtils.camPos();
        drawOutlines(color, lineWidth, camPos);

        diagnostics(range, fluids, selected, camPos);
    }

    /** 每 2 秒打印一次整条渲染链路的计数，定位框不显示断在哪一环。 */
    private void diagnostics(WorldAssistantRange range, boolean fluids,
                             Set<Block> selected, Vec3 camPos)
    {
        long now = System.currentTimeMillis();
        if (this.lastDiagMs >= 0L && now - this.lastDiagMs < 2000L)
        {
            return;
        }
        this.lastDiagMs = now;

        int totalHits = 0;
        int uploaded = 0;
        int nearestHits = 0;
        BlockPos player = Minecraft.getInstance().player.blockPosition();
        for (Map.Entry<Long, ChunkCache> e : this.chunkCaches.entrySet())
        {
            ChunkCache c = e.getValue();
            totalHits += c.hits.size();
            if (c.uploaded)
            {
                uploaded++;
            }
            int cx = ChunkPos.getX(e.getKey());
            int cz = ChunkPos.getZ(e.getKey());
            if (Math.abs(cx - (player.getX() >> 4)) <= 2 &&
                Math.abs(cz - (player.getZ() >> 4)) <= 2)
            {
                nearestHits += c.hits.size();
            }
        }

        String msg = String.format(
                "[PhiliaTools DIAG] rangeValid=%s range=(%d,%d,%d)-(%d,%d,%d) " +
                        "fluids=%s selectedBlocks=%d player=(%d,%d,%d) " +
                        "chunkMin=(%d,%d) chunkMax=(%d,%d) " +
                        "queueSize=%d scanIndex=%d caches=%d uploaded=%d " +
                        "totalHits=%d nearestHits=%d drawPostCalls=%d cam=(%.1f,%.1f,%.1f)",
                range.valid, range.minX, range.minY, range.minZ,
                range.maxX, range.maxY, range.maxZ, fluids, selected.size(),
                player.getX(), player.getY(), player.getZ(),
                this.chunkMinX, this.chunkMinZ, this.chunkMaxX, this.chunkMaxZ,
                this.scanQueue.size(), this.scanIndex, this.chunkCaches.size(),
                uploaded, totalHits, nearestHits, this.drawPostCount,
                camPos.x, camPos.y, camPos.z);
        MaLiLib.LOGGER.warn(msg);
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
                                        boolean fluids, boolean trench, Set<Block> selected)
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
                ChunkCache fresh = new ChunkCache(chunk);
                fresh.hits.addAll(scanChunk(chunk, cx, cz, range, fluids, trench, selected));
                this.chunkCaches.put(key, fresh);
            }
        }
    }

    /** 在时间预算内扫描队列里的一小批区块。 */
    private void scanBudgetFrame(ClientLevel level, WorldAssistantRange range, boolean fluids,
                                 boolean trench, Set<Block> selected)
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
            Set<BlockPos> hits = scanChunk(chunk, cx, cz, range, fluids, trench, selected);
            ChunkCache cache = new ChunkCache(chunk);
            cache.hits.addAll(hits);
            cache.dirty = true;
            this.chunkCaches.put(key, cache);
        }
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
    private void drawOutlines(Color4f color, float lineWidth, Vec3 camPos)
    {
        if (this.chunkCaches.isEmpty())
        {
            return;
        }

        float ox = (float) camPos.x;
        float oy = (float) camPos.y;
        float oz = (float) camPos.z;

        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        for (Map.Entry<Long, ChunkCache> entry : this.chunkCaches.entrySet())
        {
            ChunkCache cache = entry.getValue();

            if (cache.dirty)
            {
                rebuildChunkVbo(cache, color, lineWidth);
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
            modelView.translate((cx << 4) - ox, -oy, (cz << 4) - oz);

            try
            {
                // useColor=false：顶点自带颜色；useOffset=false：线框 shader 不用 ModelOffset。
                cache.ctx.drawPost(null, false, false);
                this.drawPostCount++;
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
     * 复用 MaLiLib 的 12 边线框写入方法，传入「假 camPos = 区块原点」，
     * 使 pos - camPos 恰好等于区块内局部坐标，避免自己重写边顶点生成。
     */
    private void rebuildChunkVbo(ChunkCache cache, Color4f color, float lineWidth)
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
        Vec3 origin = new Vec3(originX, 0.0, originZ);

        try
        {
//#if MC>=260200
            BufferBuilder builder = cache.ctx.start(RENDER_NAME, OUTLINE_PIPELINE, 0);
//#else
//$$         BufferBuilder builder = cache.ctx.start(RENDER_NAME, OUTLINE_PIPELINE);
//#endif
            for (BlockPos pos : cache.hits)
            {
                RenderUtils.drawBlockBoundingBoxOutlinesBatchedLines(
                        pos, origin, color, 0.0, lineWidth, builder);
            }
            cache.ctx.upload();
            cache.uploaded = true;
            if (this.drawPostCount == 0L)
            {
                MaLiLib.LOGGER.warn("[PhiliaTools DIAG] first VBO uploaded: hits={} origin=({},{})",
                        cache.hits.size(), originX, originZ);
            }
        }
        catch (Exception e)
        {
            cache.uploaded = false;
            MaLiLib.LOGGER.error("PhiliaTools outline upload failed: {}",
                    e.getLocalizedMessage());
        }
    }

    /** 扫描单个区块中与范围框相交的部分，返回命中坐标（不可变快照）。 */
    private static Set<BlockPos> scanChunk(LevelChunk chunk, int cx, int cz,
                                           WorldAssistantRange range, boolean fluids,
                                           boolean trench, Set<Block> selected)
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

                    if (matchesState(state, selected, fluids))
                    {
                        hits.add(pos.immutable());
                    }
                }
            }
        }
        return hits;
    }

    private static String buildConfigKey(WorldAssistantRange r, boolean fluids, boolean trench,
                                         List<BlockState> blockList)
    {
        StringBuilder sb = new StringBuilder();
        sb.append(r.minX).append(',').append(r.minY).append(',').append(r.minZ).append(';')
          .append(r.maxX).append(',').append(r.maxY).append(',').append(r.maxZ)
          .append("|f=").append(fluids)
          .append("|t=").append(trench)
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

    private static boolean matchesState(BlockState state, Set<Block> selected, boolean fluids)
    {
        if (selected.contains(state.getBlock()))
        {
            return true;
        }
        return fluids && isWaterBearing(state);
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
        // 会被活塞/水流一碰即破坏的含水方块（旧版 DESTROY，26.3+ 更名 POPPED）不参与高亮。
//#if MC>=260300
        return state.getPistonPushReaction() != PushReaction.POPPED;
//#else
//$$     return state.getPistonPushReaction() != PushReaction.DESTROY;
//#endif
    }
}
