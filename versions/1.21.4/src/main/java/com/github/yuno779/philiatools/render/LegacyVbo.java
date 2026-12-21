package com.github.yuno779.philiatools.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.CoreShaders;
import com.mojang.blaze3d.buffers.BufferUsage;

/**
 * 供 MaLiLib 尚无 {@code RenderContext} / 管线的老版本使用的持久 VBO。
 * 镜像 {@link WorldAssistantRenderer} 需要的子集：
 * {@link #start(boolean)} 返回写入区块局部坐标顶点的 BufferBuilder，
 * {@link #upload()} 存入持久 GPU 缓冲，{@link #drawPost(boolean, boolean)} 按指定深度行为绘制。
 *
 * <p>支持两种图元：LINES（穿墙线框模式）与 QUADS（方块模式的面片边框）。
 * 方块模式绘制时启用 LEQUAL 深度测试 + 多边形深度偏移，让贴面的绿框稳定压在方块表面之前，
 * 根治远距离共面闪烁（z-fighting）；线框模式关闭深度测试，保持穿墙。
 *
 * <p>每个区块缓存持有一个实例，未变化区块每帧只需一次 draw call。
 */
public final class LegacyVbo implements AutoCloseable
{
    /** GL_LEQUAL，用于方块模式的贴面深度测试。 */
    private static final int GL_LEQUAL = 515;

    private BufferBuilder builder;
    private VertexBuffer vbo;
    private boolean uploaded;
    private VertexFormat.Mode mode = VertexFormat.Mode.LINES;

    public LegacyVbo()
    {
        this.builder = newBuilder(VertexFormat.Mode.LINES);
    }

    private static BufferBuilder newBuilder(VertexFormat.Mode mode)
    {
        return new BufferBuilder(new ByteBufferBuilder(4096), mode, DefaultVertexFormat.POSITION_COLOR);
    }

    /**
     * 开始写入顶点。{@code quads=true} 用 QUADS 图元（方块模式面片框），
     * 否则用 LINES（线框模式）。
     */
    public BufferBuilder start(boolean quads)
    {
        this.mode = quads ? VertexFormat.Mode.QUADS : VertexFormat.Mode.LINES;
        // 本 MC 版本的 BufferBuilder 没有 reset 方法，新建一个开销很小。
        this.builder = newBuilder(this.mode);
        return this.builder;
    }

    /** 兼容旧调用：默认线框模式。 */
    public BufferBuilder start()
    {
        return this.start(false);
    }

    /** 上传写入的顶点到持久 GPU 缓冲。 */
    public void upload()
    {
        MeshData mesh = this.builder.buildOrThrow();
        if (this.vbo == null)
        {
            this.vbo = new VertexBuffer(BufferUsage.STATIC_WRITE);
        }
        this.vbo.upload(mesh);
        this.uploaded = true;
    }

    /**
     * 用当前 ModelView 矩阵绘制持久缓冲。
     *
     * @param depthTest     true=启用 LEQUAL 深度测试 + 多边形偏移（方块模式，受地形遮挡）；
     *                      false=关闭深度测试（线框模式，穿墙）
     * @param polygonOffset 是否启用多边形深度偏移（仅 depthTest=true 时有效）
     */
    public void drawPost(boolean depthTest, boolean polygonOffset)
    {
        if (!this.uploaded || this.vbo == null)
        {
            return;
        }

        RenderSystem.setShader(CoreShaders.POSITION_COLOR);

        if (depthTest)
        {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL_LEQUAL);
            if (polygonOffset)
            {
                RenderSystem.enablePolygonOffset();
                // 与新版 MaLiLib LEQUAL_DEPTH_OFFSET_1 的 depthBias(-0.3,-0.6) 同向：
                // 负偏移把片元深度拉近相机，稳定压在方块表面之前。
                RenderSystem.polygonOffset(-0.3F, -0.6F);
            }
        }
        else
        {
            RenderSystem.disableDepthTest();
        }

        try
        {
            this.vbo.bind();
            this.vbo.draw();
            VertexBuffer.unbind();
        }
        finally
        {
            if (depthTest && polygonOffset)
            {
                RenderSystem.disablePolygonOffset();
            }
            // 恢复到原版默认状态：深度测试开启、LEQUAL。
            RenderSystem.depthFunc(GL_LEQUAL);
            RenderSystem.enableDepthTest();
        }
    }

    /** 兼容旧调用：默认关闭深度测试（穿墙）。 */
    public void drawPost()
    {
        this.drawPost(false, false);
    }

    /** 标记为无有效数据。 */
    public void reset()
    {
        this.uploaded = false;
    }

    @Override
    public void close()
    {
        this.uploaded = false;
        if (this.vbo != null)
        {
            this.vbo.close();
            this.vbo = null;
        }
    }
}
