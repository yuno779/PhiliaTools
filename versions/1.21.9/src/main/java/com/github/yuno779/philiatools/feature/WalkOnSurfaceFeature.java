package com.github.yuno779.philiatools.feature;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;

/**
 * 御风而行：让本地玩家能像走平地一样走在水面、岩浆、细雪表面。
 *
 * <p>完全不使用 setPos / 隔空吸附。原理是让「表面行走模式」下的玩家走
 * 原版的陆地移动逻辑（travelInAir）：水面 / 岩浆靠 {@code shouldTravelInFluid}
 * 返回 false 切到陆地逻辑；细雪靠让碰撞形状变成完整方块直接站上去。
 * 因此移动手感与平地一致，能正常走、跳、转向，创造飞行与旁观完全不受影响。
 *
 * <p>按住 Shift 一律放弃表面行走，玩家按原版沉入液体 / 细雪；
 * 在深水里照常游泳，按空格上浮到表面后自动进入表面行走模式。
 * 岩浆伤害完全保留。
 */
public final class WalkOnSurfaceFeature
{
    private WalkOnSurfaceFeature()
    {
    }

    /** 功能是否对某个玩家生效（开启、是本地玩家、未 Shift、非创造飞行、非旁观）。 */
    public static boolean isActive(Player player)
    {
        return Configs.Features.WALK_ON_SURFACE.getBooleanValue()
                && player != null
                && net.minecraft.client.Minecraft.getInstance().player == player
                && !player.isCrouching()
                && !player.isSpectator()
                && !player.getAbilities().flying;
    }

    private static boolean isWaterOrLava(Level level, BlockPos pos)
    {
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) || fluid.is(FluidTags.LAVA);
    }

    /**
     * 判定玩家此刻是否「站在介质表面」——脚所在格是水/岩浆/细雪，且头顶那格已离开介质。
     * 只有真正浮到顶层才成立，深水深处、从侧面刚进入都不成立。
     */
    public static boolean isOnSurface(Player player)
    {
        if (!isActive(player))
        {
            return false;
        }
        Level level = player.level();
        BlockPos feet = player.blockPosition();
        BlockPos head = feet.above();

        boolean inFluid = isWaterOrLava(level, feet);
        boolean headInFluid = isWaterOrLava(level, head);
        boolean inSnow = level.getBlockState(feet).is(Blocks.POWDER_SNOW);

        // 液体：脚在液体里、头顶不是液体 -> 处于液面顶层。
        if (inFluid && !headInFluid)
        {
            return true;
        }
        // 细雪：脚所在格是细雪、头顶那格不是细雪 -> 站在细雪顶层。
        return inSnow && !level.getBlockState(head).is(Blocks.POWDER_SNOW);
    }

    /**
     * 从高处落入液体时，一帧就能穿过液面进入深处，此时「头顶不是液体」不成立。
     * 向上少数几格内若已离开液体，说明玩家仍紧邻液面，按表面行走处理，
     * 避免高速落液直接沉底。只做判定，绝不移动玩家坐标。
     */
    public static boolean isNearFluidTop(Player player, int range)
    {
        if (!isActive(player))
        {
            return false;
        }
        Level level = player.level();
        BlockPos feet = player.blockPosition();
        for (int i = 1; i <= range; i++)
        {
            FluidState above = level.getFluidState(feet.above(i));
            if (!above.is(FluidTags.WATER) && !above.is(FluidTags.LAVA))
            {
                return true;
            }
        }
        return false;
    }
}
