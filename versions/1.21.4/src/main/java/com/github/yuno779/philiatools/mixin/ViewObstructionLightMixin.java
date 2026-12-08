package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/** 禁用视野遮挡：黑暗状态效果不再压暗光照贴图。 */
@Mixin(LightTexture.class)
public abstract class ViewObstructionLightMixin
{
    @Inject(method = "calculateDarknessScale", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noDarknessLightmap(LivingEntity entity, float darkness, float partialTick,
                                                CallbackInfoReturnable<Float> cir)
    {
        if (Configs.Features.DISABLE_VIEW_OBSTRUCTION.getBooleanValue()
                && entity instanceof LocalPlayer
                && (entity.hasEffect(MobEffects.DARKNESS) || entity.hasEffect(MobEffects.BLINDNESS)))
        {
            cir.setReturnValue(0.0F);
        }
    }
}
