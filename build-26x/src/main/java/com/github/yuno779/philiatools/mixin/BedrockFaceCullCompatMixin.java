package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.render.TransparentBedrockModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//#if MC<260100
//$$ import net.minecraft.client.renderer.block.model.BlockModelPart;
//$$ import net.minecraft.world.level.BlockAndTintGetter;
//#else
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
//#endif
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 通用区块渲染器的面剔除兼容入口：仅对非基岩方块解除朝向基岩一侧的面剔除，
 * 基岩与基岩相邻的面保留原版剔除。
 * 不引用任何第三方类型，不改动方块状态、遮挡形状、光照引擎、面阴影或自发光；
 * 仅在检测到对应渲染器时由 Mixin 插件按需加载，未安装时完全不参与。
 */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext")
public abstract class BedrockFaceCullCompatMixin
{
    @Shadow
    protected BlockAndTintGetter level;

    @Shadow
    protected BlockPos pos;

    @Shadow
    protected BlockState state;

    @Inject(method = "shouldDrawSide", at = @At("RETURN"), cancellable = true)
    private void philiaTools$renderFaceTowardsBedrock(Direction dir,
                                                      CallbackInfoReturnable<Boolean> cir)
    {
        if (cir.getReturnValue() || !TransparentBedrockModel.isEnabled()
                || this.level == null || this.pos == null || this.state == null
                || this.state.getBlock() == Blocks.BEDROCK)
        {
            return;
        }
        if (this.level.getBlockState(this.pos.relative(dir)).getBlock() == Blocks.BEDROCK)
        {
            cir.setReturnValue(true);
        }
    }

    /** 贴基岩的方块仅关闭 AO（ambientocclusion: false），其余委托原值，不碰 shade 与光照。 */
//#if MC<260100
//$$     @Redirect(method = "bufferDefaultModel",
//$$               at = @At(value = "INVOKE",
//$$                        target = "Lnet/minecraft/client/renderer/block/model/BlockModelPart;useAmbientOcclusion()Z"))
//$$     private boolean philiaTools$noAoNextToBedrock(BlockModelPart part)
//#else
    @Redirect(method = "bufferDefaultModel",
              at = @At(value = "INVOKE",
                       target = "Lnet/minecraft/client/renderer/block/dispatch/BlockStateModelPart;useAmbientOcclusion()Z"))
    private boolean philiaTools$noAoNextToBedrock(BlockStateModelPart part)
//#endif
    {
        return !TransparentBedrockModel.touchesBedrock(this.level, this.pos) && part.useAmbientOcclusion();
    }
}
