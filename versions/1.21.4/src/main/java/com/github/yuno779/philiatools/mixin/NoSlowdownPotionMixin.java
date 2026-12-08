package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** 禁用减速（普通）：缓慢药水与使用物品不再压低本地玩家的移动速度。 */
@Mixin(Player.class)
public abstract class NoSlowdownPotionMixin
{
    @Inject(method = "getSpeed", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noPotionSlow(CallbackInfoReturnable<Float> cir)
    {
        Player player = (Player) (Object) this;
        boolean itemSlow = Configs.Features.DISABLE_SLOWDOWN.getBooleanValue() && player.isUsingItem();
        boolean potionSlow = Configs.Features.DISABLE_SLOWDOWN.getBooleanValue()
                && player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if ((itemSlow || potionSlow) && Minecraft.getInstance().player == player)
        {
            cir.setReturnValue((float) player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        }
    }
}
