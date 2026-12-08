package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.feature.WalkOnSurfaceFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * 御风而行：水面表面行走时允许疾跑。
 *
 * <p>原版把「站在水里但头没入水」判为浅水（isInShallowWater），
 * 疾跑条件 isSprintingPossible 见到浅水就直接拒绝，于是液面上只能走路速度。
 * 表面行走时按陆地处理，这里让浅水判定返回 false，疾跑即可正常开启。
 * 只在御风生效时改动，深水游泳 / Shift 下潜 / 飞行 / 旁观全部不受影响。
 */
@Mixin(Entity.class)
public abstract class WalkOnSurfaceSprintMixin
{
    @Inject(method = "isInShallowWater", at = @At("HEAD"), cancellable = true)
    private void philiaTools$allowSprintOnSurface(CallbackInfoReturnable<Boolean> cir)
    {
        if ((Object) this instanceof Player player
                && Minecraft.getInstance().player == player
                && WalkOnSurfaceFeature.isActive(player)
                && (player.isInWater() || player.isInLava()))
        {
            cir.setReturnValue(false);
        }
    }
}