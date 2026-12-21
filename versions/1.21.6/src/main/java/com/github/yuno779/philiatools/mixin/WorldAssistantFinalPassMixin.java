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
 * <p>主场景渲染集中在 {@code LevelRenderer.method_62214}（{@code addMainPass} 注册的
 * framegraph pass 的 runnable）。该方法内顺序为：
 * {@code renderGroup(OPAQUE)}（墙/不透明几何，写入深度）→ 实体/方块实体 → ...
 * → {@code renderGroup(TRANSLUCENT)}（水/玻璃）→ {@code renderGroup(TRIPWIRE)}。
 *
 * <p>无光影时水/玻璃直接画在 main target。若把框画在水之后（world-last），水会覆盖框；
 * 画在透明后处理层又因该层在无光影时不存在而无法绘制。正解是注入到
 * {@code renderGroup(TRANSLUCENT)} 之前：墙已写深度（挡框）、水未绘制（不挡框），
 * 仍处 main pass 执行期、绘制自然落 main target，无额外开销、不卡顿。
 *
 * <p>用 {@code ordinal = 1} 精确定位第二次 {@code renderGroup}（TRANSLUCENT）：
 * ordinal 0 是 OPAQUE，ordinal 1 是 TRANSLUCENT，ordinal 2 是 TRIPWIRE。
 */
@Mixin(LevelRenderer.class)
public abstract class WorldAssistantFinalPassMixin
{
    @Inject(
            method = "method_62214",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;)V",
                    ordinal = 1,
                    shift = At.Shift.BEFORE))
    private void philiaTools$renderBlockModeBeforeTranslucent(CallbackInfo ci)
    {
        WorldAssistantRenderer.onRenderWorldFinal();
    }
}
