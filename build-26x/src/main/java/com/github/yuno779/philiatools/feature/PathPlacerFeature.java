package com.github.yuno779.philiatools.feature;

import com.github.yuno779.philiatools.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Lays the held flat block under the feet and one step ahead while walking. */
public final class PathPlacerFeature
{
    /** Swing the main hand across all 26.x LivingEntity.swing signatures. */
    private static void swingHand(net.minecraft.world.entity.LivingEntity player)
    {
        try
        {
            for (java.lang.reflect.Method m : player.getClass().getMethods())
            {
                if (!m.getName().equals("swing") || m.getParameterCount() != 1)
                {
                    continue;
                }
                m.invoke(player, InteractionHand.MAIN_HAND);
                return;
            }
            // 26.3+: swing(InteractionHand, SwingAnimation, boolean)
            Class<?> anim = Class.forName("net.minecraft.world.item.component.SwingAnimation");
            java.lang.reflect.Field def = anim.getField("DEFAULT");
            player.getClass().getMethod("swing", InteractionHand.class, anim, boolean.class)
                    .invoke(player, InteractionHand.MAIN_HAND, def.get(null), false);
        }
        catch (Throwable ignored)
        {
        }
    }

    private PathPlacerFeature()
    {
    }

    public static void tick()
    {
        Minecraft mc = Minecraft.getInstance();

        if (fi.dy.masa.malilib.util.GuiUtils.getCurrentScreen() != null || mc.gameMode == null || mc.level == null)
        {
            return;
        }

        LocalPlayer player = mc.player;

        if (player == null || !Configs.Features.PATH_PLACE.getBooleanValue())
        {
            return;
        }

        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof BlockItem) || player.isSpectator())
        {
            return;
        }

        BlockPos feet = player.blockPosition();
        placeAt(player, feet);

        if (Configs.Features.PATH_PLACE_PREDICT.getBooleanValue())
        {
            Vec3 motion = player.getDeltaMovement();

            if (motion.horizontalDistanceSqr() > 0.01)
            {
                int dx = Math.abs(motion.x) > Math.abs(motion.z) ? Integer.signum((int) Math.signum(motion.x)) : 0;
                int dz = dx == 0 ? Integer.signum((int) Math.signum(motion.z)) : 0;

                if (dx != 0 || dz != 0)
                {
                    placeAt(player, feet.offset(dx, 0, dz));
                }
            }
        }
    }

    private static void placeAt(LocalPlayer player, BlockPos target)
    {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        BlockState current = level.getBlockState(target);

        if (!current.canBeReplaced())
        {
            return;
        }

        BlockPos support = target.below();
        BlockState supportState = level.getBlockState(support);

        if (!supportState.isSolid())
        {
            return;
        }

        Vec3 hitVec = Vec3.atCenterOf(support).add(0.0, 0.5, 0.0);
        BlockHitResult hit = new BlockHitResult(hitVec, Direction.UP, support, false);
        mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        swingHand(player);
    }
}
