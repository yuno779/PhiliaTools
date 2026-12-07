package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.yuno779.philiatools.feature.BetterFlightFeature;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.level.Level;

/**
 * Better Flight: right-click a firework rocket while looking at AIR to launch.
 *
 * <p>This mixin targets {@link FireworkRocketItem#use(Level, Player,
 * InteractionHand)}, which vanilla calls only when the right-click is NOT
 * aimed at a block. Right-clicking a block goes through {@code useOn()} and
 * still places the firework rocket on the ground exactly as vanilla does —
 * that path is deliberately left untouched.
 *
 * <p>We only prepare the server-authoritative fall-flying state; the vanilla
 * {@code use()} body then spawns the real rocket, consumes the item and applies
 * the vanilla look-direction boost. That keeps landing, fall damage, elytra
 * retract and flight speed identical to a genuine firework launch.
 */
@Mixin(FireworkRocketItem.class)
public abstract class BetterFlightMixin
{
    @Inject(method = "use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"))
    private void philiaTools$prepareFireworkTakeoff(Level level, Player player, InteractionHand hand,
                                                    CallbackInfoReturnable<InteractionResult> cir)
    {
        if (player instanceof LocalPlayer localPlayer)
        {
            BetterFlightFeature.prepareTakeoff(localPlayer, hand);
        }
    }
}
