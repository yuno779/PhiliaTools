package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 禁用减速（普通）：让本地玩家在粘液块上的移动手感与普通方块完全一致
 * ——走路、疾跑不减速，松开方向键立即停住，不再像冰面那样一直滑。
 *
 * <p>粘液块的减速由两处独立机制造成，缺一不可：
 * <ol>
 *   <li>目标速度：{@code getFrictionInfluencedSpeed} 以
 *       {@code getSpeed() * 0.216 / friction³} 计算，friction=0.8 时只剩约 42% 速度，
 *       表现为走路/疾跑被大幅减速。下面的 {@code @Inject} 直接返回 {@code getSpeed()}。</li>
 *   <li>水平惯性：{@code travelInAir} 每帧把水平速度乘以 {@code friction * 0.91}，
 *       friction=0.8（接近冰的 0.98）使松开按键后长时间滑行；普通方块为 0.6。
 *       下面的 {@code @Redirect} 把粘液块在此处的摩擦替换为普通方块基准，
 *       水平衰减随之恢复为普通方块手感。</li>
 * </ol>
 *
 * <p>只在「禁用减速」开启、本地玩家着地站在粘液块上时生效；其它方块、
 * 空中移动与冰面加速摩擦一律原样放行。仅影响客户端预测，服务端与其它玩家不受影响。
 */
@Mixin(LivingEntity.class)
public abstract class NoSlowdownSlimeMixin
{
    /** 起步与疾跑的目标速度：粘液块上直接采用无减速的地面速度。 */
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

    /**
     * 水平惯性：把粘液块在 {@code travelInAir} 中参与摩擦计算的摩擦系数替换为
     * 普通方块基准，使松开方向键后水平速度按普通方块速率衰减、立即停住。
     *
     * <p>此处只改碰撞摩擦读取点，不改变粘液块的实际摩擦属性，也不影响其它实体。
     */
    @Redirect(
            method = "travelInAir",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;getFriction()F"))
    private float philiaTools$slimeFrictionLikeNormal(Block block)
    {
        if (Configs.Features.DISABLE_SLOWDOWN.getBooleanValue()
                && Minecraft.getInstance().player == (Object) this
                && block == Blocks.SLIME_BLOCK)
        {
            // 普通方块（石头）的摩擦系数作为基准，保证与平地手感一致。
            return Blocks.STONE.getFriction();
        }
        return block.getFriction();
    }
}
