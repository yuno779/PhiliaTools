package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;

/** 禁用视野遮挡：失明 / 黑暗不再遮住天空。 */
@Mixin(LevelRenderer.class)
public abstract class ViewObstructionLevelMixin
{
    @Inject(method = "doesMobEffectBlockSky", at = @At("HEAD"), cancellable = true)
    private void philiaTools$showSkyDuringDarkness(Camera camera, CallbackInfoReturnable<Boolean> cir)
    {
        if (Configs.Features.DISABLE_VIEW_OBSTRUCTION.getBooleanValue()
                && camera.getEntity() instanceof LocalPlayer)
        {
            cir.setReturnValue(false);
        }
    }
}
