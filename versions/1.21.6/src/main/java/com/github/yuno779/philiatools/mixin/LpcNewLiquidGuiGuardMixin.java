package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import lpctools.util.GuiUtils;

/**
 * Newer LPCTools liquid cleaner stops the tool whenever a GUI is open. Keep it
 * alive only while our own Quick Shulker box is open, so filler blocks can be
 * taken out of the box. A GUI the user opens by hand still stops the tool.
 */
@Mixin(targets = "lpctools.tools.liquidCleaner.LiquidCleanerRunner")
public abstract class LpcNewLiquidGuiGuardMixin
{
    @Redirect(method = "onEndTick",
              at = @At(value = "INVOKE",
                       target = "Llpctools/util/GuiUtils;isInTextOrGui()Z"))
    private boolean redirectIsInTextOrGui()
    {
        return !LpcQuickShulkerBridge.isAutoShulkerGuiOpen() && GuiUtils.isInTextOrGui();
    }
}
