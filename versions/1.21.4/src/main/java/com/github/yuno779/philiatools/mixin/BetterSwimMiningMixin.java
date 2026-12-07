package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/**
 * Better Swim: fix the extra mining slowdown at the bottom of a pool.
 *
 * <p>This is NOT a general "underwater mining is never slowed" tweak.
 * The vanilla submerged-mining penalty is left intact. The only thing fixed
 * here is the additional {@code /5} applied when {@code onGround()} is false.
 *
 * <p>With neutral buoyancy enabled, a player resting on the pool bottom but
 * not holding Shift can hover a tiny bit above the floor, so vanilla no
 * longer considers them grounded and mining becomes 5x slower. For that
 * specific case (local player, in water, touching/slightly above a solid
 * floor, no vertical movement) we treat the player as grounded for this one
 * check only. Swimming in mid-water is unaffected.
 *
 * <p>Note: in bytecode the call is invoked with {@code Player} as the owner
 * (not {@code Entity}), so the redirect target must match that owner.
 */
@Mixin(Player.class)
public abstract class BetterSwimMiningMixin
{
    @Redirect(method = "getDestroySpeed",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;onGround()Z"))
    private boolean philiaTools$treatPoolBottomAsGrounded(Player player)
    {
        if (Configs.Features.BETTER_SWIM.getBooleanValue()
                && (Object) this == Minecraft.getInstance().player
                && player.isInWater()
                && player.getDeltaMovement().y == 0.0D
                && player.getY() - player.blockPosition().getY() < 0.25D
                && player.level().getBlockState(player.blockPosition().below()).isSolid())
        {
            return true;
        }
        return player.onGround();
    }
}
