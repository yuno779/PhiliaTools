package com.github.yuno779.philiatools.mixin;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.config.QuickMineMode;
import com.github.yuno779.philiatools.util.TweakerooBridge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fast mining - Haste / Damage / Printer modes plus the shared Tweakeroo
 * effective-tool switch hook.
 *
 * Haste/Damage follow Meteor Client (GPL-3.0) SpeedMine; Printer follows the
 * Litematica Printer fork (AGPL-3.0) startDestroyBlock/continueDestroyBlock
 * threshold logic. All paths are inert unless the feature toggle is on.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class QuickMineGameModeMixin
{
    @Shadow private Minecraft minecraft;
    @Shadow private float destroyProgress;
    @Shadow private BlockPos destroyBlockPos;
    @Shadow private boolean isDestroying;

    @Shadow public abstract boolean destroyBlock(BlockPos pos);

    @Shadow private void startPrediction(ClientLevel level, PredictiveAction action)
    {
    }

    private static QuickMineMode philiaTools$mode()
    {
        return (QuickMineMode) Configs.Features.QUICK_MINE_MODE.getOptionListValue();
    }

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void philiaTools$quickMineStartDestroy(BlockPos pos, Direction direction,
                                                   CallbackInfoReturnable<Boolean> cir)
    {
        if (!Configs.Features.QUICK_MINE.getBooleanValue())
        {
            return;
        }

        // Tweakeroo automatic tool switching - soft dependency, no-op when
        // Tweakeroo is missing or its TWEAK_TOOL_SWITCH toggle is off.
        TweakerooBridge.switchToolFor(pos);

        QuickMineMode mode = philiaTools$mode();
        if (!mode.isDamage() && !mode.isPrinter())
        {
            return;
        }

        LocalPlayer player = this.minecraft.player;
        ClientLevel level = this.minecraft.level;
        if (player == null || level == null || !level.getWorldBorder().isWithinBounds(pos))
        {
            return;
        }

        BlockState state = level.getBlockState(pos);
        if (state.isAir())
        {
            return;
        }

        float destroyDelta = state.getDestroyProgress(player, level, pos);

        // Printer: >= 1.0 is vanilla-instant, > 0.5 is the configurable
        // "instant mine" threshold from the printer mod.
        // Damage:  > 0.5 with the Meteor instamine path.
        boolean instamine = destroyDelta >= 1.0F || destroyDelta > 0.5F;
        if (!instamine)
        {
            return;
        }

        this.destroyBlock(pos);
        this.startPrediction(level, sequence -> new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, pos, direction, sequence));
        this.startPrediction(level, sequence -> new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, pos, direction, sequence));

        cir.setReturnValue(true);
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void philiaTools$quickMineContinueDestroy(BlockPos pos, Direction direction,
                                                      CallbackInfoReturnable<Boolean> cir)
    {
        if (!Configs.Features.QUICK_MINE.getBooleanValue())
        {
            return;
        }

        QuickMineMode mode = philiaTools$mode();
        if (mode.isNormal() || mode.isHaste())
        {
            return;
        }

        LocalPlayer player = this.minecraft.player;
        ClientLevel level = this.minecraft.level;
        if (player == null || level == null)
        {
            return;
        }

        TweakerooBridge.switchToolFor(pos);

        if (!this.isDestroying || !pos.equals(this.destroyBlockPos))
        {
            return;
        }

        BlockState state = level.getBlockState(pos);
        if (state.isAir())
        {
            return;
        }

        // 70% threshold: Damage mode from Meteor and the printer's
        // BREAK_PROGRESS_THRESHOLD both finish once progress + this tick's
        // delta reaches 0.7. Setting destroyProgress to 1 lets the vanilla
        // continueDestroyBlock finish on the very next statement.
        float delta = state.getDestroyProgress(player, level, pos);
        if (this.destroyProgress + delta >= 0.7F)
        {
            this.destroyProgress = 1.0F;
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void philiaTools$quickMineTick(CallbackInfo ci)
    {
        LocalPlayer player = this.minecraft.player;
        if (player == null)
        {
            return;
        }

        boolean hasteActive = Configs.Features.QUICK_MINE.getBooleanValue()
                && philiaTools$mode().isHaste();
        net.minecraft.world.effect.MobEffectInstance haste =
                player.getEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);

        if (hasteActive)
        {
            // Meteor's hidden Haste II: no icon, no particles, no notifications.
            if (haste == null || haste.getAmplifier() < 1 || haste.showIcon())
            {
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.DIG_SPEED, -1, 1, false, false, false), null);
            }
        }
        else if (haste != null && !haste.showIcon())
        {
            // Switching mode or disabling the feature must drop the hidden
            // effect; a real potion Haste (with an icon) is never touched.
            player.removeEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);
        }
    }
}
