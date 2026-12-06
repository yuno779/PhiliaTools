package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.util.MiniHudToggleGuard;

import fi.dy.masa.minihud.config.RendererToggle;

/**
 * Stops MiniHUD from force-disabling the user's own structure-render toggle.
 *
 * <p>MiniHUD normally turns OFF {@code OVERLAY_STRUCTURE_MAIN_TOGGLE} whenever
 * a ServUX structure channel is missing or speaks the wrong protocol version
 * (see DataStorage.onPacketFailure() and receiveServuxStrucutresMetadata()).
 * That means on any server without a matching ServUX, the moment the user
 * enables the structure overlay MiniHUD switches it straight back off.
 *
 * <p>PhiliaTools does NOT turn the toggle on - it only prevents MiniHUD from
 * turning it off, so the state stays exactly where the user left it. This is
 * applied only while the "MiniHUD seed fix" feature is enabled, so with all
 * PhiliaTools toggles off the game remains 100% vanilla.
 *
 * <p>The target class is referenced by name so this mod compiles and runs
 * fine without MiniHUD installed. A mixin config plugin skips this class when
 * MiniHUD is absent.
 */
@Mixin(targets = "fi.dy.masa.minihud.util.DataStorage")
public abstract class MiniHudDataStorageMixin
{
    @Redirect(
            method = "onPacketFailure",
            at = @At(
                    value = "INVOKE",
                    target = "Lfi/dy/masa/minihud/config/RendererToggle;setBooleanValue(Z)V"),
            require = 0,
            remap = false)
    private void philiaTools$keepStructureToggleOnPacketFailure(RendererToggle toggle, boolean value)
    {
        // value is always false here (MiniHUD auto-disable). Swallow it.
        if (!MiniHudToggleGuard.shouldBlockAutoDisable() || value)
        {
            MiniHudToggleGuard.setBooleanValue(toggle, value);
        }
    }

    @Redirect(
            method = "receiveServuxStrucutresMetadata",
            at = @At(
                    value = "INVOKE",
                    target = "Lfi/dy/masa/minihud/config/RendererToggle;setBooleanValue(Z)V"),
            require = 0,
            remap = false)
    private void philiaTools$keepStructureToggleOnProtocolMismatch(RendererToggle toggle, boolean value)
    {
        if (!MiniHudToggleGuard.shouldBlockAutoDisable() || value)
        {
            MiniHudToggleGuard.setBooleanValue(toggle, value);
        }
    }
}
