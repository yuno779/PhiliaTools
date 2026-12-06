package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.feature.MovementFeature;
import net.minecraft.client.player.LocalPlayer;

/**
 * Keeps the toggled swim state alive against vanilla's per-tick recomputation.
 *
 * Vanilla does two things that cancel a purely client-side setSwimming(true):
 *   - LocalPlayer.shouldStopSwimSprinting() turns Sprint off when there is no
 *     forward impulse, even though our input mixin forces Sprint on.
 *   - Entity.baseTick() -> updateSwimming() then clears the swimming flag
 *     whenever isSprinting() is false.
 *
 * While our toggle is active, suppress that stop decision so Sprint stays on
 * and the swimming flag survives.
 */
@Mixin(LocalPlayer.class)
public class LocalPlayerSwimMixin
{
    @Inject(method = "shouldStopSwimSprinting", at = @At("HEAD"), cancellable = true)
    private void philiaTools$keepSwimSprinting(CallbackInfoReturnable<Boolean> cir)
    {
        if (MovementFeature.isSwimmingActive())
        {
            cir.setReturnValue(false);
        }
    }
}
