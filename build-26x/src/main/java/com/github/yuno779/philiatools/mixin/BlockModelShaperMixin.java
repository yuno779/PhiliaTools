package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.render.TransparentBedrockModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//#if MC<260100
//$$ import net.minecraft.client.renderer.block.BlockModelShaper;
//$$ import net.minecraft.client.renderer.block.model.BlockStateModel;
//#else
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
//#endif
import net.minecraft.world.level.block.state.BlockState;

/**
 * 透明基岩：替换基岩的区块网格模型。
 * 原版与各类区块渲染器均经此入口获取方块模型，不依赖任何特定渲染器。
 */
//#if MC<260100
//$$ @Mixin(BlockModelShaper.class)
//#else
@Mixin(BlockStateModelSet.class)
//#endif
public abstract class BlockModelShaperMixin
{
//#if MC<260100
//$$     @Inject(method = "getBlockModel", at = @At("RETURN"), cancellable = true)
//#else
    @Inject(method = "get", at = @At("RETURN"), cancellable = true)
//#endif
    private void philiaTools$transparentBedrockModel(BlockState state,
                                                     CallbackInfoReturnable<BlockStateModel> cir)
    {
        cir.setReturnValue(TransparentBedrockModel.wrap(state, cir.getReturnValue()));
    }
}
