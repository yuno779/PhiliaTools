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
 * A minimal persistent-VBO helper for Minecraft versions whose MaLiLib has
 * no {@code RenderContext}. Mirrors the subset used by {@link WorldAssistantRenderer}:
 * {@link #start()} gives a BufferBuilder to write local-coordinate line vertices into,
 * {@link #upload()} stores them in a persistent GPU buffer, and {@link #drawPost()}
 * draws that buffer with the current ModelView matrix and depth test disabled
 * (wireframes visible through walls) using the vanilla position_color shader.
 *
 * <p>One instance per chunk cache, so unchanged chunks cost one draw call per frame.</p>
 */
public final class LegacyVbo implements AutoCloseable
{
    private BufferBuilder builder;
    private VertexBuffer vbo;
    private boolean uploaded;

    public LegacyVbo()
    {
        this.builder = newBuilder();
    }

    private static BufferBuilder newBuilder()
    {
        return new BufferBuilder(new ByteBufferBuilder(4096),
                VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);
    }

    /** Starts writing vertices. The caller must {@link #upload()} afterwards. */
    public BufferBuilder start()
    {
        // BufferBuilder in this MC version has no reset method; a fresh one is cheap.
        this.builder = newBuilder();
        return this.builder;
    }

    /** Uploads the written vertices into a persistent GPU buffer. */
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

    /** Draws the persistent buffer with the current ModelView matrix, through walls. */
    public void drawPost()
    {
        if (!this.uploaded || this.vbo == null)
        {
            return;
        }
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);
        RenderSystem.disableDepthTest();
        this.vbo.bind();
        this.vbo.draw();
        VertexBuffer.unbind();
        RenderSystem.enableDepthTest();
    }

    /** Marks the buffer as having no valid data. */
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
