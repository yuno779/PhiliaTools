package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.player.LocalPlayer;

/** 禁用减速：使用物品时不再进入慢速状态。 */
@Mixin(LocalPlayer.class)
public abstract class NoSlowdownPlayerMixin
{
    @Inject(method = "isSlowDueToUsingItem", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noItemUseSlow(CallbackInfoReturnable<Boolean> cir)
    {
        if (Configs.Features.DISABLE_SLOWDOWN.getBooleanValue())
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "itemUseSpeedMultiplier", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noItemUseSpeedLoss(CallbackInfoReturnable<Float> cir)
    {
        if (Configs.Features.DISABLE_SLOWDOWN.getBooleanValue())
        {
            cir.setReturnValue(1.0F);
        }
    }
}
