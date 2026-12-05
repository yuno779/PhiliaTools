package com.github.yuno779.philiatools.config;

import net.fabricmc.loader.api.FabricLoader;

import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.gui.GuiBase;

/**
 * Tweakeroo-style dependency display for the LPCTools status overlay.
 *
 * <p>The option turns red when LPCTools is not installed. This is only a
 * visual hint: PhiliaTools has no hard dependency on LPCTools.</p>
 */
public final class ConfigBooleanHotkeyedLpcTools extends ConfigBooleanHotkeyed
{
    public ConfigBooleanHotkeyedLpcTools(String name, boolean defaultValue, String defaultHotkey)
    {
        super(name, defaultValue, defaultHotkey);
    }

    @Override
    public String getTranslatedName()
    {
        String name = super.getTranslatedName();

        if (FabricLoader.getInstance().isModLoaded("lpctools"))
        {
            return name;
        }

        return GuiBase.TXT_RED + name + GuiBase.TXT_RST;
    }
}
