package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.util.MiniHudToggleGuard;

import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;

/**
 * Same guarantee as {@link MiniHudDataStorageMixin}, but for MiniHUD's global
 * "HUD data sync" toggle: MiniHUD force-disables it on packet failure or on a
 * ServUX protocol mismatch. The user's manual state must win.
 */
@Mixin(targets = "fi.dy.masa.minihud.data.HudDataManager")
public abstract class MiniHudDataManagerMixin
{
    @Redirect(
            method = "onPacketFailure",
            at = @At(
                    value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/config/options/ConfigBooleanHotkeyed;setBooleanValue(Z)V"),
            require = 0,
            remap = false)
    private void philiaTools$keepDataSyncOnPacketFailure(ConfigBooleanHotkeyed toggle, boolean value)
    {
        if (!MiniHudToggleGuard.shouldBlockAutoDisable() || value)
        {
            MiniHudToggleGuard.setBooleanValue(toggle, value);
        }
    }

    @Redirect(
            method = "receiveMetadata",
            at = @At(
                    value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/config/options/ConfigBooleanHotkeyed;setBooleanValue(Z)V"),
            require = 0,
            remap = false)
    private void philiaTools$keepDataSyncOnProtocolMismatch(ConfigBooleanHotkeyed toggle, boolean value)
    {
        if (!MiniHudToggleGuard.shouldBlockAutoDisable() || value)
        {
            MiniHudToggleGuard.setBooleanValue(toggle, value);
        }
    }
}
