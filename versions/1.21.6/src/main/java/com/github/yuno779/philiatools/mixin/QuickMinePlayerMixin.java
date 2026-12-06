package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.config.QuickMineMode;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fast mining - Normal mode: multiply the player's destroy speed.
 *
 * Logic follows Meteor Client (GPL-3.0) SpeedMine/PlayerMixin + BlockUtils:
 * the configured multiplier is applied in full, EXCEPT when boosting would
 * flip a block from "not instant" to "instant". In that case the speed is
 * clamped just below the instant threshold so the client never predicts a
 * break the vanilla server would reject (no ghost blocks).
 *
 * IMPORTANT: the breaking delta is computed from block hardness directly
 * via BlockState.getDestroySpeed(level, pos), never via
 * BlockState.getDestroyProgress(). The latter calls back into
 * Player.getDestroySpeed() - the very method this mixin hooks - which caused
 * unbounded recursion and a StackOverflowError on every break.
 */
@Mixin(Player.class)
public abstract class QuickMinePlayerMixin
{
    @Inject(method = "getDestroySpeed", at = @At("RETURN"), cancellable = true)
    private void philiaTools$quickMineNormalSpeed(BlockState state, CallbackInfoReturnable<Float> cir)
    {
        if (!Configs.Features.QUICK_MINE.getBooleanValue())
        {
            return;
        }

        QuickMineMode mode = (QuickMineMode) Configs.Features.QUICK_MINE_MODE.getOptionListValue();
        if (!mode.isNormal())
        {
            return;
        }

        float original = cir.getReturnValue();
        if (original <= 0.0F)
        {
            return;
        }

        float multiplier = (float) Configs.Features.QUICK_MINE_MULTIPLIER.getDoubleValue();
        if (multiplier <= 1.0F)
        {
            return;
        }

        float boosted = original * multiplier;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player != (Player) (Object) this)
        {
            cir.setReturnValue(boosted);
            return;
        }

        HitResult hit = mc.hitResult;
        if (!(hit instanceof BlockHitResult blockHit))
        {
            cir.setReturnValue(boosted);
            return;
        }

        BlockPos pos = blockHit.getBlockPos();
        BlockState target = mc.level.getBlockState(pos);
        if (target != state)
        {
            cir.setReturnValue(boosted);
            return;
        }

        // Meteor BlockUtils.calcBlockBreakingDelta2: speed / hardness / (tool ? 30 : 100).
        // Hardness comes from getDestroySpeed(BlockGetter, pos) - NOT from
        // getDestroyProgress(), which would recurse into this hook.
        float hardness = target.getDestroySpeed(mc.level, pos);
        if (hardness < 0.0F)
        {
            cir.setReturnValue(boosted);
            return;
        }

        int divisor = ((Player) (Object) this).hasCorrectToolForDrops(target) ? 30 : 100;
        boolean vanillaInstant = hardness == 0.0F || original / hardness / divisor >= 1.0F;
        boolean boostedInstant = hardness == 0.0F || boosted / hardness / divisor >= 1.0F;

        if (!vanillaInstant && boostedInstant)
        {
            // Would create a client-side instant break the server rejects.
            // Clamp to 0.9 delta - just below instant - matching Meteor.
            cir.setReturnValue(0.9F / (1.0F / hardness / divisor));
        }
        else
        {
            cir.setReturnValue(boosted);
        }
    }
}
