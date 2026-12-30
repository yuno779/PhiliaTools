package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.render.TransparentBedrockModel;

import net.minecraft.util.RandomSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 透明基岩：仅对非基岩方块解除朝向基岩一侧的面剔除；基岩与基岩相邻的面保留原版剔除。
 * 贴基岩方块仅关闭 AO（ambientocclusion: false），其余委托原值，不碰 shade 与光照。
 */
@Mixin(ModelBlockRenderer.class)
public abstract class BedrockFaceCullMixin
{
    @Redirect(method = {"tesselateWithAO", "tesselateWithoutAO"},
              at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;shouldRenderFace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)Z"))
    private static boolean philiaTools$renderFaceTowardsBedrock(BlockState state,
                                                                BlockGetter level, BlockPos pos,
                                                                Direction dir, BlockPos adjacentPos)
    {
        if (TransparentBedrockModel.isEnabled() && state.getBlock() != Blocks.BEDROCK
                && level.getBlockState(adjacentPos).getBlock() == Blocks.BEDROCK)
        {
            return true;
        }
        return Block.shouldRenderFace(state, level, pos, dir, adjacentPos);
    }

    @Redirect(method = "tesselateBlock",
              at = @At(value = "INVOKE",
                       target = "Lnet/minecraft/client/resources/model/BakedModel;useAmbientOcclusion()Z"))
    private boolean philiaTools$noAoNextToBedrock(BakedModel model, BlockAndTintGetter level,
                                                  BakedModel modelArg, BlockState state, BlockPos pos,
                                                  PoseStack pose, VertexConsumer consumer,
                                                  boolean cull, RandomSource random, long seed,
                                                  int packedLight)
    {
        return !TransparentBedrockModel.touchesBedrock(level, pos) && model.useAmbientOcclusion();
    }
}
