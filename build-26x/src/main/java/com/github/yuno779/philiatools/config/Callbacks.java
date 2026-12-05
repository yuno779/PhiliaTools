package com.github.yuno779.philiatools.config;

import com.github.yuno779.philiatools.feature.FlightFeature;
import com.github.yuno779.philiatools.feature.MovementFeature;
import com.github.yuno779.philiatools.gui.GuiConfigs;
import fi.dy.masa.malilib.util.InfoUtils;
import net.minecraft.client.Minecraft;

public final class Callbacks
{
    private Callbacks()
    {
    }

    public static void init()
    {
        Minecraft mc = Minecraft.getInstance();

        Hotkeys.FLIGHT.getKeybind().setCallback((action, key) ->
        {
            FlightFeature.toggle();
            return true;
        });

        Hotkeys.MOVE_MODE.getKeybind().setCallback((action, key) ->
        {
            MovementFeature.toggle();
            return true;
        });

        Hotkeys.PATH_PLACE.getKeybind().setCallback((action, key) ->
        {
            Configs.Features.PATH_PLACE.toggleBooleanValue();
            InfoUtils.printBooleanConfigToggleMessage(Configs.Features.PATH_PLACE.getPrettyName(),
                    Configs.Features.PATH_PLACE.getBooleanValue());
            return true;
        });

        Hotkeys.OPEN_GUI.getKeybind().setCallback((action, key) ->
        {
            fi.dy.masa.malilib.gui.GuiBase.openGui(new GuiConfigs());
            return true;
        });
    }
}
