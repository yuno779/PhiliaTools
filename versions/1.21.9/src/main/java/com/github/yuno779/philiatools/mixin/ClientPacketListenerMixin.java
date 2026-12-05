package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.util.SkinDownloadFeature;
import net.minecraft.client.multiplayer.ClientPacketListener;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin
{
    @Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
    private void philiaTools$onSendCommand(String command, CallbackInfo ci)
    {
        if (SkinDownloadFeature.handleCommand(command))
        {
            ci.cancel();
        }
    }

}
