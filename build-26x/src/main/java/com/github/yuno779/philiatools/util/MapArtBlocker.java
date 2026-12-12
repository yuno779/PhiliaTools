package com.github.yuno779.philiatools.util;

import com.mojang.blaze3d.platform.NativeImage;

import com.github.yuno779.philiatools.Reference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.MapRenderState;
//#if MC>=260400
//$$ // 26.4 重构了纹理系统：DynamicTexture 被移除，改用 TextureProvider2d。
//$$ import net.minecraft.client.renderer.texture.TextureContents;
//$$ import net.minecraft.client.renderer.texture.TextureProvider2d;
//$$ import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
//$$ import net.minecraft.client.renderer.texture.MipmapStrategy;
//$$ import net.minecraft.server.packs.resources.ResourceManager;
//#else
import net.minecraft.client.renderer.texture.DynamicTexture;
//#endif
import net.minecraft.resources.Identifier;

/**
 * Replaces the texture of every map render state with a plain, solid colour.
 *
 * <p>All map display paths in the game funnel through
 * {@code MapRenderer.extractRenderState()}: maps held in hand, maps in item
 * frames, maps on the cartography table and maps drawn in the GUI. Rewriting
 * the state there hides the actual map pixels (including NSFW map art) in one
 * place, without touching the saved map data itself.
 */
public final class MapArtBlocker
{
    private static final Identifier BLANK_TEXTURE =
            Identifier.fromNamespaceAndPath(Reference.MOD_ID, "blocked_map");

    private static boolean registered = false;

    private MapArtBlocker()
    {
    }

    public static void apply(MapRenderState state)
    {
        ensureRegistered();
        state.texture = BLANK_TEXTURE;
        state.decorations.clear();
    }

    private static void ensureRegistered()
    {
        if (registered)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();

        // Solid medium grey, ABGR format (opaque).
//#if MC>=260400
//$$     // 26.4 纹理系统重构：注册一个 TextureProvider2d，其状态是纯灰 NativeImage。
//$$     // prepareState 每次都新建 NativeImage（TextureContents 拥有其所有权，close 时释放）。
//$$     mc.getTextureManager().registerProvider(BLANK_TEXTURE, new TextureProvider2d()
//$$     {
//$$         @Override
//$$         public TextureContents prepareState(ResourceManager resourceManager, Identifier id)
//$$         {
//$$             NativeImage image = new NativeImage(128, 128, true);
//$$             image.fillRect(0, 0, 128, 128, 0xFF808080);
//$$             return new TextureContents(image,
//$$                     new TextureMetadataSection(false, true, MipmapStrategy.AUTO, 0.0F));
//$$         }
//$$
//$$         @Override
//$$         public TextureContents missingState()
//$$         {
//$$             NativeImage image = new NativeImage(128, 128, true);
//$$             image.fillRect(0, 0, 128, 128, 0xFF808080);
//$$             return new TextureContents(image,
//$$                     new TextureMetadataSection(false, true, MipmapStrategy.AUTO, 0.0F));
//$$         }
//$$     });
//#else
        NativeImage image = new NativeImage(128, 128, true);
        image.fillRect(0, 0, 128, 128, 0xFF808080);

        DynamicTexture texture = new DynamicTexture(() -> Reference.MOD_ID + ":blocked_map", image);
        texture.upload();
        mc.getTextureManager().register(BLANK_TEXTURE, texture);
//#endif
        registered = true;
    }
}
