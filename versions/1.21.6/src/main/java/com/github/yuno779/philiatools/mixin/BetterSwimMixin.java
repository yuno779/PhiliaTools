package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/**
 * 更好的游泳：水中静止漂浮时不水流冲走。
 *
 * <p>水流推力（{@code isPushedByFluid}）在玩家于水中时关闭。
 * 横向速度提升由 {@code WaterLateralSpeedMixin} 统一处理，纵向（重力、上浮、
 * 气泡柱推力、松开空格/Shift 急停）完全不碰，因此与「禁用减速」系列共存时
 * 只叠加横向提速，不互相抵消。
 */
@Mixin(Player.class)
public abstract class BetterSwimMixin
{
    @Inject(method = "isPushedByFluid", at = @At("HEAD"), cancellable = true)
    private void philiaTools$ignoreWaterCurrent(CallbackInfoReturnable<Boolean> cir)
    {
        if (Configs.Features.BETTER_SWIM.getBooleanValue()
                && Minecraft.getInstance().player == (Object) this
                && ((Player) (Object) this).isInWater())
        {
            cir.setReturnValue(false);
        }
    }
}
