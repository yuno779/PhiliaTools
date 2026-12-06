package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.util.LitematicaToggleGuard;

import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;

/**
 * Stops Litematica from force-disabling the user's ENTITY_DATA_SYNC toggle.
 *
 * <p>When a ServUX server speaks the wrong protocol version, Litematica calls
 * ENTITY_DATA_SYNC.setBooleanValue(false) in receiveServuxMetadata(). That
 * silently overrides the user's manual choice and forces a re-click after
 * visiting such a server. We redirect that single call so the toggle stays
 * exactly where the user left it. Packet spam is still prevented by
 * Litematica's own hasInValidServux guard, which this does not touch.
 */
@Mixin(targets = "fi.dy.masa.litematica.data.EntityDataManager")
public abstract class LitematicaToggleMixin
{
    @Redirect(
            method = "receiveServuxMetadata",
            at = @At(
                    value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/config/options/ConfigBooleanHotkeyed;setBooleanValue(Z)V"),
            require = 0,
            remap = false)
    private void philiaTools$keepEntitySyncToggle(ConfigBooleanHotkeyed toggle, boolean value)
    {
        if (!LitematicaToggleGuard.shouldBlockAutoDisable() || value)
        {
            LitematicaToggleGuard.setBooleanValue(toggle, value);
        }
    }
}
