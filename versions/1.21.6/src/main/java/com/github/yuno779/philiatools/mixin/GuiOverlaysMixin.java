package com.github.yuno779.philiatools.mixin;

import java.util.Locale;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * GUI 覆盖层：移除南瓜 / 细雪遮罩、反胃与传送门叠层，并把受伤镜头抖动换成
 * 「旁观飞出世界边界」那种四周向内渐变的红色警示边框。
 *
 * <p>只改客户端绘制，不改变状态效果本身，也不影响其他玩家。
 */
@Mixin(Gui.class)
public abstract class GuiOverlaysMixin
{
    private static final ResourceLocation PHILIA_VIGNETTE =
            ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");

    @Shadow
    private void renderTextureOverlay(GuiGraphics graphics, ResourceLocation texture, float alpha)
    {
    }

    @Redirect(method = "renderCameraOverlays",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;renderTextureOverlay(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceLocation;F)V"))
    private void philiaTools$filterCameraOverlays(Gui gui, GuiGraphics graphics, ResourceLocation texture, float alpha)
    {
        if (Configs.Features.DISABLE_VIEW_OBSTRUCTION.getBooleanValue())
        {
            String path = texture.getPath().toLowerCase(Locale.ROOT);
            if (path.contains("pumpkin") || path.contains("powder_snow"))
            {
                return;
            }
        }
        renderTextureOverlay(graphics, texture, alpha);
    }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noPortalOverlay(GuiGraphics graphics, float strength, CallbackInfo ci)
    {
        if (Configs.Features.DISABLE_VIEW_DISTORTION.getBooleanValue())
        {
            ci.cancel();
        }
    }

    // PHILIA_LEGACY_REMOVE_CONFUSION_START
    @Inject(method = "renderConfusionOverlay", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noNauseaOverlay(GuiGraphics graphics, float strength, CallbackInfo ci)
    {
        if (Configs.Features.DISABLE_VIEW_DISTORTION.getBooleanValue())
        {
            ci.cancel();
        }
    }
    // PHILIA_LEGACY_REMOVE_CONFUSION_END

    /**
     * 更好的伤害抖动：受伤时在世界边界红边之后叠加一层同样式的红色渐变边框。
     * 抖动本身由 GameRendererEffectsMixin 取消；这里只负责视觉红边。
     */
    @Inject(method = "renderCameraOverlays", at = @At("TAIL"))
    private void philiaTools$damageEdgeVignette(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci)
    {
        if (!Configs.Features.BETTER_DAMAGE_SHAKE.getBooleanValue())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.hurtTime <= 0 || player.hurtDuration <= 0)
        {
            return;
        }

        float strength = Mth.clamp((float) player.hurtTime / (float) player.hurtDuration, 0.0F, 1.0F);
        if (strength <= 0.0F)
        {
            return;
        }

        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int color = ARGB.colorFromFloat(1.0F, 0.0F, strength, strength);
        graphics.blit(RenderPipelines.VIGNETTE, PHILIA_VIGNETTE,
                0, 0, 0.0F, 0.0F, width, height, width, height, color);
    }
}
