package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/**
 * 自动快捷盒取料期间,不让盒子 GUI 显示在屏幕上。
 * 参考 Litematica-Printer-Hana 的 MixinContainerScreenGuard:
 * 取消 setScreen 不会发送 container-close 包(不同于 screen.onClose),
 * 菜单仍在、点击照常发,只是玩家看不到盒子界面,因此不会闪烁、也不会
 * 占用键鼠导致无法转向或按快捷键停工具。用户手动打开的 GUI 不受影响。
 */
@Mixin(Minecraft.class)
public class LpcAutoShulkerScreenMixin
{
    //#if MC>=260200
    @Inject(method = "setScreenAndShow", at = @At("HEAD"), cancellable = true)
    //#else
    //$$    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    //#endif
    private void philiaTools$suppressAutoShulkerScreen(Screen screen, CallbackInfo ci)
    {
        if (!(screen instanceof AbstractContainerScreen<?> container))
        {
            return;
        }

        if (container.getMenu() != null
                && LpcQuickShulkerBridge.shouldSuppressAutomatedScreen(container.getMenu().containerId))
        {
            ci.cancel();
        }
    }
}
