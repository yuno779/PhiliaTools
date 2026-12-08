package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 水中 / 岩浆中的横向移动按陆地手感处理：干脆、无惯性、方向正确，纵向行为完全不变。
 *
 * <p>服务于两个开关，二者可共存、只处理一次：
 * <ul>
 *   <li>禁用减速增强：不再用 {@code shouldTravelInFluid=false} 跳过整个游泳逻辑
 *       （那会让玩家失去浮力、被正常重力压到水底，见清单第 8 条）。</li>
 *   <li>更好的游泳：需要横向速度提升且移动干脆，上下完全不动。</li>
 * </ul>
 *
 * <p>方向：原版 {@code moveRelative} 会把局部输入（x=左右, z=前后）按
 * {@code yRot} 旋转成世界坐标。旧实现直接把 {@code input.x/z} 当世界方向叠加，
 * 面朝北时前进被加成世界 +Z —— 这正是「按前进键反而后退」的根因。
 * 这里复用同一套旋转公式。
 *
 * <p>惯性：原版水阻 0.8 让松开按键后仍长距离滑行。这里在 travel 结束时
 * 直接把水平速度设定为目标值（有输入）/ 归零（无输入），因此起步、转向、
 * 停下都很干脆；{@code deltaMovement.y} 始终原样保留，重力、上浮、
 * 气泡柱推力、松开空格/Shift 的纵向急停全部按原版运行。
 */
@Mixin(LivingEntity.class)
public abstract class NoSlowdownFluidMixin
{
    /** 禁用减速增强：水中横向目标速度相对陆地 getSpeed() 的倍数。 */
    private static final double ENHANCED_LATERAL_FACTOR = 3.0D;

    /**
     * 更好的游泳单开时的补偿：中性浮力让 onGround() 恒为 false，原版
     * travelInWater 会把水中移动效率乘 0.5，导致横向反而比不开还慢。
     * 这里把目标速度放大到正常走路速度的约 1.2 倍（0.5 的惩罚被这里的目标
     * 速度直接覆盖），使实测水域横向约 2.5 m/s。
     */
    private static final double BETTER_SWIM_LATERAL_FACTOR = 1.25D;

    /**
     * 横向控制由两个开关提供，共存时以「禁用减速增强」为准：
     * <ul>
     *   <li>禁用减速增强：横向提到正常走路速度（ENHANCED_LATERAL_FACTOR）；</li>
     *   <li>更好的游泳单开：仅补偿水中效率减半，略快于原版。</li>
     * </ul>
     */
    private static boolean philiaTools$enabled(LivingEntity self)
    {
        return Configs.Features.DISABLE_SLOWDOWN_ENHANCED.getBooleanValue()
                || Configs.Features.BETTER_SWIM.getBooleanValue();
    }

    private static double philiaTools$lateralFactor()
    {
        return Configs.Features.DISABLE_SLOWDOWN_ENHANCED.getBooleanValue()
                ? ENHANCED_LATERAL_FACTOR
                : BETTER_SWIM_LATERAL_FACTOR;
    }

    @Inject(method = "travelInWater", at = @At("TAIL"))
    private void philiaTools$crispLateralInWater(Vec3 input, double gravity,
                                                  boolean falling, double d, CallbackInfo ci)
    {
        philiaTools$applyLateral((LivingEntity) (Object) this, input);
    }

    @Inject(method = "travelInLava", at = @At("TAIL"))
    private void philiaTools$crispLateralInLava(Vec3 input, double gravity,
                                                 boolean falling, double d, CallbackInfo ci)
    {
        philiaTools$applyLateral((LivingEntity) (Object) this, input);
    }

    private static void philiaTools$applyLateral(LivingEntity self, Vec3 input)
    {
        if (!philiaTools$enabled(self) || Minecraft.getInstance().player != (Object) self)
        {
            return;
        }

        Vec3 v = self.getDeltaMovement();
        double inX = input.x;
        double inZ = input.z;
        double len = Math.sqrt(inX * inX + inZ * inZ);

        if (len > 1.0E-7D)
        {
            // 与 Entity.getInputVector 相同的 yRot 旋转：局部 (x=左右, z=前后) -> 世界 (x, z)
            float rad = self.getYRot() * 0.017453292F;
            double sin = Mth.sin(rad);
            double cos = Mth.cos(rad);
            double nx = inX / len;
            double nz = inZ / len;
            double worldX = nx * cos - nz * sin;
            double worldZ = nz * cos + nx * sin;

            double target = self.getSpeed() * philiaTools$lateralFactor();
            self.setDeltaMovement(worldX * target, v.y, worldZ * target);
        }
        else
        {
            // 无输入立即停住水平滑行，去掉水中惯性；纵向保持原样。
            self.setDeltaMovement(0.0D, v.y, 0.0D);
        }
    }
}
