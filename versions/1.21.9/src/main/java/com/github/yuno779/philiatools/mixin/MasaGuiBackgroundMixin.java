package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import fi.dy.masa.malilib.gui.GuiBase;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 移除GUI背景：取消 MaLiLib / masa 系界面后那层使画面发黑的半透明背景。
 *
 * <p>MaLiLib 的 {@code renderBackground} 是空实现，真正画黑遮罩的是
 * {@code drawScreenBackground}，它调用 RenderUtils.drawRect(..., 0xB0000000)。
 */
@Mixin(GuiBase.class)
public abstract class MasaGuiBackgroundMixin
{
    @Inject(method = "drawScreenBackground", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noMasaGuiBackground(GuiGraphics context, int mouseX, int mouseY,
                                                 CallbackInfo ci)
    {
        if (Configs.Features.REMOVE_GUI_BACKGROUND.getBooleanValue())
        {
            ci.cancel();
        }
    }
}
