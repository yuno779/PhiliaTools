package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.config.Configs;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** 禁用视野遮挡：移除南瓜块遮罩与入水后的蓝色全屏遮罩。 */
@Mixin(ScreenEffectRenderer.class)
public abstract class ViewObstructionScreenEffectMixin
{
    @Shadow
    private static BlockState getViewBlockingState(Player player)
    {
        return null;
    }

    @Shadow
    private static void renderWater(Minecraft minecraft, PoseStack poseStack, MultiBufferSource bufferSource)
    {
    }

    @Redirect(method = "renderScreenEffect",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;getViewBlockingState(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState philiaTools$noBlockViewMask(Player player)
    {
        if (Configs.Features.DISABLE_VIEW_OBSTRUCTION.getBooleanValue())
        {
            return null;
        }
        return getViewBlockingState(player);
    }

    @Redirect(method = "renderScreenEffect",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;renderWater(Lnet/minecraft/client/Minecraft;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V"))
    private void philiaTools$noWaterViewMask(Minecraft minecraft, PoseStack poseStack, MultiBufferSource bufferSource)
    {
        if (Configs.Features.DISABLE_VIEW_OBSTRUCTION.getBooleanValue())
        {
            return;
        }
        renderWater(minecraft, poseStack, bufferSource);
    }
}
