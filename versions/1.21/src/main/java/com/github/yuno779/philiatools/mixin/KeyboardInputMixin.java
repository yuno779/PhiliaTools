package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.feature.MovementFeature;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;

/** 1.21.0 uses the old client-side Input fields. */
@Mixin(KeyboardInput.class)
public class KeyboardInputMixin
{
    @Inject(method = "tick", at = @At("TAIL"))
    private void philiaTools$overrideInput(boolean flag, float partialTick, CallbackInfo ci)
    {
        Input input = (Input) (Object) this;
        boolean forcedJump = MovementFeature.consumeForcedJump();
        boolean swimming = MovementFeature.isSwimmingActive();

        if (forcedJump || swimming)
        {
            input.jumping = true;
        }
    }
}
