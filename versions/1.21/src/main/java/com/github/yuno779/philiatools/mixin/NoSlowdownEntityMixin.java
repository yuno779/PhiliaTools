package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.feature.WalkOnSurfaceFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 禁用减速（普通）：本地玩家在灵魂沙、蜂蜜块、蜘蛛网等方块上的速度系数固定为 1，
 * 并取消细雪陷入减速。只影响客户端预测，其他玩家和服务器逻辑不受影响。
 *
 * <p>按约定，「禁用减速增强」只负责水中/岩浆中的减速；这里的所有非液体减速
 * 一律只看普通的「禁用减速」开关。
 */
@Mixin(Entity.class)
public abstract class NoSlowdownEntityMixin
{
    @Inject(method = "getBlockSpeedFactor", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noBlockSlowdown(CallbackInfoReturnable<Float> cir)
    {
        if (Configs.Features.DISABLE_SLOWDOWN.getBooleanValue()
                && Minecraft.getInstance().player == (Object) this)
        {
            cir.setReturnValue(1.0F);
        }
    }

    @Inject(
            method = "makeStuckInBlock(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void philiaTools$noPowderSnowSlow(BlockState state, Vec3 motionMultiplier, CallbackInfo ci)
    {
        if (Minecraft.getInstance().player != (Object) this)
        {
            return;
        }

        boolean disableNormal = Configs.Features.DISABLE_SLOWDOWN.getBooleanValue();
        // 御风而行：玩家稳稳站在细雪顶层时移动手感应与平地一致，取消细雪陷入减速；
        // 按住 Shift 下沉时仍保留原版减速。
        boolean surfaceWalkingSnow = state.is(Blocks.POWDER_SNOW)
                && (Object) this instanceof Player player
                && WalkOnSurfaceFeature.isActive(player)
                && WalkOnSurfaceFeature.isOnSurface(player);

        if ((state.is(Blocks.POWDER_SNOW) && (disableNormal || surfaceWalkingSnow))
                || (state.is(Blocks.COBWEB) && disableNormal))
        {
            ((Entity) (Object) this).resetFallDistance();
            ci.cancel();
        }
    }
}
