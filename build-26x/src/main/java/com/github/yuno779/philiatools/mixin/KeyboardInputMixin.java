package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.feature.MovementFeature;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;

/** Emulates holding Sprint/Jump while the swim or elytra toggle is active. */
@Mixin(KeyboardInput.class)
public class KeyboardInputMixin
{
    @Inject(method = "tick", at = @At("TAIL"))
    private void philiaTools$overrideInput(boolean flag, float partialTick, CallbackInfo ci)
    {
        ClientInput input = (ClientInput) (Object) this;
        Input keys = input.keyPresses;
        boolean forcedJump = MovementFeature.consumeForcedJump();
        boolean swimming = MovementFeature.isSwimmingActive();

        if (forcedJump || swimming)
        {
            input.keyPresses = new Input(
                    keys.forward(), keys.backward(), keys.left(), keys.right(),
                    keys.jump() || forcedJump,
                    keys.shift(),
                    keys.sprint() || swimming);
        }
    }
}
