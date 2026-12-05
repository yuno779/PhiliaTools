package com.github.yuno779.philiatools.event;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.feature.MovementFeature;
import com.github.yuno779.philiatools.feature.PathPlacerFeature;
import com.github.yuno779.philiatools.util.LitematicaBridge;
import fi.dy.masa.malilib.interfaces.IClientTickHandler;
import net.minecraft.client.Minecraft;

public final class ClientTicks implements IClientTickHandler
{
    private int counter = 0;
    private String lastSeed = null;
    private boolean lastLevelActive = false;
    private boolean lastHadRealServux = false;

    // Performance: structure placement depends ONLY on the seed and the
    // player's chunk position. Regenerating every 1.5 s with an unchanged
    // seed/position burned a full CPU core and re-fed 100+ NBT boxes on the
    // render thread each time. Cache the last generation site and reuse it.

    @Override
    public void onClientTick(Minecraft mc)
    {
        boolean levelActive = mc.level != null && mc.player != null;

        if (!levelActive)
        {
            if (this.lastLevelActive)
            {
                // Left a world: forget injected structure data.
                this.lastSeed = null;
                this.lastHadRealServux = false;
            }
            this.lastLevelActive = false;
            return;
        }
        this.lastLevelActive = true;

        MovementFeature.tick();
        PathPlacerFeature.tick();

        // ------------------------------------------------------------------
        // Feature B "投影同步修复": completely independent of MiniHUD.
        // ------------------------------------------------------------------
        if (Configs.Features.LITEMATICA_SYNC_FIX.getBooleanValue())
        {
            LitematicaBridge.tick();
        }

    }
}
