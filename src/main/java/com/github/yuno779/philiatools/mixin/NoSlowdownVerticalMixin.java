package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 禁用减速增强：水中 / 岩浆里的上下移动像在空气里一样快且可操作，但出水高度保持原版。
 *
 * <p>与「更好的游泳」严格区分：本类<b>不</b>提供中性浮力、不漂浮、不松键悬停——
 * 那些是更好的游泳的效果。这里是「正常速度 + 可操作」：
 * <ul>
 *   <li>不按键：快速沉底，重力用接近陆地的 {@code gravity}（原版水中是
 *       {@code gravity / 16}，慢 16 倍）；</li>
 *   <li>按空格：给一个明显的上浮速度；按 Shift：给一个明显的下沉速度；</li>
 *   <li>出水：注入点在 {@code jumpOutOfFluid} 之前，出水那一下由原版固定 0.3
 *       覆盖，所以跳出水面的高度与原版一致，不会被加速带飞。</li>
 * </ul>
 *
 * <p>横向速度不在这里处理（由 {@code NoSlowdownFluidMixin} 负责）。
 *
 * <p>岩浆深处原版<b>不调用</b> {@code getFluidFallingAdjustedMovement}，
 * 而是把速度每帧乘 0.5；因此额外在 {@code travelInLava} 的 TAIL 注入同一套纵向控制，
 * 覆盖那次衰减，浅层仍交给原版以保持出水高度。
 */
@Mixin(LivingEntity.class)
public abstract class NoSlowdownVerticalMixin
{
    /** 上浮 / 下沉速度相对陆地 getSpeed() 的倍数，与横向提速保持一致（正常走路速度）。 */
    private static final double VERTICAL_FACTOR = 3.0D;

    /**
     * 注入水中纵向调整（位于 jumpOutOfFluid 之前）。
     * gravity 参数：原版传入 getEffectiveGravity()（默认约 0.08）。
     */
    @Inject(method = "getFluidFallingAdjustedMovement", at = @At("RETURN"), cancellable = true)
    private void philiaTools$fluidVertical(double gravity, boolean falling, Vec3 vec,
                                           CallbackInfoReturnable<Vec3> cir)
    {
        if (!philiaTools$enabled()
                || !((Object) this instanceof Player)
                || Minecraft.getInstance().player != (Object) this)
        {
            return;
        }

        LocalPlayer player = (LocalPlayer) (Object) this;
        if (!player.isInWater() && !player.isInLava())
        {
            return;
        }

        Vec3 result = cir.getReturnValue();
        double y = philiaTools$verticalY(player, vec.y, gravity);
        cir.setReturnValue(new Vec3(result.x, y, result.z));
    }

    /**
     * 岩浆深处：原版只把速度乘 0.5，且此处不调用 getFluidFallingAdjustedMovement，
     * 因此纵向注入在深处够不着。改在 travelInLava 末尾接管。
     *
     * <p>只在「深处」（fluidHeight > jumpThreshold）覆盖：浅层仍走原版的
     * getFluidFallingAdjustedMovement 与 jumpOutOfFluid，出水高度保持原版 0.3。
     * 用 TAIL 是因为 jumpOutOfFluid 是 private 方法，@At(INVOKE) 的分层映射无法解析它
     * （dev32 就是因此启动崩溃）。
     */
    @Inject(method = "travelInLava", at = @At("TAIL"))
    private void philiaTools$lavaVertical(Vec3 input, double gravity,
                                          boolean falling, double d, CallbackInfo ci)
    {
        if (!philiaTools$enabled()
                || !((Object) this instanceof Player player)
                || Minecraft.getInstance().player != player
                || !player.isInLava())
        {
            return;
        }

        // 浅层交给原版：那里会调用 getFluidFallingAdjustedMovement（我们的纵向注入
        // 已覆盖）和 jumpOutOfFluid（保持出水高度）。深处才需要这里接管。
        if (player.getFluidHeight(FluidTags.LAVA) <= player.getFluidJumpThreshold())
        {
            return;
        }

        Vec3 v = player.getDeltaMovement();
        double y = philiaTools$verticalY((LocalPlayer) player, v.y, gravity);
        player.setDeltaMovement(v.x, y, v.z);
    }

    private static boolean philiaTools$enabled()
    {
        return Configs.Features.DISABLE_SLOWDOWN_ENHANCED.getBooleanValue();
    }

    /** 单开增强：快速沉底 + 按键正常速度；与更好的游泳共存：松键悬停不沉。 */
    private static double philiaTools$verticalY(LocalPlayer player, double currentY, double gravity)
    {
        var keys = player.input.keyPresses;
        boolean jump = keys.jump();
        boolean shift = keys.shift();

        // 上浮 / 下沉速度 = 正常走路速度（与横向 getSpeed()*3.0 一致）。
        double walkSpeed = player.getSpeed() * VERTICAL_FACTOR;

        if (jump != shift)
        {
            return jump ? walkSpeed : -walkSpeed;
        }
        if (Configs.Features.BETTER_SWIM.getBooleanValue())
        {
            // 共存：更好的游泳保留中性浮力漂浮，不保留重力 -> 松键悬停不沉。
            // 水 / 岩浆逻辑相同。
            return 0.0D;
        }
        // 单开禁用减速增强：像空气一样快速沉底（gravity 而非原版 gravity/16）。
        return currentY - gravity;
    }
}