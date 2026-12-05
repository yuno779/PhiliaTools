package com.github.yuno779.philiatools.mixin;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import net.minecraft.world.item.ItemStack;

/** Newer LPCTools versions use Predicate&lt;ItemStack&gt; for restock tests. */
@Mixin(targets = "lpctools.util.HandRestock")
public abstract class LpcHandRestockNewMixin
{
    /** 「耐久工具保护」:搜索阶段就把低耐久工具判为不合格,让 LPC 选不中它。 */
    @Redirect(method = "search", at = @At(value = "INVOKE",
            target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"))
    private static boolean onRestockTest(Predicate<ItemStack> predicate, Object stack)
    {
        if (stack instanceof ItemStack item && LpcQuickShulkerBridge.isToolExcludedFromSearch(item))
        {
            return false;
        }
        return predicate.test((ItemStack) stack);
    }

    @Inject(method = "search", at = @At("RETURN"), cancellable = true)
    private static void onSearch(Predicate<ItemStack> restockTest, int offhandPriority,
                                 CallbackInfoReturnable<Integer> cir)
    {
        if (cir.getReturnValue() == -1)
        {
            LpcQuickShulkerBridge.tryOpenFor(restockTest, offhandPriority);
        }
    }

    @Inject(method = "restock", at = @At("HEAD"), cancellable = true)
    private static void onRestock(Predicate<ItemStack> restockTest, int offhandPriority,
                                  CallbackInfoReturnable<Integer> cir)
    {
        if (LpcQuickShulkerBridge.takeFromOpenBox(restockTest, offhandPriority))
        {
            cir.setReturnValue(64);
        }
    }
}
