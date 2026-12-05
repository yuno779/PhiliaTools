package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.util.ServerListRefresh;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.DisconnectionDetails;

@Mixin(ClientCommonPacketListenerImpl.class)
public class ClientCommonPacketListenerMixin
{
    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void philiaTools$onDisconnect(DisconnectionDetails details, CallbackInfo ci)
    {
        ServerListRefresh.mark();
    }
}
