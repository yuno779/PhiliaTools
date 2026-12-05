package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;
import net.minecraft.client.gui.MapRenderer;

/** 1.21.0: no MapRenderState; cancel map rendering when blocking is on. */
@Mixin(MapRenderer.class)
public class MapRendererMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void philiaTools$onRenderMap(com.mojang.blaze3d.vertex.PoseStack poseStack,
                                          net.minecraft.client.renderer.MultiBufferSource buffers,
                                          net.minecraft.world.level.saveddata.maps.MapId mapId,
                                          net.minecraft.world.level.saveddata.maps.MapItemSavedData mapData,
                                          boolean hideDecorations, int light, CallbackInfo ci)
    {
        if (Configs.Features.BLOCK_MAP_ART.getBooleanValue())
        {
            ci.cancel();
        }
    }
}
