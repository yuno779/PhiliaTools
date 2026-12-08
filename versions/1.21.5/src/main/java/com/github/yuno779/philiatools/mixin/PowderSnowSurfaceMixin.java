package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.feature.WalkOnSurfaceFeature;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.PowderSnowBlock;

/**
 * 御风而行（细雪部分）：让表面行走模式下的本地玩家把细雪当作完整方块站上去，
 * 于是细雪表面像平地一样能走、跳、转向——不使用 setPos 吸附。
 *
 * <p>原版 {@code canEntityWalkOnPowderSnow} 只有穿皮革靴 / 特定生物才返回 true，
 * 让 {@code getCollisionShape} 给出完整方块碰撞。这里对开启御风而行、未 Shift、
 * 非飞行的本地玩家也返回 true，效果等同于「永远穿着皮革靴站在细雪上」。
 * Shift / 创造飞行 / 旁观时不干预，玩家按原版陷入细雪。
 *
 * <p>陷入细雪时的 stuck 减速由 {@code NoSlowdownEntityMixin} 在御风而行开启时
 * 同样取消（见该类 makeStuckInBlock 注入），保证细雪上移动手感与平地一致。
 */
@Mixin(PowderSnowBlock.class)
public abstract class PowderSnowSurfaceMixin
{
    @Inject(method = "canEntityWalkOnPowderSnow", at = @At("HEAD"), cancellable = true)
    private static void philiaTools$walkOnPowderSnow(Entity entity, CallbackInfoReturnable<Boolean> cir)
    {
        if (entity instanceof Player player
                && WalkOnSurfaceFeature.isActive(player))
        {
            cir.setReturnValue(true);
        }
    }
}
