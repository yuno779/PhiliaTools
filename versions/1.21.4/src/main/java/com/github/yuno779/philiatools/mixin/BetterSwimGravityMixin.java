package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Better Swim: stop instantly when the player releases space / shift.
 *
 * <p>Neutral buoyancy is achieved by zeroing {@code getEffectiveGravity} in
 * water, so the player neither sinks nor needs to keep swimming. What remains
 * is the one-shot upward velocity from {@code jumpOutOfFluid} (space) and the
 * downward velocity from shifting.
 * Vanilla damps those slowly, which feels like sliding for a while after
 * release. Here we clear the vertical velocity at the end of {@code
 * travelInFluid} whenever neither jump nor shift is held, so the stop is
 * immediate.
 *
 * <p>Bubble-column lift is applied later by {@code applyEffectsFromBlocks}
 * (after travel), so it is unaffected and still pushes the player upward.
 *
 * <p>{@code travelInFluid} is declared on LivingEntity, not Player.
 */
@Mixin(LivingEntity.class)
public abstract class BetterSwimGravityMixin
{
    /** Keep the player from sinking in water. */
    @Inject(method = "getEffectiveGravity", at = @At("HEAD"), cancellable = true)
    private void philiaTools$neutralBuoyancy(CallbackInfoReturnable<Double> cir)
    {
        if (Configs.Features.BETTER_SWIM.getBooleanValue()
                && (Object) this instanceof Player
                && Minecraft.getInstance().player == (Object) this
                && (((Player) (Object) this).isInWater() || ((Player) (Object) this).isInLava()))
        {
            cir.setReturnValue(0.0D);
        }
    }

    /** Release space / shift -> stop vertical motion immediately. */
    @Inject(method = "travelInFluid", at = @At("TAIL"))
    private void philiaTools$stopVerticalInertia(net.minecraft.world.phys.Vec3 movement, CallbackInfo ci)
    {
        if (!Configs.Features.BETTER_SWIM.getBooleanValue())
        {
            return;
        }
        if (!((Object) this instanceof Player))
        {
            return;
        }
        if (Minecraft.getInstance().player != (Object) this)
        {
            return;
        }

        LocalPlayer player = (LocalPlayer) (Object) this;
        if (!player.isInWater() && !player.isInLava())
        {
            return;
        }

        var keys = player.input.keyPresses;
        if (!keys.jump() && !keys.shift())
        {
            var v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, 0.0D, v.z);
        }
    }
}
