package com.github.yuno779.philiatools.event;

import com.github.yuno779.philiatools.feature.MovementFeature;
import com.github.yuno779.philiatools.feature.PathPlacerFeature;
import fi.dy.masa.malilib.interfaces.IClientTickHandler;
import net.minecraft.client.Minecraft;

public final class ClientTicks implements IClientTickHandler
{
    @Override
    public void onClientTick(Minecraft mc)
    {
        if (mc.level == null || mc.player == null)
        {
            return;
        }

        MovementFeature.tick();
        PathPlacerFeature.tick();
    }
}
