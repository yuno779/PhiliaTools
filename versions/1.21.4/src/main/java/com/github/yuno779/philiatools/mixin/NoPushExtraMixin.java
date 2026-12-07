package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** No Push: ignore the extra/boss knockback path for the local player. */
@Mixin(Player.class)
public abstract class NoPushExtraMixin
{
    @Inject(method = "causeExtraKnockback", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noExtraKnockback(Entity attacker, float strength, Vec3 vec, CallbackInfo ci)
    {
        if (Configs.Features.NO_PUSH.getBooleanValue()
                && Minecraft.getInstance().player == (Object) this)
        {
            ci.cancel();
        }
    }
}
