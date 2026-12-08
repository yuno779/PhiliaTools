package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.util.ServerListRefresh;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.util.InfoUtils;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;

/** Vanilla re-pings entries whose state is INITIAL, so reset the cache on disconnect. */
@Mixin(JoinMultiplayerScreen.class)
public class JoinMultiplayerScreenMixin
{
    @Inject(method = "init", at = @At("TAIL"))
    private void philiaTools$refreshServerList(CallbackInfo ci)
    {
        if (!ServerListRefresh.consume())
        {
            return;
        }

        ServerList servers = ((JoinMultiplayerScreen) (Object) this).getServers();

        if (servers == null)
        {
            return;
        }

        for (int i = 0; i < servers.size(); i++)
        {
            ServerData data = servers.get(i);

            if (data == null)
            {
                continue;
            }

            data.setState(ServerData.State.INITIAL);
            data.ping = -1L;
            data.motd = CommonComponents.EMPTY;
            data.status = CommonComponents.EMPTY;
        }

        servers.save();
        InfoUtils.showGuiOrInGameMessage(Message.MessageType.INFO,
                Language.getInstance().getOrDefault("philiatools.msg.serverListRefreshed"));
    }
}
