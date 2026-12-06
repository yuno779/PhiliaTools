package com.github.yuno779.philiatools.config;

import java.util.List;

import com.google.common.collect.ImmutableList;

import com.github.yuno779.philiatools.Reference;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;

public final class Hotkeys
{
    // All feature hotkeys are empty by default. Features 1 and 4 are completely
    // inert until the user explicitly assigns a key in the MaLiLib hotkey menu.
    public static final ConfigHotkey FLIGHT = new ConfigHotkey("flightHotkey", "", KeybindSettings.PRESS_ALLOWEXTRA)
            .apply(Reference.CONFIG_PREFIX_HOTKEY);

    public static final ConfigHotkey MOVE_MODE = new ConfigHotkey("moveModeHotkey", "", KeybindSettings.PRESS_ALLOWEXTRA)
            .apply(Reference.CONFIG_PREFIX_HOTKEY);

    public static final ConfigHotkey PATH_PLACE = new ConfigHotkey("pathPlaceHotkey", "", KeybindSettings.PRESS_ALLOWEXTRA)
            .apply(Reference.CONFIG_PREFIX_HOTKEY);

    public static final ConfigHotkey OPEN_GUI = new ConfigHotkey("openConfigGui", "X,R", KeybindSettings.PRESS_ALLOWEXTRA)
            .apply(Reference.CONFIG_PREFIX_HOTKEY);

    public static final List<ConfigHotkey> HOTKEY_LIST = ImmutableList.of(FLIGHT, MOVE_MODE, PATH_PLACE, OPEN_GUI);

    private Hotkeys()
    {
    }
}
