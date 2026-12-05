package com.github.yuno779.philiatools.feature;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.config.Hotkeys;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.util.InfoUtils;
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

        if (!player.isCreative())
        {
            InfoUtils.showGuiOrInGameMessage(Message.MessageType.WARNING, "仅创造模式可以使用一键起飞/降落。");
            return;
        }

        Abilities abilities = player.getAbilities();
        boolean nowFlying = !abilities.flying;
        abilities.flying = nowFlying;

        // Exactly what the vanilla double-tap-jump flight toggle sends to the server.
        player.connection.send(new ServerboundPlayerAbilitiesPacket(abilities));

        if (nowFlying)
        {
            player.setDeltaMovement(player.getDeltaMovement().add(0.0, 0.35, 0.0));
        }
        else
        {
            player.setDeltaMovement(player.getDeltaMovement().multiply(1.0, 0.0, 1.0));
        }

        InfoUtils.showGuiOrInGameMessage(Message.MessageType.INFO, nowFlying ? "已起飞" : "已降落");
    }
}
