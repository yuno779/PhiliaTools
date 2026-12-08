package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.gui.screens.Screen;

/** 传送门GUI：穿过地狱门等传送门时允许打开界面。 */
@Mixin(Screen.class)
public abstract class PortalGuiMixin
{
    @Inject(method = "isAllowedInPortal", at = @At("HEAD"), cancellable = true)
    private void philiaTools$allowGuiInPortal(CallbackInfoReturnable<Boolean> cir)
    {
        if (Configs.Features.PORTAL_GUI.getBooleanValue())
        {
            cir.setReturnValue(true);
        }
    }
}
