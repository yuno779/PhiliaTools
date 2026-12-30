package com.github.yuno779.philiatools.event;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.feature.MovementFeature;
import com.github.yuno779.philiatools.feature.PathPlacerFeature;
import com.github.yuno779.philiatools.util.LitematicaBridge;
import com.github.yuno779.philiatools.util.LpcHudBridge;
import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;
import com.github.yuno779.philiatools.util.LocalStructureGenerator;
import com.github.yuno779.philiatools.util.MiniHudBridge;
import fi.dy.masa.malilib.interfaces.IClientTickHandler;
import net.minecraft.client.Minecraft;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class ClientTicks implements IClientTickHandler
{
    private int counter = 0;
    private String lastSeed = null;
    private boolean lastLevelActive = false;
    private boolean lastHadRealServux = false;
    private boolean lastTransparentBedrock = false;
    private CompletableFuture<List<LocalStructureGenerator.GeneratedStructure>> pendingGeneration = null;

    // Performance: structure placement depends ONLY on the seed and the
    // player's chunk position. Regenerating every 1.5 s with an unchanged
    // seed/position burned a full CPU core and re-fed 100+ NBT boxes on the
    // render thread each time. Cache the last generation site and reuse it.
    private static final int REGEN_CHUNK_THRESHOLD = 8;
    private static final int SEARCH_RADIUS_CHUNKS = 32;
    private long generatedSeed = Long.MIN_VALUE;
    private int generatedCenterX = Integer.MIN_VALUE;
    private int generatedCenterZ = Integer.MIN_VALUE;

    @Override
    public void onClientTick(Minecraft mc)
    {
        boolean levelActive = mc.level != null && mc.player != null;

        if (!levelActive)
        {
            if (this.lastLevelActive)
            {
                // Left a world: forget injected structure data.
                MiniHudBridge.clearStructures();
                this.lastSeed = null;
                this.lastHadRealServux = false;
                this.pendingGeneration = null;
                this.generatedSeed = Long.MIN_VALUE;
                this.generatedCenterX = Integer.MIN_VALUE;
                this.generatedCenterZ = Integer.MIN_VALUE;
            }
            this.lastLevelActive = false;
            return;
        }
        this.lastLevelActive = true;

        boolean transparentBedrock = Configs.Features.TRANSPARENT_BEDROCK.getBooleanValue();
        if (transparentBedrock != this.lastTransparentBedrock)
        {
            this.lastTransparentBedrock = transparentBedrock;
//#if MC<260200
//$$            mc.levelRenderer.allChanged();
//#else
            mc.levelExtractor.allChanged();
//#endif
        }

        LpcQuickShulkerBridge.tick();
        LpcHudBridge.tick();
        MovementFeature.tick();
        PathPlacerFeature.tick();

        // ------------------------------------------------------------------
        // Feature B "投影同步修复": completely independent of MiniHUD.
        // ------------------------------------------------------------------
        if (Configs.Features.LITEMATICA_SYNC_FIX.getBooleanValue())
        {
            LitematicaBridge.tick();
        }

        // ------------------------------------------------------------------
        // Feature A "minihud结构种子设定": independent from Litematica.
        // Must stay OUT of the way when the server really runs ServUX.
        // ------------------------------------------------------------------
        if (!Configs.Features.MINIHUD_SEED_FIX.getBooleanValue())
        {
            return;
        }

        // Zero-cost rule: if the user has NOT turned on MiniHUD's own structure
        // rendering toggle, no boxes would be drawn anyway. Skip the entire
        // generation/feeding pipeline and drop anything we injected earlier.
        // This is READ-ONLY - we never touch the user's MiniHUD toggle.
        // As soon as they switch it on, generation resumes on the next tick.
        if (!MiniHudBridge.isStructureRenderingEnabled())
        {
            if (this.lastSeed != null || this.pendingGeneration != null
                    || this.generatedSeed != Long.MIN_VALUE)
            {
                this.pendingGeneration = null;
                MiniHudBridge.clearInjectedStructures();
                this.lastSeed = null;
                this.generatedSeed = Long.MIN_VALUE;
                this.generatedCenterX = Integer.MIN_VALUE;
                this.generatedCenterZ = Integer.MIN_VALUE;
            }
            return;
        }

        boolean realServux = MiniHudBridge.hasRealServux();

        if (realServux)
        {
            // Edge: a matching ServUX server has taken over. Drop everything
            // PhiliaTools injected so ONLY the server's data is displayed.
            if (!this.lastHadRealServux)
            {
                this.pendingGeneration = null;
                MiniHudBridge.clearInjectedStructures();
                this.lastSeed = null;
                this.generatedSeed = Long.MIN_VALUE;
            }
            this.lastHadRealServux = true;
            // MiniHUD receives the server's seed and structures natively here.
            // Never overwrite them with local values.
            return;
        }

        // Edge: back on a server without a matching ServUX; resume local path.
        if (this.lastHadRealServux)
        {
            this.lastSeed = null;
            this.lastHadRealServux = false;
        }

        // Apply the configured seed when it changes (or on the first tick).
        String seedText = Configs.Features.MINIHUD_SEED.getStringValue();
        boolean seedChanged = !seedText.equals(this.lastSeed);
        this.lastSeed = seedText;

        if (seedChanged && !seedText.trim().isEmpty())
        {
            try
            {
                MiniHudBridge.setWorldSeed(Long.parseLong(seedText.trim()));
            }
            catch (NumberFormatException ignored)
            {
                // Accept only numeric (decimal) seeds
            }
        }

        // PhiliaTools only FEEDS structure data to MiniHUD. It never touches
        // any MiniHUD toggle or fakes a ServUX connection - the master render
        // toggle, per-type toggles and data-sync state stay 100% under the
        // user's control in MiniHUD's own settings. If the user turns the
        // structure toggle off, no boxes are drawn, exactly like vanilla MiniHUD.
        if (++this.counter % 20 == 0)
        {
            // MiniHUD expires structure data ~15 s after the last feed. Re-feed
            // the SAME cached boxes occasionally (no regeneration) to keep the
            // overlay alive. Cheap: just rebuilds the NBT list on this thread.
            if (this.counter % 360 == 0)
            {
                MiniHudBridge.refreshStructures();
            }

            String seedValue = Configs.Features.MINIHUD_SEED.getStringValue().trim();
            long seed;
            try
            {
                seed = Long.parseLong(seedValue);
            }
            catch (NumberFormatException ignored)
            {
                // No valid seed configured - nothing to generate locally
                return;
            }

            int centerX = mc.player.chunkPosition().x();
            int centerZ = mc.player.chunkPosition().z();

            // Regenerate ONLY when the seed changed or the player moved far
            // enough that the cached boxes may no longer cover the view.
            boolean seedChangedForGen = seed != this.generatedSeed;
            boolean moved = Math.abs(centerX - this.generatedCenterX) >= REGEN_CHUNK_THRESHOLD
                    || Math.abs(centerZ - this.generatedCenterZ) >= REGEN_CHUNK_THRESHOLD;

            if ((seedChangedForGen || moved)
                    && (this.pendingGeneration == null || this.pendingGeneration.isDone()))
            {
                final Minecraft client = mc;
                this.pendingGeneration = CompletableFuture.supplyAsync(() ->
                        LocalStructureGenerator.generate(seed, SEARCH_RADIUS_CHUNKS, (cx, cz) -> true));
            }
        }

        // Deliver completed background generation on the main thread.
        if (this.pendingGeneration != null && this.pendingGeneration.isDone())
        {
            try
            {
                List<LocalStructureGenerator.GeneratedStructure> generated = this.pendingGeneration.get();
                this.pendingGeneration = null;
                if (generated != null)
                {
                    // Mark this site as cached so we don't regenerate until the
                    // seed or the player's chunk position changes materially.
                    String seedValue = Configs.Features.MINIHUD_SEED.getStringValue().trim();
                    try
                    {
                        this.generatedSeed = Long.parseLong(seedValue);
                    }
                    catch (NumberFormatException ignored)
                    {
                    }
                    this.generatedCenterX = mc.player.chunkPosition().x();
                    this.generatedCenterZ = mc.player.chunkPosition().z();

                    if (!generated.isEmpty())
                    {
                        MiniHudBridge.addStructures(generated);
                    }
                }
            }
            catch (Exception ignored)
            {
                this.pendingGeneration = null;
            }
        }
    }
}
