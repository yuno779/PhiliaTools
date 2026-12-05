package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.feature.MovementFeature;
import net.minecraft.world.entity.player.Player;

/**
 * Vanilla recomputes the swimming flag every tick in Player.updateSwimming():
 * flying clears it, otherwise it is derived from isSprinting() and water state.
 * That recomputation fights our client-side toggle, so while the toggle is
 * active we skip it and let MovementFeature.tick() own the flag instead.
 */
@Mixin(Player.class)
public class PlayerSwimMixin
{
    @Inject(method = "updateSwimming", at = @At("HEAD"), cancellable = true)
    private void philiaTools$preserveToggledSwim(CallbackInfo ci)
    {
        if (MovementFeature.isSwimmingActive())
        {
            ci.cancel();
        }
    }
}
