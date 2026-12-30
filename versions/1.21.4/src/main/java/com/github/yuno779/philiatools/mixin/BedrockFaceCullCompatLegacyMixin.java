package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.render.TransparentBedrockModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 通用区块渲染器（0.6.x 架构）的面剔除兼容入口：仅对非基岩方块解除朝向基岩一侧的面剔除，
 * 并仅对贴基岩方块关闭 AO。不引用任何第三方类型，不改动光照、面阴影或自发光；
 * 仅在检测到对应渲染器类时由 Mixin 插件按需加载。
 */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.frapi.render.AbstractBlockRenderContext")
public abstract class BedrockFaceCullCompatLegacyMixin
{
    @Shadow
    protected BlockAndTintGetter level;

    @Shadow
    protected BlockPos pos;

    @Shadow
    protected BlockState state;

    @Shadow
    protected boolean useAmbientOcclusion;

    @Inject(method = "isFaceCulled", at = @At("RETURN"), cancellable = true)
    private void philiaTools$renderFaceTowardsBedrock(Direction face,
                                                      CallbackInfoReturnable<Boolean> cir)
    {
        if (!cir.getReturnValue() || !TransparentBedrockModel.isEnabled()
                || this.level == null || this.pos == null || this.state == null
                || this.state.getBlock() == Blocks.BEDROCK)
        {
            return;
        }
        if (this.level.getBlockState(this.pos.relative(face)).getBlock() == Blocks.BEDROCK)
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "prepareAoInfo", at = @At("RETURN"))
    private void philiaTools$noAoNextToBedrock(boolean enabled, CallbackInfo ci)
    {
        if (this.useAmbientOcclusion && TransparentBedrockModel.touchesBedrock(this.level, this.pos))
        {
            this.useAmbientOcclusion = false;
        }
    }
}
