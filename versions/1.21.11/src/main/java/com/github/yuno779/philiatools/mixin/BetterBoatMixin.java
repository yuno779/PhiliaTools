package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

/**
 * Better Boat: allow boats to climb a one-block step so they can drive out of
 * the water onto a bank.
 *
 * <p>Two vanilla conditions both have to be satisfied in {@code
 * Entity.collide} before step-up is attempted:
 * <ol>
 *   <li>{@code maxUpStep() > 0} — vanilla returns 0 for boats, so we raise it
 *       just above one block;</li>
 *   <li>{@code falling || onGround()} — a boat floating on water is neither,
 *       so step-up never ran even with a raised step height. We make boats
 *       count as grounded for this check only.</li>
 * </ol>
 *
 * <p>Everything else (land friction, boat speed, status handling) is left
 * completely vanilla.
 */
@Mixin(Entity.class)
public abstract class BetterBoatMixin
{
    @Inject(method = "maxUpStep", at = @At("HEAD"), cancellable = true)
    private void philiaTools$boatStepUp(CallbackInfoReturnable<Float> cir)
    {
        if (Configs.Features.BETTER_BOAT.getBooleanValue()
                && (Object) this instanceof AbstractBoat)
        {
            cir.setReturnValue(1.05F);
        }
    }

    /**
     * {@code collide()} calls {@code onGround()} exactly once, in the step-up
     * gate. Only that call is redirected, so no other behaviour changes.
     */
    @Redirect(method = "collide",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;onGround()Z"))
    private boolean philiaTools$boatCountsAsGrounded(Entity entity)
    {
        if (Configs.Features.BETTER_BOAT.getBooleanValue()
                && entity instanceof AbstractBoat)
        {
            return true;
        }
        return entity.onGround();
    }
}
