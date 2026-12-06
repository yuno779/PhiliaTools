package com.github.yuno779.philiatools.config;

import java.util.Locale;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * Four mutually exclusive fast-mining algorithms, selectable on the General
 * config page. Kept as a standalone enum so MaLiLib can serialise/deserialise
 * the choice by name and render it as a normal option-list row.
 *
 * Implementations follow (and are credited in NOTICE to):
 * - Meteor Client / 彗星端, GPL-3.0 (Normal, Haste, Damage)
 * - litematica-printer fork, AGPL-3.0 (Printer)
 */
public enum QuickMineMode implements IConfigOptionListEntry
{
    NORMAL  ("Normal"),
    HASTE   ("Haste"),
    DAMAGE  ("Damage"),
    PRINTER ("Printer");

    private static final QuickMineMode[] VALUES = values();

    private final String name;

    QuickMineMode(String name)
    {
        this.name = name;
    }

    public boolean isNormal()
    {
        return this == NORMAL;
    }

    public boolean isHaste()
    {
        return this == HASTE;
    }

    public boolean isDamage()
    {
        return this == DAMAGE;
    }

    public boolean isPrinter()
    {
        return this == PRINTER;
    }

    @Override
    public String getStringValue()
    {
        return this.name;
    }

    @Override
    public String getDisplayName()
    {
        return StringUtils.translate("philiatools.config.value.quickMineMode." + this.name.toLowerCase(Locale.ROOT));
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward)
    {
        int index = this.ordinal();
        index = forward ? (index + 1) % VALUES.length : (index - 1 + VALUES.length) % VALUES.length;
        return VALUES[index];
    }

    @Override
    public IConfigOptionListEntry fromString(String value)
    {
        for (QuickMineMode mode : VALUES)
        {
            if (mode.name.equalsIgnoreCase(value))
            {
                return mode;
            }
        }

        return NORMAL;
    }

    @Override
    public String toString()
    {
        return this.name;
    }
}
