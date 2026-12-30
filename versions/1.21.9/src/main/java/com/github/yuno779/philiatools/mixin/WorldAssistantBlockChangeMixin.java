package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.render.WorldAssistantRenderer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 世吞运维助手：监听方块状态变化，让高亮线框实时跟随方块。
 *
 * <p>客户端的所有方块变化——玩家破坏/放置的客户端预测、服务端 block update 同步包——
 * 最终都汇聚到 {@link LevelChunk#setBlockState(BlockPos, BlockState, int)}。在方法返回时
 * 把变化通知渲染器，实时增删命中缓存：方块被破坏或改成不匹配的状态时立即移除对应线框，
 * 新放置的匹配方块则加入；此刻区块状态已经写入完成，按连续柱重算的预警也能读到最新状态。
 * 这样无需每帧暴力扫描区块，也能做到框随方块即时变化。
 *
 * <p>只在客户端当前世界、且功能开启时起作用；渲染器内部对未缓存的区块做快速返回，
 * 区块加载时的大量方块写入不会带来明显开销。
 */
@Mixin(LevelChunk.class)
public abstract class WorldAssistantBlockChangeMixin
{
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void philiaTools$worldAssistOnBlockChanged(BlockPos pos, BlockState state, int flags,
                                                       CallbackInfoReturnable<BlockState> cir)
    {
        WorldAssistantRenderer.onBlockChanged(((LevelChunk) (Object) this).getLevel(), pos, state);
    }
}
