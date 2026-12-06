package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import lpctools.util.GuiUtils;

/**
 * LPCTools 0.5.x filling assistant stops the tool whenever a GUI is open.
 * Relax that guard only while PhiliaTools' own Quick Shulker box is open, so
 * restocking can actually take place. A GUI opened by the user still stops
 * the tool exactly as before.
 */
@Mixin(targets = "lpctools.tools.fillingAssistant.PlaceBlockTick")
public abstract class LpcOldFillingGuiGuardMixin
{
    @Redirect(method = "onEndTick",
              at = @At(value = "INVOKE",
                       target = "Llpctools/util/GuiUtils;isInTextOrGui()Z"))
    private boolean redirectIsInTextOrGui()
    {
        return !LpcQuickShulkerBridge.isAutoShulkerGuiOpen() && GuiUtils.isInTextOrGui();
    }
}
