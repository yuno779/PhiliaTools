package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * No Push: ignore the velocity change from crowd/suffix collision for the
 * local player. {@code Entity.push(Entity)} funnels every entity-vs-entity
 * shove through {@code push(double,double,double)}, so cancelling that single
 * method covers being shoved by players and by mobs alike.
 */
@Mixin(Entity.class)
public abstract class NoPushMixin
{
    @Inject(method = "push(DDD)V", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noEntityPush(double x, double y, double z, CallbackInfo ci)
    {
        if (Configs.Features.NO_PUSH.getBooleanValue()
                && Minecraft.getInstance().player == (Object) this)
        {
            ci.cancel();
        }
    }
}
