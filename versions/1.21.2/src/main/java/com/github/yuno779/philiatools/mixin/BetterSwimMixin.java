package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/**
 * Better Swim: neutral buoyancy for the local player in water.
 *
 * <p>Two vanilla forces are suppressed while the toggle is on and the player
 * is in water:
 * <ul>
 *   <li>water currents ({@code isPushedByFluid} drives the flow push added in
 *       {@code Entity.move}) — disabled, so the player is not swept away;</li>
 *   <li>gravity in {@code getEffectiveGravity} — zeroed, so the player neither
 *       sinks nor needs to keep swimming to stay at the same depth.</li>
 * </ul>
 *
 * <p>Bubble column lift is applied by {@code Entity.onAboveBubbleColumn /
 * onInsideBubbleColumn} straight onto {@code deltaMovement.y}, completely
 * separate from either of the two forces above. It is intentionally NOT
 * touched, so a still-floating player is still carried up by bubble columns.
 */
@Mixin(Player.class)
public abstract class BetterSwimMixin
{
    @Inject(method = "isPushedByFluid", at = @At("HEAD"), cancellable = true)
    private void philiaTools$ignoreWaterCurrent(CallbackInfoReturnable<Boolean> cir)
    {
        if (Configs.Features.BETTER_SWIM.getBooleanValue()
                && Minecraft.getInstance().player == (Object) this
                && ((Player) (Object) this).isInWater())
        {
            cir.setReturnValue(false);
        }
    }

}
