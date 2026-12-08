package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/**
 * 移除 GUI 背景：只取消「游戏内」界面后那层使画面发黑的半透明背景，
 * 让背后正在渲染的游戏世界直接透出来。
 *
 * <p>必须限定{@code minecraft.level != null}（已载入世界）。主菜单 / 世界选择 /
 * 服务器列表这类界面本身没有游戏画面在背后，它们的背景是标题画面必需的，
 * 不能移除——否则整个界面变成纯黑。
 */
@Mixin(Screen.class)
public abstract class ScreenBackgroundMixin
{
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noGuiBackground(GuiGraphics graphics, int mouseX, int mouseY,
                                              float partialTick, CallbackInfo ci)
    {
        if (Configs.Features.REMOVE_GUI_BACKGROUND.getBooleanValue()
                && Minecraft.getInstance().level != null)
        {
            ci.cancel();
        }
    }
}
