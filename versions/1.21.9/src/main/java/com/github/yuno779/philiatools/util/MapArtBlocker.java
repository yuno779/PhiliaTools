package com.github.yuno779.philiatools.util;

import com.mojang.blaze3d.platform.NativeImage;

import com.github.yuno779.philiatools.Reference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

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
    private static final ResourceLocation BLANK_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "blocked_map");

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
        NativeImage image = new NativeImage(128, 128, true);
        image.fillRect(0, 0, 128, 128, 0xFF808080);

        DynamicTexture texture = new DynamicTexture(() -> Reference.MOD_ID + ":blocked_map", image);
        texture.upload();
        mc.getTextureManager().register(BLANK_TEXTURE, texture);
        registered = true;
    }
}
