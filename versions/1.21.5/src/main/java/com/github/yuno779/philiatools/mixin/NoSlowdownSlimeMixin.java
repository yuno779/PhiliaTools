package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 禁用减速（普通）：取消粘液块的水平移动减速。
 *
 * <p>粘液块与其它减速方块机制不同：它没有设 speedFactor，减速完全来自
 * {@code friction=0.8}。原版 {@code getFrictionInfluencedSpeed} 用
 * {@code getSpeed() * 0.216 / friction³} 计算地面速度，friction=0.8 时只剩
 * 约 42% 速度；因此已有的 {@code getBlockSpeedFactor} 注入（针对灵魂沙/蜂蜜块）
 * 对粘液块无效，必须在这里单独处理。
 *
 * <p>只在「禁用减速」开启、本地玩家站在粘液块且着地时，按默认地面摩擦（0.6，
 * 此时公式恰好等于 getSpeed()）返回速度；空中与其它方块一律原样放行，
 * 冰面等加速摩擦也不受影响。
 */
@Mixin(LivingEntity.class)
public abstract class NoSlowdownSlimeMixin
{
    @Inject(method = "getFrictionInfluencedSpeed", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noSlimeSlow(float friction, CallbackInfoReturnable<Float> cir)
    {
        if (!Configs.Features.DISABLE_SLOWDOWN.getBooleanValue())
        {
            return;
        }
        if (!((Object) this instanceof Player) || Minecraft.getInstance().player != (Object) this)
        {
            return;
        }

        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.onGround())
        {
            return;
        }

        Level level = self.level();
        if (level == null)
        {
            return;
        }
        BlockState below = level.getBlockState(self.getBlockPosBelowThatAffectsMyMovement());
        if (below.is(Blocks.SLIME_BLOCK))
        {
            // friction=0.6 时 0.216 / 0.6³ = 1.0，等价于无减速的地面速度。
            cir.setReturnValue(self.getSpeed());
        }
    }
}
