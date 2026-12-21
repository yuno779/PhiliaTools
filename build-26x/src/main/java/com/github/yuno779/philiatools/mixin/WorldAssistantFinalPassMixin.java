package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.render.WorldAssistantRenderer;

import net.minecraft.client.renderer.LevelRenderer;

/**
 * 世吞运维助手「方块模式」的渲染注入点。
 *
 * <p>主场景渲染在 {@code LevelRenderer.lambda$addMainPass$0}（framegraph main pass 的 runnable）：
 * 不透明几何先绘制并写入深度，随后透明几何（水/玻璃）绘制。
 * 正解是注入到透明几何之前：墙已写深度挡框、水未绘制不挡框，无额外开销、不卡顿。
 *
 * <p>26.1/26.2 透明层是第二次 {@code renderGroup}（ordinal=1）；
 * 26.3 拆成独立的 {@code executeClassicTransparency}（3 参数）；
 * 26.4 的同名方法签名增加了 ImprovedFogTextures 与 boolean。
 */
@Mixin(LevelRenderer.class)
public abstract class WorldAssistantFinalPassMixin
{
    //#if MC>=260400
    //$$ @Inject(
    //$$         method = "lambda$addMainPass$0",
    //$$         at = @At(
    //$$                 value = "INVOKE",
    //$$                 target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;Z)V",
    //$$                 ordinal = 0,
    //$$                 shift = At.Shift.BEFORE))
    //#elseif MC>=260300
    @Inject(
            method = "lambda$addMainPass$0",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
                    ordinal = 0,
                    shift = At.Shift.BEFORE))
    //#else
    //$$ @Inject(
    //$$         method = "lambda$addMainPass$0",
    //$$         at = @At(
    //$$                 value = "INVOKE",
    //$$                 target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/blaze3d/textures/GpuSampler;)V",
    //$$                 ordinal = 1,
    //$$                 shift = At.Shift.BEFORE))
    //#endif
    private void philiaTools$renderBlockModeBeforeTranslucent(CallbackInfo ci)
    {
        WorldAssistantRenderer.onRenderWorldFinal();
    }
}
