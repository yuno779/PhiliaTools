package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.render.TransparentBedrockModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 透明基岩：替换基岩的区块网格模型。
 */
@Mixin(BlockModelShaper.class)
public abstract class BlockModelShaperMixin
{
    @Inject(method = "getBlockModel", at = @At("RETURN"), cancellable = true)
    private void philiaTools$transparentBedrockModel(BlockState state,
                                                     CallbackInfoReturnable<BakedModel> cir)
    {
        cir.setReturnValue(TransparentBedrockModel.wrap(state, cir.getReturnValue()));
    }
}
