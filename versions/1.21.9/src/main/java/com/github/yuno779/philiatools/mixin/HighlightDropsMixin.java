package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * 高亮掉落物：让掉落物走原版的“发光实体”描边通道，效果与光灵箭完全一致。
 *
 * <p>{@code Minecraft.shouldEntityAppearGlowing(Entity)} 是原版判断实体是否绘制描边的入口：
 * 返回 true 时 {@code EntityRenderer} 会取实体队伍颜色（掉落物无队伍，即白色）写入渲染状态的
 * outlineColor，随后由原版描边管线画出与光灵箭相同的发光轮廓。
 *
 * <p>这里只改客户端的渲染判断，不改实体数据、不发任何同步包，服务端和其他玩家完全不受影响，
 * 只有本机能看见。仅对 {@link ItemEntity} 生效，且只在开关开启时起作用。
 */
@Mixin(Minecraft.class)
public abstract class HighlightDropsMixin
{
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void philiaTools$glowDrops(Entity entity, CallbackInfoReturnable<Boolean> cir)
    {
        if (Configs.Features.HIGHLIGHT_DROPS.getBooleanValue() && entity instanceof ItemEntity)
        {
            cir.setReturnValue(true);
        }
    }
}
