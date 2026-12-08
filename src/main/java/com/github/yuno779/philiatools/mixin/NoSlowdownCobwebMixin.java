package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 禁用蜘蛛网减速：在 {@code WebBlock.entityInside} 源头干脆地取消减速，
 * 只对本地玩家生效。
 *
 * <p>原版蜘蛛网通过 {@code entityInside} 调用 {@code makeStuckInBlock(state, 0.25/0.05/0.25)}
 * 施加减速。这里在源头取消，比事后拦截 {@code makeStuckInBlock} 更可靠，
 * 也不受 Player override 往下调 super 的调用链影响。
 */
@Mixin(WebBlock.class)
public abstract class NoSlowdownCobwebMixin
{
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void philiaTools$noCobwebSlow(BlockState state, Level level, BlockPos pos,
                                          Entity entity, InsideBlockEffectApplier effectApplier,
                                          boolean falling, CallbackInfo ci)
    {
        if (Configs.Features.DISABLE_SLOWDOWN.getBooleanValue()
                && Minecraft.getInstance().player == entity)
        {
            // 只跳过减速效果，不取消蜘蛛网的其他实体内逻辑（若将来有）。
            ci.cancel();
        }
    }
}
