package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

/** No Push: ignore melee/projectile knockback for the local player. */
@Mixin(LivingEntity.class)
public abstract class NoPushKnockbackMixin
{
    @Inject(method = "knockback", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noKnockback(double strength, double x, double z, CallbackInfo ci)
    {
        if (Configs.Features.NO_PUSH.getBooleanValue()
                && Minecraft.getInstance().player == (Object) this)
        {
            ci.cancel();
        }
    }
}
