package com.github.yuno779.philiatools.mixin;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import lpctools.util.GuiUtils;
import net.minecraft.world.item.ItemStack;

/** Keep newer LPCTools filling assistant alive while Quick Shulker is opening. */
@Mixin(targets = "lpctools.tools.fillingAssistant.FillingAssistantRunner")
public abstract class LpcNewFillingAssistantMixin
{
    @Redirect(method = "onEndTick",
              at = @At(value = "INVOKE",
                       target = "Llpctools/util/HandRestock;search(Ljava/util/function/Predicate;I)I"))
    private static int redirectSearch(Predicate<ItemStack> restockTest, int offhandPriority)
    {
        int result = LpcQuickShulkerBridge.invokeSearch(restockTest, offhandPriority);
        return result == -1 && LpcQuickShulkerBridge.isPending() ? 0 : result;
    }

    @Redirect(method = "onEndTick",
              at = @At(value = "INVOKE",
                       target = "Llpctools/util/GuiUtils;isInTextOrGui()Z"))
    private boolean redirectIsInTextOrGui()
    {
        return !LpcQuickShulkerBridge.isAutoShulkerGuiOpen() && GuiUtils.isInTextOrGui();
    }
}
