package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.render.TransparentBedrockModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//#if MC<260100
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.blaze3d.vertex.VertexConsumer;
//$$
//$$ import net.minecraft.client.renderer.block.ModelBlockRenderer;
//$$ import net.minecraft.client.renderer.block.model.BlockModelPart;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.Direction;
//$$ import net.minecraft.world.level.BlockAndTintGetter;
//$$ import net.minecraft.world.level.block.Blocks;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$
//$$ /**
//$$  * 透明基岩：客户端区块网格编译时，仅对非基岩方块解除朝向基岩一侧的面剔除；
//$$  * 基岩与基岩相邻的面保留原版剔除，不显示内部边框。
//$$  * 只作用于渲染剔除判定，不改动方块状态、遮挡形状、光照引擎、面阴影或自发光。
//$$  */
//$$ @Mixin(ModelBlockRenderer.class)
//$$ public abstract class BedrockFaceCullMixin
//$$ {
//$$     @Inject(method = "shouldRenderFace", at = @At("RETURN"), cancellable = true)
//$$     private static void philiaTools$renderFaceTowardsBedrock(BlockAndTintGetter level,
//$$                                                              BlockState state, boolean cull,
//$$                                                              Direction dir, BlockPos pos,
//$$                                                              CallbackInfoReturnable<Boolean> cir)
//$$     {
//$$         if (!cull || cir.getReturnValue() || !TransparentBedrockModel.isEnabled()
//$$                 || state.getBlock() == Blocks.BEDROCK)
//$$         {
//$$             return;
//$$         }
//$$         // pos 是调用方已按 dir 偏移后的邻格位置
//$$         if (level.getBlockState(pos).getBlock() == Blocks.BEDROCK)
//$$         {
//$$             cir.setReturnValue(true);
//$$         }
//$$     }
//$$
//$$     /** 贴基岩的方块仅关闭 AO（ambientocclusion: false），其余委托原值，不碰 shade 与光照。 */
//$$     @Redirect(method = "tesselateBlock",
//$$               at = @At(value = "INVOKE",
//$$                        target = "Lnet/minecraft/client/renderer/block/model/BlockModelPart;useAmbientOcclusion()Z"))
//$$     private boolean philiaTools$noAoNextToBedrock(BlockModelPart part,
//$$                                                   BlockAndTintGetter level, List<BlockModelPart> parts,
//$$                                                   BlockState state, BlockPos pos, PoseStack pose,
//$$                                                   VertexConsumer consumer, boolean cull, int packedLight)
//$$     {
//$$         return !TransparentBedrockModel.touchesBedrock(level, pos) && part.useAmbientOcclusion();
//$$     }
//#else
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 透明基岩：仅对非基岩方块解除朝向基岩一侧的面剔除；基岩与基岩相邻的面保留原版剔除。
 * 贴基岩方块仅关闭 AO（ambientocclusion: false），其余委托原值，不碰 shade 与光照。
 */
@Mixin(ModelBlockRenderer.class)
public abstract class BedrockFaceCullMixin
{
    @Inject(method = "shouldRenderFace", at = @At("RETURN"), cancellable = true)
    private void philiaTools$renderFaceTowardsBedrock(BlockAndTintGetter level, BlockState state,
                                                      Direction dir, BlockPos pos,
                                                      CallbackInfoReturnable<Boolean> cir)
    {
        if (!cir.getReturnValue() || !TransparentBedrockModel.isEnabled()
                || state.getBlock() == Blocks.BEDROCK)
        {
            return;
        }
        // pos 是调用方已按 dir 偏移后的邻格位置
        if (level.getBlockState(pos).getBlock() == Blocks.BEDROCK)
        {
            cir.setReturnValue(true);
        }
    }

    @Redirect(method = "tesselateBlock",
              at = @At(value = "INVOKE",
                       target = "Lnet/minecraft/client/renderer/block/dispatch/BlockStateModelPart;useAmbientOcclusion()Z"))
    private boolean philiaTools$noAoNextToBedrock(BlockStateModelPart part, BlockQuadOutput output,
                                                  float x, float y, float z,
                                                  BlockAndTintGetter level, BlockPos pos,
                                                  BlockState state, BlockStateModel model, long seed)
    {
        return !TransparentBedrockModel.touchesBedrock(level, pos) && part.useAmbientOcclusion();
    }
//#endif
}
