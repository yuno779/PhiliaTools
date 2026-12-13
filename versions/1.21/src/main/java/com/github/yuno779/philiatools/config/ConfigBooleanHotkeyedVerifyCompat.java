package com.github.yuno779.philiatools.config;

import net.fabricmc.loader.api.FabricLoader;

import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.gui.GuiBase;

/**
 * Tweakeroo-style dependency display for the schematic verification fix.
 *
 * <p>The option turns red and stays inert when Litematica or TechnicalUtilities
 * is not installed. Both the official "techutils" id and the QuickCraft-compatible
 * "techutils_qc" id are accepted. PhiliaTools declares no hard dependency on
 * either mod in fabric.mod.json.</p>
 */
public final class ConfigBooleanHotkeyedVerifyCompat extends ConfigBooleanHotkeyed
{
    public ConfigBooleanHotkeyedVerifyCompat(String name, boolean defaultValue, String defaultHotkey)
    {
        super(name, defaultValue, defaultHotkey);
    }

    /** True only when both the schematic mod and the entity-data add-on are present. */
    private static boolean dependenciesPresent()
    {
        FabricLoader loader = FabricLoader.getInstance();
        boolean litematica = loader.isModLoaded("litematica");
        boolean techUtils = loader.isModLoaded("techutils") || loader.isModLoaded("techutils_qc");
        return litematica && techUtils;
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
