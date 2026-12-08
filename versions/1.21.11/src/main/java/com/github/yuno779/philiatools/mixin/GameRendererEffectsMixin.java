package com.github.yuno779.philiatools.mixin;

import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;

/**
 * 视野扭曲与伤害抖动：取消反胃 / 地狱门的投影旋转缩放，以及受伤时的镜头抖动。
 *
 * <p>红色边缘遮罩由 {@link GuiOverlaysMixin} 单独绘制，不在这里改动世界渲染。
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererEffectsMixin
{
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noHurtCameraShake(PoseStack poseStack, float partialTick, CallbackInfo ci)
    {
        if (Configs.Features.BETTER_DAMAGE_SHAKE.getBooleanValue())
        {
            ci.cancel();
        }
    }

    @Redirect(method = "renderLevel",
            at = @At(value = "INVOKE",
                    target = "Lorg/joml/Matrix4f;rotate(FLorg/joml/Vector3fc;)Lorg/joml/Matrix4f;"))
    private Matrix4f philiaTools$noSpinningRotate(Matrix4f matrix, float angle, Vector3fc axis)
    {
        if (Configs.Features.DISABLE_VIEW_DISTORTION.getBooleanValue())
        {
            return matrix;
        }
        return matrix.rotate(angle, axis);
    }

    @Redirect(method = "renderLevel",
            at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;scale(FFF)Lorg/joml/Matrix4f;"))
    private Matrix4f philiaTools$noSpinningScale(Matrix4f matrix, float x, float y, float z)
    {
        if (Configs.Features.DISABLE_VIEW_DISTORTION.getBooleanValue())
        {
            return matrix;
        }
        return matrix.scale(x, y, z);
    }
}
