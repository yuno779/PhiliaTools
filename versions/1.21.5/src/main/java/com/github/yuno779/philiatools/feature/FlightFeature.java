package com.github.yuno779.philiatools.feature;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.config.Hotkeys;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket;
import net.minecraft.world.entity.player.Abilities;

public final class FlightFeature
{
    private FlightFeature()
    {
    }

    public static void toggle()
    {
        // Requirement: without a bound hotkey this feature must do nothing.
        if (!Hotkeys.FLIGHT.getKeybind().isValid() || Hotkeys.FLIGHT.getKeybind().getKeys().isEmpty())
        {
            return;
        }

        if (!Configs.Features.FLIGHT.getBooleanValue())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (player == null)
        {
            return;
        }

        // Survival mode never gets flight, and no message is shown when the key is pressed.
        if (!player.isCreative())
        {
            return;
        }

        Abilities abilities = player.getAbilities();
        boolean nowFlying = !abilities.flying;
        abilities.flying = nowFlying;

        // Exactly what the vanilla double-tap-jump flight toggle sends to the server.
        player.connection.send(new ServerboundPlayerAbilitiesPacket(abilities));

        if (nowFlying)
        {
            // The player is still standing on the ground when the hotkey fires.
            // Lift slightly and clear onGround so the next movement tick does not
            // immediately end the flight because the feet are still on a block.
            player.setPos(player.getX(), player.getY() + 0.12D, player.getZ());
            player.setOnGround(false);
            player.setDeltaMovement(player.getDeltaMovement().x, 0.35D, player.getDeltaMovement().z);
        }
        else
        {
            player.setDeltaMovement(player.getDeltaMovement().multiply(1.0, 0.0, 1.0));
        }
    }
}
