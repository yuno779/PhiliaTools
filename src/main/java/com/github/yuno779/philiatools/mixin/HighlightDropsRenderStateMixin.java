package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * 高亮掉落物（直达保险）：在掉落物的渲染状态抽取完成后，直接把 outlineColor 写成不透明白色。
 *
 * <p>原版描边链路为 outlineColor != 0 → appearsGlowing() → haveGlowingEntities → 描边渲染。
 * 主入口是 {@link HighlightDropsMixin} 让 Minecraft.shouldEntityAppearGlowing 返回 true，
 * 这里再于渲染状态层补一道，确保即便主入口因映射问题未命中，掉落物仍能被原版描边管线绘制。
 *
 * <p>纯客户端、仅对掉落物、仅开关开启时生效，不改实体数据、不发同步包。
 */
@Mixin(ItemEntityRenderer.class)
public abstract class HighlightDropsRenderStateMixin
{
    private static final int GLOW_COLOR = 0xFFFFFFFF;

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"))
    private void philiaTools$forceGlow(ItemEntity entity, ItemEntityRenderState state, float partialTick,
                                       CallbackInfo ci)
    {
        if (Configs.Features.HIGHLIGHT_DROPS.getBooleanValue())
        {
            state.outlineColor = GLOW_COLOR;
        }
    }
}
