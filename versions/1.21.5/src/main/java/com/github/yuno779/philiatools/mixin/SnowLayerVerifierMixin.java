package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.util.SnowLayerUtil;

import net.minecraft.world.level.block.state.BlockState;

/**
 * Treat CLIENT-WORLD snow layers as air in Litematica's schematic verifier.
 *
 * <p>{@code checkBlockStates(x, y, z, schematicState, clientState)} is the
 * single classification point for the "Start Verification" button, the
 * right-Ctrl single-position check and the live recheck. Only the client state
 * (the last parameter) is normalised; the schematic state is untouched:</p>
 * <ul>
 *   <li>schematic air + client snow -&gt; air vs air -&gt; no mismatch, so a
 *       surplus snow layer is ignored;</li>
 *   <li>schematic block + client snow -&gt; block vs air -&gt; MISSING, so a
 *       block wrongly replaced by snow is reported as missing;</li>
 *   <li>schematic itself has snow -&gt; unchanged, so a required snow layer
 *       that was not placed is still reported as MISSING normally.</li>
 * </ul>
 */
@Mixin(targets = "fi.dy.masa.litematica.schematic.verifier.SchematicVerifier", remap = false)
public abstract class SnowLayerVerifierMixin
{
    /**
     * index = 5 is the last parameter (client world state) of the non-static
     * method: slots 0 = this, 1 = x, 2 = y, 3 = z, 4 = schematic state,
     * 5 = client state.
     */
    @ModifyVariable(
            method = "checkBlockStates",
            at = @At("HEAD"),
            argsOnly = true,
            index = 5,
            remap = false)
    private BlockState philiaTools$clientSnowAsAir(BlockState state)
    {
        return SnowLayerUtil.normalize(state, Configs.Features.SNOW_LAYER_AIR.getBooleanValue());
    }
}
