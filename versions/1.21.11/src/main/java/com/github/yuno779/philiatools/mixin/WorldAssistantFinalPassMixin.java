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
 * <p>1.21.11 的主场景渲染集中在 {@code LevelRenderer.method_62214}（{@code addMainPass}
 * 注册的 framegraph pass 的 runnable）。该方法内部顺序为：
 * {@code renderGroup(OPAQUE)}（墙/不透明几何，写入深度）→ 实体/方块实体 → ...
 * → {@code renderGroup(TRANSLUCENT)}（水/玻璃）→ {@code renderGroup(TRIPWIRE)}。
 *
 * <p>无光影时 {@code targets.translucent} 为 null，水/玻璃直接画在 main target。若把框画在
 * main target 的水之后（world-last、pre-weather、execute-after 都算），水会覆盖框；若画在
 * 水的透明后处理层（translucent target），无光影时该层根本不存在，框完全无法绘制。
 * 这就是 dev81~dev85 全部失败的根因。
 *
 * <p>正解：注入到 {@code renderGroup(TRANSLUCENT)} 之前。此时：
 * <ul>
 *   <li>{@code renderGroup(OPAQUE)} 已完成，墙的不透明深度已写入 main depth buffer，
 *       框的 LEQUAL + depthBias 深度测试照旧被墙挡住——满足「墙挡框」；</li>
 *   <li>水/玻璃尚未绘制，不会覆盖框——满足「水/玻璃不挡框」；</li>
 *   <li>此时仍处于 main pass 的执行期，绘制自然落到 main target，无需 framegraph 自定义
 *       pass、无需 {@code outputColorTextureOverride}，因此无额外开销、不会卡顿。</li>
 * </ul>
 *
 * <p>用 {@code ordinal = 1} 精确定位第二次 {@code renderGroup}（TRANSLUCENT）调用：
 * ordinal 0 是 OPAQUE，ordinal 1 是 TRANSLUCENT，ordinal 2 是 TRIPWIRE。
 */
@Mixin(LevelRenderer.class)
public abstract class WorldAssistantFinalPassMixin
{
    @Inject(
            method = "method_62214",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/blaze3d/textures/GpuSampler;)V",
                    ordinal = 1,
                    shift = At.Shift.BEFORE))
    private void philiaTools$renderBlockModeBeforeTranslucent(CallbackInfo ci)
    {
        WorldAssistantRenderer.onRenderWorldFinal();
    }
}
