package com.github.yuno779.philiatools.config;

import net.fabricmc.loader.api.FabricLoader;

import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.gui.GuiBase;

/**
 * Tweakeroo-style dependency display: the option turns red when either the
 * target mod (LPCTools) or Quick Shulker is missing. No hard dependency is
 * declared in fabric.mod.json.
 */
public final class ConfigBooleanHotkeyedLpcQuickShulker extends ConfigBooleanHotkeyed
{
    public ConfigBooleanHotkeyedLpcQuickShulker(String name, boolean defaultValue, String defaultHotkey)
    {
        super(name, defaultValue, defaultHotkey);
    }

    @Override
    public String getTranslatedName()
    {
        String name = super.getTranslatedName();

        if (FabricLoader.getInstance().isModLoaded("lpctools")
                && FabricLoader.getInstance().isModLoaded("quickshulker"))
        {
            return name;
        }

        return GuiBase.TXT_RED + name + GuiBase.TXT_RST;
    }
}
