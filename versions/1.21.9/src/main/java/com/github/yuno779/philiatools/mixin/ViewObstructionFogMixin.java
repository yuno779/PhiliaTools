package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;

/**
 * 禁用视野遮挡：本地玩家在失明、黑暗、水、细雪或岩浆中时，跳过对应雾效。
 *
 * <p>只在「禁用视野遮挡」开启时生效；玩家不在这些介质里时完全按原版渲染，
 * 因此水、细雪、岩浆本身仍然能正常看见。
 */
@Mixin(FogRenderer.class)
public abstract class ViewObstructionFogMixin
{
    @Inject(method = "getFogType", at = @At("HEAD"), cancellable = true)
    private void philiaTools$skipObstructingFog(Camera camera, CallbackInfoReturnable<FogType> cir)
    {
        if (!Configs.Features.DISABLE_VIEW_OBSTRUCTION.getBooleanValue())
        {
            return;
        }

        Entity entity = camera.getEntity();
        if (!(entity instanceof LocalPlayer player))
        {
            return;
        }

        boolean effectObstruction = player.hasEffect(MobEffects.BLINDNESS)
                || player.hasEffect(MobEffects.DARKNESS);
        boolean mediumObstruction = player.isEyeInFluid(FluidTags.WATER)
                || player.isEyeInFluid(FluidTags.LAVA)
                || player.isInPowderSnow;

        if (effectObstruction || mediumObstruction)
        {
            cir.setReturnValue(FogType.NONE);
        }
    }
}
