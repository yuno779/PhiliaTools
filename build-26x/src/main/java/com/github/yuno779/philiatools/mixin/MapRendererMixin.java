package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.util.MapArtBlocker;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

@Mixin(MapRenderer.class)
public class MapRendererMixin
{
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void philiaTools$onExtractRenderState(MapId mapId, MapItemSavedData mapData,
                                                  MapRenderState state, CallbackInfo ci)
    {
        if (Configs.Features.BLOCK_MAP_ART.getBooleanValue())
        {
            MapArtBlocker.apply(state);
        }
    }
}
