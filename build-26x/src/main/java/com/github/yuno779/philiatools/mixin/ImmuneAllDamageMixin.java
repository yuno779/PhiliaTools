package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;

/**
 * 免疫一切伤害：单人模式下取消本地玩家的所有 hurtServer() 伤害。
 *
 * <p>不添加任何状态效果，因此状态栏不会显示抗性提升图标；多人模式下功能不生效。
 */
@Mixin(Player.class)
public abstract class ImmuneAllDamageMixin
{
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void philiaTools$immuneAllDamage(ServerLevel level, DamageSource source, float amount,
                                              CallbackInfoReturnable<Boolean> cir)
    {
        if (!Configs.Features.IMMUNE_ALL_DAMAGE.getBooleanValue())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.hasSingleplayerServer())
        {
            return;
        }

        Player target = (Player) (Object) this;
        if (target.getUUID().equals(mc.player.getUUID()))
        {
            cir.setReturnValue(false);
        }
    }
}
