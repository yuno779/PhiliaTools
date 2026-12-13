package com.github.yuno779.philiatools.config;

import net.fabricmc.loader.api.FabricLoader;

import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.gui.GuiBase;

/**
 * Tweakeroo-style dependency display for the "schematic ignores snow layers" fix.
 *
 * <p>The option turns red and stays inert when Litematica is not installed.
 * PhiliaTools declares no hard dependency on Litematica in fabric.mod.json.</p>
 */
public final class ConfigBooleanHotkeyedSnowLayerAir extends ConfigBooleanHotkeyed
{
    public ConfigBooleanHotkeyedSnowLayerAir(String name, boolean defaultValue, String defaultHotkey)
    {
        super(name, defaultValue, defaultHotkey);
    }

    /** True only when the schematic mod is present. */
    private static boolean dependenciesPresent()
    {
        return FabricLoader.getInstance().isModLoaded("litematica");
    }

    @Override
    public String getTranslatedName()
    {
        String name = super.getTranslatedName();

        if (dependenciesPresent())
        {
            return name;
        }

        return GuiBase.TXT_RED + name + GuiBase.TXT_RST;
    }

    /** Missing dependencies force the switch off, so toggling it has no effect. */
    @Override
    public boolean getBooleanValue()
    {
        return dependenciesPresent() && super.getBooleanValue();
    }
}
