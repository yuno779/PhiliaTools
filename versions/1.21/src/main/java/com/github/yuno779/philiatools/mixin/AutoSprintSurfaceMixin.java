package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.feature.WalkOnSurfaceFeature;
import com.github.yuno779.philiatools.util.TweakerooSprintBridge;

import net.minecraft.client.player.LocalPlayer;

/**
 * 御风而行 + Tweakeroo 永久疾跑：让水面表面行走也能自动疾跑。
 *
 * <p>双击 W 的原版疾跑路径已由 WalkOnSurfaceSprintMixin 放行；但 Tweakeroo 的
 * 「永久疾跑」（自动疾跑）判定带 {@code !isInWater()}，身体在水里时它直接拒绝，
 * 于是开自动疾跑也跑不起来。全局改 isInWater() 会破坏御风与游泳，故改为在
 * aiStep 末尾补一刀：仅当 Tweakeroo 永久疾跑开启、正站在液面、且有前进输入时
 * 设疾跑，下一帧原版 shouldStopRunSprinting 因浅水注入已放行而保持。
 */
@Mixin(LocalPlayer.class)
public abstract class AutoSprintSurfaceMixin
{
    @Inject(method = "aiStep", at = @At("TAIL"))
    private void philiaTools$autoSprintOnSurface(CallbackInfo ci)
    {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (!WalkOnSurfaceFeature.isActive(player)
                || player.isSprinting()
                || !(player.input.forwardImpulse > 0.0F)
                || !WalkOnSurfaceFeature.isOnSurface(player)
                || !TweakerooSprintBridge.isPermanentSprintEnabled())
        {
            return;
        }
        player.setSprinting(true);
    }
}
