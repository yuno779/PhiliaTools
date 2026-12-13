package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 水墙保护：阻止玩家把方块放进流动水中，避免破坏水墙或堵塞水道。
 *
 * <p>拦截点选在客户端的放置总入口 {@link MultiPlayerGameMode#useItemOn}，
 * 因此在单人游戏与多人游戏中都能拦住玩家自己的放置意图，且不会向服务端
 * 发出这次放置。只有手持可放置方块、且原版计算出的目标格恰好是流动水时
 * 才取消；水源格（{@link FluidState#isSource()}）与其他物品不受影响。
 *
 * <p>目标格用原版的 {@link BlockPlaceContext#getClickedPos()} 计算，与
 * {@link BlockItem#place} 真正放置的位置完全一致，避免按被点击格简单推断
 * 而误判相邻面。
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class WaterWallProtectionMixin
{
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void philiaTools$blockPlacingIntoFlowingWater(LocalPlayer player, InteractionHand hand,
                                                          BlockHitResult hitResult,
                                                          CallbackInfoReturnable<InteractionResult> cir)
    {
        if (!Configs.Features.WATER_WALL_PROTECTION.getBooleanValue())
        {
            return;
        }

        if (hitResult.getType() != HitResult.Type.BLOCK)
        {
            return;
        }

        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof BlockItem))
        {
            return;
        }

        BlockPlaceContext context = new BlockPlaceContext(player, hand, stack, hitResult);
        BlockPos target = context.getClickedPos();
        FluidState fluid = player.level().getFluidState(target);

        // 仅拦截流动水；水源格允许正常放置。
        if (fluid.is(Fluids.WATER) && !fluid.isSource())
        {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
