package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import lpctools.util.HandRestock;
import lpctools.util.HandRestock.IRestockTest;
import net.minecraft.world.item.ItemStack;

/** LPCTools 0.5.x uses IRestockTest instead of Predicate&lt;ItemStack&gt;. */
@Mixin(HandRestock.class)
public final class LpcHandRestockOldMixin
{
    /**
     * 「耐久工具保护」:在 LPC 搜索补料候选时就把低耐久工具判为不合格,
     * 让 LPC 根本选不中它,而不是选中后再暂存。
     */
    @Redirect(method = "search", at = @At(value = "INVOKE",
            target = "Llpctools/util/HandRestock$IRestockTest;isStackOk(Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean onRestockTest(IRestockTest test, ItemStack stack)
    {
        if (LpcQuickShulkerBridge.isToolExcludedFromSearch(stack))
        {
            return false;
        }
        // LPCTools 的接口形参是中间名 class_1799,这里走与 asPredicate 相同的
        // 反射调用,避免编译期类型不匹配。
        return LpcQuickShulkerBridge.testLegacy(test, stack);
    }

    @Inject(method = "search", at = @At("RETURN"), cancellable = true)
    private static void onSearch(IRestockTest restockTest, int offhandPriority,
                                 CallbackInfoReturnable<Integer> cir)
    {
        if (cir.getReturnValue() == -1)
        {
            LpcQuickShulkerBridge.tryOpenFor(LpcQuickShulkerBridge.asPredicate(restockTest), offhandPriority);
        }
    }

    @Inject(method = "restock", at = @At("HEAD"), cancellable = true)
    private static void onRestock(IRestockTest restockTest, int offhandPriority,
                                  CallbackInfoReturnable<Integer> cir)
    {
        if (LpcQuickShulkerBridge.takeFromOpenBox(
                LpcQuickShulkerBridge.asPredicate(restockTest), offhandPriority))
        {
            cir.setReturnValue(64);
        }
    }
}
