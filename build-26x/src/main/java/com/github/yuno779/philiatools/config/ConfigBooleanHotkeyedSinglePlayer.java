package com.github.yuno779.philiatools.config;

import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;

import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.gui.GuiBase;

/**
 * Masa-style single-player guard display: in a multiplayer world the option
 * name turns gold and the hover comment gains a gold warning line, matching
 * the convention masa mods use for tweaks that only work in single player.
 */
public final class ConfigBooleanHotkeyedSinglePlayer extends ConfigBooleanHotkeyed
{
    private static String warning()
    {
        return GuiBase.TXT_GOLD
                + Language.getInstance().getOrDefault("philiatools.msg.singlePlayerOnly")
                + GuiBase.TXT_RST;
    }

    public ConfigBooleanHotkeyedSinglePlayer(String name, boolean defaultValue, String defaultHotkey)
    {
        super(name, defaultValue, defaultHotkey);
    }

    @Override
    public String getTranslatedName()
    {
        String name = super.getTranslatedName();
        if (isMultiplayer())
        {
            return GuiBase.TXT_GOLD + name + GuiBase.TXT_RST;
        }
        return name;
    }

    @Override
    public String getComment()
    {
        String comment = super.getComment();
        if (isMultiplayer())
        {
            return comment + "\n" + warning();
        }
        return comment;
    }

    private static boolean isMultiplayer()
    {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && !mc.hasSingleplayerServer();
    }
}
