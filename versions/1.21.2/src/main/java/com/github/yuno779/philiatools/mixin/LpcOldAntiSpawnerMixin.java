package com.github.yuno779.philiatools.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import lpctools.util.HandRestock;
import lpctools.util.HandRestock.IRestockTest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Keep the old anti-spawner alive while Quick Shulker is opening. */
@Mixin(targets = "lpctools.tools.antiSpawner.AntiSpawnerRunner")
public abstract class LpcOldAntiSpawnerMixin
{
    @Redirect(method = "onEndTick",
              at = @At(value = "INVOKE",
                       target = "Llpctools/util/HandRestock;search(Llpctools/util/HandRestock$IRestockTest;I)I"))
    private static int redirectSearch(IRestockTest restockTest, int offhandPriority)
    {
        int result = HandRestock.search(restockTest, offhandPriority);
        return result == -1 && LpcQuickShulkerBridge.isPending() ? 0 : result;
    }

    /**
     * Old anti-spawner returns early when {@code client.screen != null}. Treat
     * our own Quick Shulker box as "no screen" so the tool keeps running while
     * it pulls blocks out; any GUI the user opens by hand still stops it.
     */
    @Redirect(method = "onEndTick",
              at = @At(value = "FIELD",
                       target = "Lnet/minecraft/client/Minecraft;screen:Lnet/minecraft/client/gui/screens/Screen;",
                       opcode = Opcodes.GETFIELD))
    private Screen redirectScreen(Minecraft client)
    {
        return LpcQuickShulkerBridge.isAutoShulkerGuiOpen() ? null : client.screen;
    }
}
