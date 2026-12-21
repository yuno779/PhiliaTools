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
 * <p>本版本主场景渲染集中在 {@code LevelRenderer.method_62214}（{@code addMainPass}
 * 注册的 framegraph pass 的 runnable）。该方法内按顺序调用 {@code renderSectionLayer}：
 * ordinal 0=solid、1=cutoutMipped、2=cutout（均为不透明，写入深度），
 * ordinal 3=translucent（水/玻璃），ordinal 4=tripwire。
 *
 * <p>正解：注入到 ordinal 3（TRANSLUCENT）之前。此时墙的不透明深度已写入（挡框），
 * 水尚未绘制（不挡框），仍在主渲染执行期、绘制落 main target，无额外开销、不卡顿。
 */
@Mixin(LevelRenderer.class)
public abstract class WorldAssistantFinalPassMixin
{
    @Inject(
            method = "method_62214",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
                    ordinal = 3,
                    shift = At.Shift.BEFORE))
    private void philiaTools$renderBlockModeBeforeTranslucent(CallbackInfo ci)
    {
        WorldAssistantRenderer.onRenderWorldFinal();
    }
}
