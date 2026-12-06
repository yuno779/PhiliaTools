package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import lpctools.util.HandRestock;
import lpctools.util.HandRestock.IRestockTest;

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
}
