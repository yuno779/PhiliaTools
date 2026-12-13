package com.github.yuno779.philiatools.util;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.SnowLayerBlock;

/**
 * Shared helper for the "schematic ignores snow layers" feature.
 *
 * <p>Litematica compares the schematic state against the client world state in
 * {@code SchematicVerifier.checkBlockStates()} (verification results) and in
 * {@code ChunkRendererSchematicVbo.getOverlayType()} (the coloured overlay
 * boxes). Both treat air vs. non-air specially: a schematic block facing an
 * air client state is reported as MISSING, while a schematic air facing a
 * non-air client state is reported as EXTRA.</p>
 *
 * <p>To make a thin snow layer behave exactly like air, we replace the state
 * with the AIR state at the entry of both methods. This keeps every one of
 * Litematica's own downstream rules intact (including the MISSING
 * classification the user wants) instead of short-circuiting them.</p>
 */
public final class SnowLayerUtil
{
    private SnowLayerUtil()
    {
    }

    /**
     * Returns the AIR state when the option is on and the given state is a
     * snow layer, otherwise the original state.
     *
     * @param state the block state from either the schematic or the client world
     * @param enabled whether the "schematic ignores snow layers" option is on
     * @return the state Litematica should use for its comparison
     */
    public static BlockState normalize(BlockState state, boolean enabled)
    {
        if (enabled && state != null && state.getBlock() instanceof SnowLayerBlock)
        {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }

        return state;
    }
}
