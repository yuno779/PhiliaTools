package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.feature.WalkOnSurfaceFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * 御风而行（水 / 岩浆部分）：让玩家像走平地一样站在液面顶层，不用任何 setPos 吸附。
 *
 * <p>采用与炽足兽（Strider）站岩浆完全相同的原版机制：
 * <ol>
 *   <li>{@code canStandOnFluid} 在液面顶层返回 true → 原版 {@code
 *       shouldTravelInFluid} 随之返回 false → 玩家走 {@code travelInAir}
 *       （真正的陆地移动逻辑，能走、能跳、能转向，手感与平地一致）；</li>
 *   <li>{@code travelInAir} 末尾给浮力并 {@code setOnGround(true)}，抵消重力
 *       让玩家站在液面不下沉、且能像地面一样起跳。</li>
 * </ol>
 *
 * <p>高处落液：一帧就能穿过液面进入深处，此时「头顶不是液体」的表面判定不成立。
 * 用 {@code travel} 开头记录「刚落入液面附近且仍在下落」的状态，让这一帧也走
 * 表面行走并清空摔落距离；状态在离开液体 / Shift / 飞行 / 旁观时清除。
 *
 * <p>边界：深水中不接管（{@code isOnSurface} 为 false），玩家仍能按空格上浮到
 * 顶层后自动进入表面行走；Shift、创造飞行、旁观一律不接管，按原版下沉 / 上升；
 * 岩浆伤害完全保留。细雪部分由 {@code PowderSnowSurfaceMixin} 单独处理。
 */
@Mixin(LivingEntity.class)
public abstract class WalkOnSurfaceTravelMixin
{
    /** 从高处落入液面附近后保持表面行走，直到离开液体或主动下潜。 */
    @Unique
    private boolean philia$landedFromAbove;

    /** 记录落液状态，并避免御风表面行走时因落地而摔血。 */
    @Inject(method = "travel", at = @At("HEAD"))
    private void philia$trackFluidLanding(Vec3 movement, CallbackInfo ci)
    {
        if (!((Object) this instanceof Player player)
                || Minecraft.getInstance().player != player)
        {
            return;
        }
        if (!WalkOnSurfaceFeature.isActive(player)
                || (!player.isInWater() && !player.isInLava()))
        {
            philia$landedFromAbove = false;
            return;
        }
        if (player.getDeltaMovement().y < -0.2D
                && WalkOnSurfaceFeature.isNearFluidTop(player, 4))
        {
            philia$landedFromAbove = true;
        }
        if (philia$landedFromAbove && player.fallDistance > 0.0F)
        {
            player.resetFallDistance();
        }
    }

    /** 液面顶层让原版判定为「可站在流体上」，从而走 travelInAir 陆地逻辑。 */
    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void philiaTools$standOnFluid(FluidState state, CallbackInfoReturnable<Boolean> cir)
    {
        if ((Object) this instanceof Player player
                && Minecraft.getInstance().player == player
                && WalkOnSurfaceFeature.isActive(player)
                && (player.isInWater() || player.isInLava())
                && (WalkOnSurfaceFeature.isOnSurface(player) || philia$landedFromAbove))
        {
            cir.setReturnValue(true);
        }
    }

    /**
     * 陆地逻辑在 onGround=false 时取的是 getFlyingSpeed()（约 0.02），
     * 会让液面移动明显慢于平地。表面行走时改用 getSpeed()，含疾跑属性加成。
     */
    @Inject(method = "getFlyingSpeed", at = @At("RETURN"), cancellable = true)
    private void philiaTools$groundSpeedOnSurface(CallbackInfoReturnable<Float> cir)
    {
        if ((Object) this instanceof Player player
                && Minecraft.getInstance().player == player
                && WalkOnSurfaceFeature.isActive(player)
                && (player.isInWater() || player.isInLava())
                && (WalkOnSurfaceFeature.isOnSurface(player) || philia$landedFromAbove))
        {
            cir.setReturnValue(player.getSpeed());
        }
    }

    /** 走陆地逻辑时，液面顶层给浮力站住 + 允许起跳；只在下降时抵消，跳跃速度保留。 */
    @Inject(method = "travelInAir", at = @At("TAIL"))
    private void philiaTools$holdOnFluidSurface(Vec3 movement, CallbackInfo ci)
    {
        if (!((Object) this instanceof Player player)
                || Minecraft.getInstance().player != player
                || !WalkOnSurfaceFeature.isActive(player)
                || (!player.isInWater() && !player.isInLava())
                || (!WalkOnSurfaceFeature.isOnSurface(player) && !philia$landedFromAbove))
        {
            return;
        }

        Vec3 v = player.getDeltaMovement();
        if (v.y < 0.0D)
        {
            // 只抵消下沉，保留空格起跳的正向速度。
            player.setDeltaMovement(v.x, 0.0D, v.z);
        }
        player.setOnGround(true);
        player.resetFallDistance();
    }
}