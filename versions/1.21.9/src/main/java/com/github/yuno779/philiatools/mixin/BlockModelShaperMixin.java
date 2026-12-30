package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.render.TransparentBedrockModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 透明基岩：替换基岩的区块网格模型。
 * 各类区块渲染器均经此入口获取方块模型，不依赖任何特定渲染器。
 */
@Mixin(BlockModelShaper.class)
public abstract class BlockModelShaperMixin
{
    @Inject(method = "getBlockModel", at = @At("RETURN"), cancellable = true)
    private void philiaTools$transparentBedrockModel(BlockState state,
                                                     CallbackInfoReturnable<BlockStateModel> cir)
    {
        cir.setReturnValue(TransparentBedrockModel.wrap(state, cir.getReturnValue()));
    }
}
