package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.util.SnowLayerUtil;

import net.minecraft.world.level.block.state.BlockState;

/**
 * Treat CLIENT-WORLD snow layers as air in Litematica's schematic overlay.
 *
 * <p>{@code getOverlayType(schematicState, clientState)} decides the coloured
 * box for each position. Only the second state (the one read from the real
 * client world) is normalised; the schematic state is left untouched:</p>
 * <ul>
 *   <li>schematic air + client snow -&gt; air vs air -&gt; NONE, so a surplus
 *       snow layer is not drawn as an extra block;</li>
 *   <li>schematic block + client snow -&gt; block vs air -&gt; MISSING, so a
 *       block wrongly replaced by snow is reported as missing, not wrong;</li>
 *   <li>schematic itself has snow -&gt; unchanged, so a required snow layer
 *       that was not placed is still reported as MISSING normally.</li>
 * </ul>
 *
 * <p>The real world's snow layer rendering is never touched - this only feeds
 * the comparison with air.</p>
 */
@Mixin(targets = "fi.dy.masa.litematica.render.schematic.ChunkRendererSchematicVbo", remap = false)
public abstract class SnowLayerOverlayMixin
{
    /**
     * index = 2 is the second parameter (client world state) of the non-static
     * method: slot 0 = this, slot 1 = schematic state, slot 2 = client state.
     */
    @ModifyVariable(
            method = "getOverlayType",
            at = @At("HEAD"),
            argsOnly = true,
            index = 2,
            remap = false)
    private BlockState philiaTools$clientSnowAsAir(BlockState state)
    {
        return SnowLayerUtil.normalize(state, Configs.Features.SNOW_LAYER_AIR.getBooleanValue());
    }
}
